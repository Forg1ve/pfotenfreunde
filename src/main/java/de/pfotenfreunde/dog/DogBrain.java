package de.pfotenfreunde.dog;

import de.pfotenfreunde.Config;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.data.PfotenData;
import de.pfotenfreunde.item.PfotenItems;
import de.pfotenfreunde.train.Training;
import de.pfotenfreunde.util.Fx;
import de.pfotenfreunde.util.Ui;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Laufendes Verhalten: Bedürfnisse, Modi, Apportieren, Wache, Begleitschutz, Aura, Schnüffeln, Pfeife, Reiten an/aus. */
public final class DogBrain {

    private static final List<Set<Block>> ORES = List.of(
            Set.of(Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE, Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE,
                    Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE),
            Set.of(Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.NETHER_GOLD_ORE, Blocks.REDSTONE_ORE,
                    Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE, Blocks.NETHER_QUARTZ_ORE),
            Set.of(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE,
                    Blocks.ANCIENT_DEBRIS));

    public static final int AURA_RADIUS = 20;

    private static final class Fetch {
        ItemEntity target;
        boolean ball;
        long started;
        double thrownDistance;
    }

    private static final Map<UUID, Fetch> FETCHES = new HashMap<>();
    private static final Map<UUID, Long> SNIFF_COOLDOWN = new HashMap<>();
    private static final Map<UUID, Vec3> WALK_TRACK = new HashMap<>();
    private static final Map<UUID, Long> WHISTLE_COOLDOWN = new HashMap<>();

    private DogBrain() {
    }

    // ------------------------------------------------------------------ Takt (vom Hund selbst aufgerufen)

    public static void tick(DogEntity dog) {
        dog.brainTicks++;
        if (dog.getOwnerUUID() == null) return;
        ServerPlayer owner = Dogs.owner(dog);
        if (owner == null) {
            Fetch f = FETCHES.get(dog.getUUID());
            if (f != null) finishFetch(dog, f, null, false);
            return;
        }
        if (dog.brainTicks % 5 == 0) behavior(dog, owner);
        if (dog.brainTicks % 20 == 0) second(dog, owner, dog.brainTicks / 20);
    }

    public static boolean isFetching(DogEntity dog) {
        return FETCHES.containsKey(dog.getUUID());
    }

    public static void forget(DogEntity dog) {
        FETCHES.remove(dog.getUUID());
        SNIFF_COOLDOWN.remove(dog.getUUID());
        WALK_TRACK.remove(dog.getUUID());
    }

    public static void clear() {
        FETCHES.clear();
        SNIFF_COOLDOWN.clear();
        WALK_TRACK.clear();
        WHISTLE_COOLDOWN.clear();
    }

    // ------------------------------------------------------------------ Modi

    public static void sit(DogEntity dog, boolean sit) {
        dog.setOrderedToSit(sit);
        dog.setInSittingPose(sit);
        dog.setJumping(false);
        if (sit) {
            dog.getNavigation().stop();
            dog.setTarget(null);
        }
    }

    public static void setMode(DogEntity dog, DogData.Mode mode) {
        DogData d = dog.data();
        d.mode(mode);
        switch (mode) {
            case FOLGEN -> sit(dog, false);
            case SITZ -> sit(dog, true);
            case WACHE -> {
                d.guardPos(dog.position());
                sit(dog, false);
                Fx.sound(dog, SoundEvents.WOLF_GROWL, 0.7f, 1.2f);
            }
        }
    }

    private static void syncMode(DogEntity dog, DogData d) {
        // Spieler kann per Rechtsklick (Vanilla) Sitz umschalten
        boolean sitting = dog.isOrderedToSit();
        if (d.mode() == DogData.Mode.WACHE && sitting) d.mode(DogData.Mode.SITZ);
        else if (d.mode() == DogData.Mode.SITZ && !sitting) d.mode(DogData.Mode.FOLGEN);
        else if (d.mode() == DogData.Mode.FOLGEN && sitting) d.mode(DogData.Mode.SITZ);
    }

    private static void behavior(DogEntity dog, ServerPlayer owner) {
        if (Training.isTraining(dog)) return;
        DogData d = dog.data();
        syncMode(dog, d);
        if (d.aura()) aura(dog, d);
        if (d.mode() == DogData.Mode.WACHE) {
            guard(dog, d);
            return;
        }
        if (dog.isOrderedToSit() || dog.isVehicle()) return;
        if (d.escort() && escort(dog, d, owner)) return;
        if (d.heel() && d.mode() == DogData.Mode.FOLGEN && heel(dog, d, owner)) return;
        fetch(dog, d, owner);
    }

    private static void second(DogEntity dog, ServerPlayer owner, long seconds) {
        DogData d = dog.data();
        int hungerEvery = Math.max(5, Config.HUNGER_SEK.get());
        int moodEvery = Math.max(5, Config.LAUNE_SEK.get());
        if (seconds % hungerEvery == 0) d.hunger(d.hunger() - 1);
        if (seconds % moodEvery == 0) d.mood(d.mood() - (d.hunger() < 15 ? 3 : 1));
        if (seconds % 20 == 0) d.energy(d.energy() + (dog.isOrderedToSit() ? 3 : 1));
        int robust = d.level(Skill.ROBUSTHEIT);
        if (robust > 0 && d.hunger() > 20 && seconds % Math.max(2, 12 - robust * 2) == 0 && dog.getHealth() < dog.getMaxHealth()) {
            dog.heal(1);
        }
        if (d.hunger() < 15 && seconds % 240 == 0) {
            Fx.sound(dog, SoundEvents.WOLF_WHINE, 1f, 1f);
            Ui.bar(owner, "<#FF8A8A>" + Ui.esc(d.name()) + " hat Hunger! <gray>Gib ihm ein Leckerli oder Fleisch.");
        }
        if (seconds % 5 == 0) applyEffects(dog, d);
        regenArmor(dog, d, seconds);
        int drain = Config.AURA_ENERGIE.get();
        if (d.aura() && drain > 0 && seconds % Math.max(1, 60 / drain) == 0) {
            d.energy(d.energy() - 1);
            if (d.energy() <= 0) {
                d.aura(false);
                Ui.send(owner, Ui.esc(d.name()) + " ist erschöpft – die <#B08CFF>Aura</#B08CFF> erlischt.");
            }
        }
        if (d.aura() && seconds % 60 == 0) Dogs.addXp(dog, Skill.AURA, 1, true);
        if (seconds % 30 == 0) {
            PfotenData.get().update(dog);
            Vec3 last = WALK_TRACK.put(dog.getUUID(), dog.position());
            if (last != null && d.mode() == DogData.Mode.FOLGEN && last.distanceToSqr(dog.position()) > 25 * 25) {
                Dogs.addXp(dog, Skill.BEI_FUSS, 3, true);
            }
        }
    }

    // ------------------------------------------------------------------ Wache

    private static void guard(DogEntity dog, DogData d) {
        Vec3 home = d.guardPos();
        if (home == null) {
            d.guardPos(dog.position());
            return;
        }
        int radius = 6 + 2 * d.level(Skill.BEWACHEN);
        double dist = dog.position().distanceTo(home);
        if (dist > radius + 10) {
            dog.getNavigation().stop();
            dog.teleportTo(home.x, home.y, home.z);
            dog.setTarget(null);
            return;
        }
        LivingEntity target = dog.getTarget();
        if (target != null && (!target.isAlive()
                || target.position().distanceTo(home) > radius + 4 + (dog.isRetaliationTarget(target) ? 8 : 0))) {
            dog.setTarget(null);
            target = null;
        }
        if (target == null) {
            LivingEntity best = nearestGuardTarget(dog, home, radius);
            if (best != null) {
                dog.setTarget(best);
                Fx.sound(dog, SoundEvents.WOLF_GROWL, 1f, 1f);
                Fx.particle(dog, ParticleTypes.ANGRY_VILLAGER, dog.getBbHeight() + 0.3, 1, 0, 0);
            } else if (dist > 1.8) {
                dog.getNavigation().moveTo(home.x, home.y, home.z, 1.0);
            }
        }
    }

    private static LivingEntity nearestGuardTarget(DogEntity dog, Vec3 center, int radius) {
        AABB box = new AABB(center, center).inflate(radius, radius / 2.0 + 2, radius);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : dog.level().getEntitiesOfClass(LivingEntity.class, box, Hostility::isGuardTarget)) {
            double dd = e.distanceToSqr(center);
            if (dd < bestDist && dog.hasLineOfSight(e)) {
                best = e;
                bestDist = dd;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ Bei Fuß

    /** Der Hund läuft dicht rechts neben/hinter dem Besitzer. false = er darf gerade etwas anderes tun. */
    private static boolean heel(DogEntity dog, DogData d, ServerPlayer owner) {
        if (d.level(Skill.BEI_FUSS) < 1) {
            d.heel(false);
            return false;
        }
        if (isFetching(dog) || dog.getTarget() != null) return false;
        if (dog.level() != owner.level() || owner.getAbilities().flying || owner.isFallFlying() || owner.isPassenger()) return false;
        Vec3 o = owner.position();
        Vec3 look = owner.getLookAngle();
        Vec3 fwd = new Vec3(look.x, 0, look.z);
        fwd = fwd.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : fwd.normalize();
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        double side = 0.9 + dog.getBbWidth() / 2;
        Vec3 spot = o.add(right.scale(side)).subtract(fwd.scale(0.4));
        double dist = dog.position().distanceTo(o);
        if (dist > 14) {
            BlockPos p = BlockPos.containing(spot);
            boolean free = dog.level().getBlockState(p).getCollisionShape(dog.level(), p).isEmpty()
                    && dog.level().getBlockState(p.above()).getCollisionShape(dog.level(), p.above()).isEmpty();
            Vec3 to = free ? spot : o;
            dog.getNavigation().stop();
            dog.teleportTo(to.x, to.y, to.z);
            return true;
        }
        double spotDist = dog.position().distanceTo(spot);
        if (spotDist > 1.1) {
            double speed = 1.25 + 0.08 * d.level(Skill.BEI_FUSS) + (spotDist > 5 ? 0.35 : 0);
            dog.getNavigation().moveTo(spot.x, spot.y, spot.z, speed);
        } else {
            dog.getNavigation().stop();
            Vec3 lookAt = o.add(fwd.scale(4));
            dog.getLookControl().setLookAt(lookAt.x, lookAt.y + 1, lookAt.z);
        }
        return true;
    }

    // ------------------------------------------------------------------ Gegenwehr

    /** Der Hund wurde von einem Mob angegriffen: zurückbeißen (30 Sekunden lang darf er diesen Mob jagen). */
    public static void retaliate(DogEntity dog, LivingEntity attacker) {
        if (attacker == null || !attacker.isAlive() || attacker instanceof Player || attacker == dog) return;
        if (attacker instanceof Creeper || attacker instanceof AbstractVillager) return;
        if (attacker instanceof TamableAnimal t && t.isTame() && t.getOwnerUUID() != null && t.getOwnerUUID().equals(dog.getOwnerUUID())) return;
        if (Training.isTraining(dog) || dog.isVehicle()) return;
        dog.retaliateAgainst = attacker.getUUID();
        dog.retaliateUntil = dog.level().getGameTime() + 600;
        Fx.later(1, () -> {
            if (!dog.isAlive() || !attacker.isAlive()) return;
            LivingEntity current = dog.getTarget();
            if (current != null && current.isAlive() && current != attacker) return;
            if (dog.isOrderedToSit()) {
                sit(dog, false);
                if (dog.data().mode() == DogData.Mode.SITZ) dog.data().mode(DogData.Mode.FOLGEN);
            }
            dog.setTarget(attacker);
            Fx.sound(dog, SoundEvents.WOLF_GROWL, 1f, 1.1f);
        });
    }

    private static boolean escort(DogEntity dog, DogData d, ServerPlayer owner) {
        if (dog.level() != owner.level()) return false;
        int radius = 6 + 2 * d.level(Skill.BEWACHEN);
        LivingEntity target = dog.getTarget();
        if (target != null) {
            if (dog.isRetaliationTarget(target)) return true;
            boolean tooFar = target.distanceToSqr(owner) > (radius + 6) * (radius + 6);
            if (!target.isAlive() || tooFar || !Hostility.isHostile(target) && !(target instanceof Player)) {
                dog.setTarget(null);
                return false;
            }
            return true;
        }
        LivingEntity best = nearestGuardTarget(dog, owner.position(), radius);
        if (best == null) return false;
        dog.setTarget(best);
        Fx.sound(dog, SoundEvents.WOLF_GROWL, 1f, 1f);
        Fx.particle(dog, ParticleTypes.ANGRY_VILLAGER, dog.getBbHeight() + 0.3, 1, 0, 0);
        return true;
    }

    // ------------------------------------------------------------------ Aura

    private static void aura(DogEntity dog, DogData d) {
        int level = d.level(Skill.AURA);
        if (level < 1) {
            d.aura(false);
            return;
        }
        Vec3 center = dog.position();
        AABB box = dog.getBoundingBox().inflate(AURA_RADIUS, AURA_RADIUS / 2.0, AURA_RADIUS);
        for (Mob mob : dog.level().getEntitiesOfClass(Mob.class, box, m -> Hostility.scaredBy(m, level))) {
            Vec3 away = mob.position().subtract(center);
            away = new Vec3(away.x, 0, away.z);
            away = away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize();
            LivingEntity t = mob.getTarget();
            if (t != null && t.distanceToSqr(center) < (AURA_RADIUS + 4) * (AURA_RADIUS + 4)) mob.setTarget(null);
            if (mob instanceof Creeper c) c.setSwellDir(-1);
            if (mob instanceof Phantom || mob instanceof FlyingMob) {
                mob.setDeltaMovement(away.x * 0.6, 0.25, away.z * 0.6);
                mob.hurtMarked = true;
            } else {
                Vec3 flee = center.add(away.scale(AURA_RADIUS + 4));
                mob.getNavigation().moveTo(flee.x, mob.getY(), flee.z, 1.35);
            }
            if (dog.brainTicks % 60 == 0) Fx.particle(mob, ParticleTypes.SMOKE, mob.getEyeHeight(), 3, 0.2, 0.01);
        }
        if (dog.brainTicks % 40 == 0) {
            double radius = 0.9 * Math.max(0.7, dog.visualScale());
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * i / 12;
                Fx.particle(dog, ParticleTypes.SOUL_FIRE_FLAME, center.x + Math.cos(a) * radius, center.y + 0.15,
                        center.z + Math.sin(a) * radius, 1, 0, 0, 0, 0);
            }
        }
    }

    // ------------------------------------------------------------------ Effekte & Rüstung

    public static void applyEffects(DogEntity dog, DogData d) {
        List<Elixir> active = d.effects();
        int slots = d.effectSlots();
        if (active.size() > slots) {
            active = new java.util.ArrayList<>(active.subList(0, slots));
            d.effects(active);
        }
        for (Elixir e : Elixir.values()) {
            if (active.contains(e)) {
                dog.addEffect(new MobEffectInstance(e.type(), 20 * 12, 0, true, false, true));
            } else {
                MobEffectInstance cur = dog.getEffect(e.type());
                if (cur != null && cur.isAmbient() && cur.getDuration() <= 20 * 12) dog.removeEffect(e.type());
            }
        }
    }

    private static void regenArmor(DogEntity dog, DogData d, long seconds) {
        if (System.currentTimeMillis() - dog.lastArmorHit < 8_000) return;
        if (dog.getTarget() != null) return;
        double max = d.maxArmor();
        double cur = d.armor();
        if (cur < max && seconds % 2 == 0) {
            d.armor(cur + 1);
            dog.applyArmor();
            if (cur + 1 >= max) Fx.sound(dog, SoundEvents.ARMOR_EQUIP_CHAIN, 0.5f, 1.4f);
        }
    }

    /** Vor dem Schaden am Hund. @return false = Schaden verhindern */
    public static boolean onHurt(DogEntity dog, DamageSource source, float amount) {
        Entity attacker = source.getEntity();
        if (attacker instanceof Player p) {
            if (Dogs.isOwner(dog, p) && !Config.BESITZER_VERLETZEN.get()) return false;
            Care.forgetCalm(dog.getUUID(), p.getUUID());
        }
        if (dog.isInvulnerableTo(source) || dog.invulnerableTime > 10 || attacker == null) return true;
        if (attacker instanceof LivingEntity le && !(attacker instanceof Player)) retaliate(dog, le);
        DogData d = dog.data();
        double before = d.armor();
        dog.lastArmorHit = System.currentTimeMillis();
        if (before <= 0) return true;
        double loss = Math.max(1, Math.round(amount / 3.0));
        d.armor(before - loss);
        dog.applyArmor();
        ServerPlayer owner = Dogs.owner(dog);
        if (d.armor() <= 0) {
            Fx.sound(dog, SoundEvents.SHIELD_BREAK, 0.8f, 1.1f);
            if (owner != null) Ui.bar(owner, "<#FF8A8A>" + Ui.esc(d.name()) + "s Rüstung ist aufgebraucht!");
        } else if (owner != null && owner.level() == dog.level() && owner.distanceToSqr(dog) < 32 * 32) {
            Ui.bar(owner, "<#A9B4C2>🛡 " + Ui.esc(d.name()) + ": Rüstung " + Ui.bar(d.armor(), d.maxArmor(), 10, "#A9B4C2")
                    + " <white>" + (int) d.armor() + "/" + d.maxArmor());
        }
        return true;
    }

    // ------------------------------------------------------------------ Apportieren

    public static boolean isBall(ItemEntity item) {
        return item.getItem().is(PfotenItems.BALL.get());
    }

    public static void throwBall(ServerPlayer player, ItemStack hand) {
        ItemStack one = hand.copyWithCount(1);
        if (!player.getAbilities().instabuild) hand.shrink(1);
        Vec3 eye = player.getEyePosition();
        Vec3 dir = player.getLookAngle();
        ItemEntity item = new ItemEntity(player.level(), eye.x + dir.x * 0.4, eye.y + dir.y * 0.4 - 0.2, eye.z + dir.z * 0.4, one);
        item.setDeltaMovement(dir.scale(1.15).add(0, 0.12, 0));
        item.setPickUpDelay(30);
        item.setThrower(player.getUUID());
        player.level().addFreshEntity(item);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.8f, 0.8f);

        DogEntity best = null;
        double bestDist = 32 * 32;
        for (DogEntity w : Dogs.loadedDogs(player.getUUID())) {
            DogData d = w.data();
            if (w.isOrderedToSit() || d.mode() != DogData.Mode.FOLGEN || isFetching(w) || Training.isTraining(w)
                    || w.level() != player.level() || w.isVehicle() || !w.getMainHandItem().isEmpty()) continue;
            double dd = w.distanceToSqr(player);
            if (dd < bestDist) {
                best = w;
                bestDist = dd;
            }
        }
        if (best != null) {
            Fetch f = new Fetch();
            f.target = item;
            f.ball = true;
            f.started = System.currentTimeMillis();
            FETCHES.put(best.getUUID(), f);
            Fx.sound(best, SoundEvents.WOLF_AMBIENT, 1f, 1.5f);
        }
    }

    private static void fetch(DogEntity dog, DogData d, ServerPlayer owner) {
        Fetch f = FETCHES.get(dog.getUUID());
        long now = System.currentTimeMillis();
        if (f == null) {
            if (!dog.getMainHandItem().isEmpty()) {
                // trägt noch etwas im Maul (z. B. nach dem Laden) → zurückbringen
                f = new Fetch();
                f.started = now;
                FETCHES.put(dog.getUUID(), f);
            } else {
                if (!d.fetchEnabled() || d.level(Skill.APPORTIEREN) < 1 || dog.brainTicks % 40 != 0) return;
                ItemEntity loot = findLoot(dog, d, owner);
                if (loot == null) return;
                f = new Fetch();
                f.target = loot;
                f.started = now;
                FETCHES.put(dog.getUUID(), f);
            }
        }
        if (dog.level() != owner.level()) {
            finishFetch(dog, f, owner, false);
            return;
        }
        double reach = 1.8 + dog.getBbWidth() / 2;
        if (dog.getMainHandItem().isEmpty()) {
            if (f.target == null || !f.target.isAlive() || now - f.started > 15_000) {
                finishFetch(dog, f, owner, false);
                return;
            }
            double speed = 1.35 + 0.08 * d.level(Skill.APPORTIEREN);
            dog.getNavigation().moveTo(f.target, speed);
            if (dog.distanceToSqr(f.target) < reach * reach && f.target.onGround()) {
                ItemStack stack = f.target.getItem().copy();
                f.thrownDistance = f.target.distanceTo(owner);
                f.target.discard();
                f.target = null;
                f.started = now;
                dog.setItemSlot(EquipmentSlot.MAINHAND, stack);
                Fx.sound(dog, SoundEvents.ITEM_PICKUP, 0.8f, 0.9f);
            }
        } else {
            dog.getNavigation().moveTo(owner, 1.3);
            double give = 2.4 + dog.getBbWidth() / 2;
            if (dog.distanceToSqr(owner) < give * give) {
                finishFetch(dog, f, owner, true);
            } else if (now - f.started > 20_000) {
                Dogs.teleportToOwner(dog, owner);
            }
        }
    }

    private static ItemEntity findLoot(DogEntity dog, DogData d, ServerPlayer owner) {
        double r = 3 + 2 * d.level(Skill.APPORTIEREN);
        ItemEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (ItemEntity item : dog.level().getEntitiesOfClass(ItemEntity.class, dog.getBoundingBox().inflate(r, 3, r))) {
            if (!item.onGround() || item.getAge() < 40 || isBall(item)) continue;
            Entity thrower = item.getOwner();
            if (thrower != null && thrower.getUUID().equals(owner.getUUID())) continue;
            if (isTargeted(item) || item.distanceToSqr(owner) > 24 * 24) continue;
            double dd = item.distanceToSqr(dog);
            if (dd < bestDist) {
                best = item;
                bestDist = dd;
            }
        }
        return best;
    }

    private static boolean isTargeted(ItemEntity item) {
        for (Fetch f : FETCHES.values()) if (f.target == item) return true;
        return false;
    }

    private static void finishFetch(DogEntity dog, Fetch f, ServerPlayer owner, boolean delivered) {
        FETCHES.remove(dog.getUUID());
        ItemStack carry = dog.getMainHandItem();
        if (carry.isEmpty()) return;
        dog.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        if (!delivered || owner == null) {
            dog.spawnAtLocation(carry);
            return;
        }
        Dogs.give(owner, carry);
        Fx.ping(owner, SoundEvents.ITEM_PICKUP, 0.6f, 1.2f);
        Fx.particle(dog, ParticleTypes.HEART, dog.getBbHeight() + 0.2, 2, 0.2, 0);
        DogData d = dog.data();
        d.mood(d.mood() + (f.ball ? 3 : 1));
        if (f.ball && f.thrownDistance >= 5) {
            int xp = Dogs.addXp(dog, Skill.APPORTIEREN, 4 + Math.min(6, f.thrownDistance / 3), true);
            if (xp > 0) Ui.bar(owner, "<#FFD36B>Apportieren <gray>+" + xp + " XP  <dark_gray>|</dark_gray>  <white>Braver Hund!");
            d.energy(d.energy() - 1);
        } else if (!f.ball) {
            Dogs.addXp(dog, Skill.APPORTIEREN, 1, true);
        }
    }

    // ------------------------------------------------------------------ Schnüffeln

    public static void sniff(DogEntity dog, ServerPlayer owner) {
        DogData d = dog.data();
        int level = d.level(Skill.SPUERNASE);
        long now = System.currentTimeMillis();
        Long until = SNIFF_COOLDOWN.get(dog.getUUID());
        if (until != null && until > now) {
            Ui.send(owner, Ui.esc(d.name()) + "s Nase braucht noch <white>" + ((until - now) / 1000 + 1) + "s</white> Pause.");
            return;
        }
        if (d.energy() < 4) {
            Ui.send(owner, Ui.esc(d.name()) + " ist zu müde zum Schnüffeln.");
            return;
        }
        SNIFF_COOLDOWN.put(dog.getUUID(), now + 25_000);
        d.energy(d.energy() - 3);
        dog.setIsInterested(true);
        Fx.sound(dog, SoundEvents.SNIFFER_SNIFFING, 1f, 1.6f);
        Fx.particle(dog, ParticleTypes.WAX_OFF, 0.4, 10, 0.4, 0);
        Fx.later(40, () -> dog.setIsInterested(false));

        StringBuilder result = new StringBuilder();
        int radius = 12 + 8 * level;
        int count = 0;
        for (Mob m : dog.level().getEntitiesOfClass(Mob.class, dog.getBoundingBox().inflate(radius, radius / 2.0, radius), e -> e instanceof Enemy)) {
            m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 20 * (5 + 2 * level), 0, false, false));
            count++;
        }
        result.append(count == 0 ? "riecht keine Monster" : "wittert <#FF8A8A>" + count + " Monster</#FF8A8A>");

        if (level >= 3) {
            int r = 6 + 2 * level;
            BlockPos center = dog.blockPosition();
            BlockPos best = null;
            BlockState bestState = null;
            int bestTier = -1;
            double bestDist = Double.MAX_VALUE;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    for (int dz = -r; dz <= r; dz++) {
                        p.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                        BlockState state = dog.level().getBlockState(p);
                        int tier = oreTier(state, level);
                        if (tier < 0) continue;
                        double dist = dx * dx + dy * dy + dz * dz;
                        if (tier > bestTier || tier == bestTier && dist < bestDist) {
                            best = p.immutable();
                            bestState = state;
                            bestTier = tier;
                            bestDist = dist;
                        }
                    }
                }
            }
            if (best != null) {
                result.append(" und <#C59BFF>").append(Ui.esc(oreName(bestState))).append("</#C59BFF> in ")
                        .append((int) Math.sqrt(bestDist)).append(" Blöcken");
                trail(dog, owner, Vec3.atCenterOf(best), bestTier);
            } else {
                result.append(", aber keine Erze in der Nähe");
            }
        }
        Ui.send(owner, "<white>" + Ui.esc(d.name()) + "</white> " + result + ".");
        Dogs.addXp(dog, Skill.SPUERNASE, 5, true);
    }

    private static int oreTier(BlockState state, int level) {
        for (int t = 0; t < ORES.size() && t <= level - 3; t++) if (ORES.get(t).contains(state.getBlock())) return t;
        // Erze aus anderen Mods (forge:ores) zählen wie einfache Erze
        if (state.is(Tags.Blocks.ORES)) return 0;
        return -1;
    }

    private static String oreName(BlockState state) {
        Block b = state.getBlock();
        if (b == Blocks.COAL_ORE || b == Blocks.DEEPSLATE_COAL_ORE) return "Kohle";
        if (b == Blocks.COPPER_ORE || b == Blocks.DEEPSLATE_COPPER_ORE) return "Kupfer";
        if (b == Blocks.IRON_ORE || b == Blocks.DEEPSLATE_IRON_ORE) return "Eisen";
        if (b == Blocks.GOLD_ORE || b == Blocks.DEEPSLATE_GOLD_ORE || b == Blocks.NETHER_GOLD_ORE) return "Gold";
        if (b == Blocks.REDSTONE_ORE || b == Blocks.DEEPSLATE_REDSTONE_ORE) return "Redstone";
        if (b == Blocks.LAPIS_ORE || b == Blocks.DEEPSLATE_LAPIS_ORE) return "Lapislazuli";
        if (b == Blocks.NETHER_QUARTZ_ORE) return "Quarz";
        if (b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE) return "Diamanten";
        if (b == Blocks.EMERALD_ORE || b == Blocks.DEEPSLATE_EMERALD_ORE) return "Smaragde";
        if (b == Blocks.ANCIENT_DEBRIS) return "Antiken Schrott";
        return b.getName().getString();
    }

    private static void trail(DogEntity dog, ServerPlayer owner, Vec3 target, int tier) {
        int color = switch (tier) {
            case 2 -> 0x5FF0FF;
            case 1 -> 0xFFD24A;
            default -> 0xD9D9D9;
        };
        DustParticleOptions dust = new DustParticleOptions(new Vector3f(((color >> 16) & 255) / 255f, ((color >> 8) & 255) / 255f,
                (color & 255) / 255f), 1.1f);
        int[] runs = {0};
        Fx.repeat(0, 5, () -> {
            if (!dog.isAlive() || owner.hasDisconnected() || runs[0]++ > 24) return false;
            if (owner.level() != dog.level()) return true;
            Vec3 from = dog.position().add(0, 0.5, 0);
            Vec3 dir = target.subtract(from);
            double len = dir.length();
            if (len < 0.5) return true;
            dir = dir.normalize();
            ServerLevel sl = (ServerLevel) dog.level();
            for (double t = 0.5; t < len; t += 0.6) {
                Vec3 pt = from.add(dir.scale(t));
                sl.sendParticles(owner, dust, true, pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
            }
            return true;
        });
    }

    // ------------------------------------------------------------------ Pfeife

    public static void whistle(ServerPlayer player, boolean sneaking) {
        long now = System.currentTimeMillis();
        Long last = WHISTLE_COOLDOWN.get(player.getUUID());
        if (last != null && now - last < 1500) return;
        WHISTLE_COOLDOWN.put(player.getUUID(), now);
        List<PfotenData.Entry> entries = PfotenData.get().of(player.getUUID());
        if (entries.isEmpty()) {
            Ui.send(player, "Du hast noch keinen Hund. <white>/hund tierheim</white>");
            return;
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.NOTE_BLOCK_FLUTE.value(),
                SoundSource.PLAYERS, 1f, 2f);
        if (sneaking) {
            List<DogEntity> near = Dogs.loadedDogs(player.getUUID()).stream()
                    .filter(w -> w.level() == player.level() && w.distanceToSqr(player) < 40 * 40 && !w.isVehicle()).toList();
            boolean anyStanding = near.stream().anyMatch(w -> !w.isOrderedToSit());
            for (DogEntity w : near) setMode(w, anyStanding ? DogData.Mode.SITZ : DogData.Mode.FOLGEN);
            Ui.bar(player, anyStanding ? "<#7FD1FF><b>Sitz!</b>" : "<#9CFF8A><b>Auf, komm!</b>");
            return;
        }
        int called = 0, skipped = 0;
        for (PfotenData.Entry e : entries) {
            if (!e.callable) {
                skipped++;
                continue;
            }
            DogEntity w = Dogs.loaded(e.dog);
            if (w != null) {
                if (w.isVehicle()) continue;
                boolean canTeleport = w.data().level(Skill.GEHORSAM) >= 2
                        || w.level() == player.level() && w.distanceToSqr(player) < 64 * 64;
                if (!canTeleport) continue;
                Dogs.teleportToOwner(w, player);
                called++;
            } else if (e.obedience >= 2) {
                Dogs.call(player, e, () -> {
                });
                called++;
            }
        }
        String extra = skipped > 0 ? " <dark_gray>(" + skipped + " bleiben, wo sie sind)" : "";
        Ui.bar(player, called > 0 ? "<#9CFF8A>Pfiff! <gray>" + called + " Hund(e) kommen." + extra
                : skipped > 0 ? "<gray>Kein Hund ist zum Rufen eingestellt. <dark_gray>(Schleichen + Linksklick)"
                : "<gray>Kein Hund hört dich. <dark_gray>(Gehorsam Lv2 für weite Rufe)");
    }

    // ------------------------------------------------------------------ Reiten an/aus

    public static void toggleRide(ServerPlayer player, DogEntity dog) {
        DogData d = dog.data();
        if (d.ride()) {
            disableRide(dog, player);
            return;
        }
        if (dog.isBaby()) {
            Ui.send(player, "Welpen sind noch zu klein zum Reiten – warte, bis " + Ui.esc(d.name()) + " ausgewachsen ist.");
            return;
        }
        int need = Config.REITEN_MIN_GEHORSAM.get();
        if (d.level(Skill.GEHORSAM) < need) {
            Ui.send(player, "Für den Reitmodus braucht " + Ui.esc(d.name()) + " <#7FD1FF>Gehorsam Lv" + need + "</#7FD1FF>.");
            return;
        }
        d.ride(true);
        d.heel(false);
        setMode(dog, DogData.Mode.FOLGEN);
        Fx.sound(dog, SoundEvents.WOLF_GROWL, 1.2f, 0.5f);
        Fx.sound(dog, SoundEvents.RAVAGER_ROAR, 0.5f, 1.4f);
        dog.animateScaleTo(dog.targetScale());
        dog.applyAttributes();
        Ui.send(player, Ui.esc(d.name()) + " wächst zu voller Größe! <white>Rechtsklick</white> zum Aufsitzen, "
                + "<white>WASD</white> lenken, <white>Leertaste</white> springen (im Wasser: auftauchen), <white>Sprinten</white> = schneller, "
                + "<white>Schleichen</white> = absteigen.");
    }

    public static void disableRide(DogEntity dog, ServerPlayer notify) {
        DogData d = dog.data();
        d.ride(false);
        dog.ejectPassengers();
        Fx.sound(dog, SoundEvents.WOLF_GROWL, 1.2f, 1.3f);
        dog.animateScaleTo(dog.targetScale());
        dog.applyAttributes();
        if (notify != null) Ui.send(notify, Ui.esc(d.name()) + " ist wieder normal groß.");
    }

    public static boolean tryMount(ServerPlayer player, DogEntity dog) {
        if (!dog.isRideMode() || dog.isVehicle() || dog.isBaby() || dog.isGrowing()) return false;
        sit(dog, false);
        dog.data().mode(DogData.Mode.FOLGEN);
        dog.setTarget(null);
        dog.getNavigation().stop();
        player.startRiding(dog);
        Fx.sound(dog, SoundEvents.HORSE_SADDLE, 0.8f, 0.8f);
        Ui.bar(player, "<#9CFF8A>WASD</#9CFF8A> <gray>lenken ·</gray> <#9CFF8A>Leertaste</#9CFF8A> <gray>springen/auftauchen ·</gray> "
                + "<#9CFF8A>Sprinten</#9CFF8A> <gray>schneller ·</gray> <#9CFF8A>Schleichen</#9CFF8A> <gray>absteigen");
        return true;
    }
}
