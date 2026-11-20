package de.pfotenfreunde.dog;

import com.destroystokyo.paper.entity.ai.Goal;
import com.destroystokyo.paper.entity.ai.VanillaGoal;
import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.gui.Ui;
import de.pfotenfreunde.item.CustomItems;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Laufendes Verhalten: Bedürfnisse, Apportieren, Wache, Schnüffeln, Pfeife. */
public final class DogBehavior {

    private static final List<List<Material>> ORES = List.of(
            List.of(Material.COAL_ORE, Material.DEEPSLATE_COAL_ORE, Material.COPPER_ORE, Material.DEEPSLATE_COPPER_ORE,
                    Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE),
            List.of(Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE, Material.NETHER_GOLD_ORE, Material.REDSTONE_ORE,
                    Material.DEEPSLATE_REDSTONE_ORE, Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE, Material.NETHER_QUARTZ_ORE),
            List.of(Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE, Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE,
                    Material.ANCIENT_DEBRIS));

    private static final class Fetch {
        Item target;
        ItemStack carrying;
        ItemDisplay display;
        boolean ball;
        long started;
        double thrownDistance;
    }

    private final Pfotenfreunde plugin;
    private final NamespacedKey ballKey;
    private final Map<UUID, Fetch> fetches = new HashMap<>();
    private final Map<UUID, Goal<Wolf>> removedFollowGoals = new HashMap<>();
    private final Map<UUID, Long> sniffCooldown = new HashMap<>();
    private final Map<UUID, Location> walkTrack = new HashMap<>();
    private long seconds;

    public DogBehavior(Pfotenfreunde plugin) {
        this.plugin = plugin;
        this.ballKey = new NamespacedKey(plugin, "ball_owner");
    }

    public void start() {
        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                ticks += 5;
                tickBehavior();
                if (ticks % 20 == 0) tickSecond();
            }
        }.runTaskTimer(plugin, 40L, 5L);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickCarry();
            }
        }.runTaskTimer(plugin, 40L, 1L);
    }

    public void shutdown() {
        for (Map.Entry<UUID, Fetch> e : fetches.entrySet()) {
            Fetch f = e.getValue();
            Wolf w = plugin.dogs().loaded(e.getKey());
            if (f.carrying != null && w != null) w.getWorld().dropItemNaturally(w.getLocation(), f.carrying);
            if (f.display != null) f.display.remove();
        }
        fetches.clear();
        for (Map.Entry<UUID, Goal<Wolf>> e : removedFollowGoals.entrySet()) {
            Wolf w = plugin.dogs().loaded(e.getKey());
            if (w != null) Bukkit.getMobGoals().addGoal(w, 6, e.getValue());
        }
        removedFollowGoals.clear();
    }

    // ------------------------------------------------------------------ Modi

    public void setMode(Wolf wolf, DogData.Mode mode) {
        DogData d = new DogData(wolf);
        d.mode(mode);
        switch (mode) {
            case FOLGEN -> {
                wolf.setSitting(false);
                restoreFollow(wolf);
            }
            case SITZ -> {
                wolf.setSitting(true);
                wolf.setTarget(null);
                restoreFollow(wolf);
            }
            case WACHE -> {
                d.guardPos(wolf.getLocation());
                wolf.setSitting(false);
                suppressFollow(wolf);
                wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_GROWL, 0.7f, 1.2f);
            }
        }
    }

    /** Wird beim Laden eines Hundes aufgerufen (Ziele sind nach dem Laden zurückgesetzt). */
    public void onLoad(Wolf wolf) {
        removedFollowGoals.remove(wolf.getUniqueId());
        if (new DogData(wolf).mode() == DogData.Mode.WACHE) suppressFollow(wolf);
    }

    private void suppressFollow(Wolf wolf) {
        if (removedFollowGoals.containsKey(wolf.getUniqueId())) return;
        Goal<Wolf> goal = goalOf(wolf);
        if (goal != null) {
            Bukkit.getMobGoals().removeGoal(wolf, goal);
            removedFollowGoals.put(wolf.getUniqueId(), goal);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Goal<Wolf> goalOf(Wolf wolf) {
        Goal goal = Bukkit.getMobGoals().getGoal((org.bukkit.entity.Tameable) wolf, VanillaGoal.FOLLOW_OWNER);
        return (Goal<Wolf>) goal;
    }

    private void restoreFollow(Wolf wolf) {
        if (fetches.containsKey(wolf.getUniqueId()) || new DogData(wolf).mode() == DogData.Mode.WACHE) return;
        Goal<Wolf> goal = removedFollowGoals.remove(wolf.getUniqueId());
        if (goal != null) Bukkit.getMobGoals().addGoal(wolf, 6, goal);
    }

    // ------------------------------------------------------------------ Takt

    private void tickBehavior() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            for (Wolf wolf : plugin.dogs().loadedDogs(player.getUniqueId())) {
                if (plugin.training().isTraining(wolf)) continue;
                DogData d = new DogData(wolf);
                syncMode(wolf, d);
                if (d.aura()) aura(wolf, d);
                if (d.mode() == DogData.Mode.WACHE) {
                    guard(wolf, d);
                    continue;
                }
                if (wolf.isSitting() || !wolf.getPassengers().isEmpty()) continue; // geritten: nicht selbst laufen
                if (d.escort() && escort(wolf, d, player)) continue;
                if (d.heel() && d.mode() == DogData.Mode.FOLGEN && heel(wolf, d, player)) continue;
                fetch(wolf, d, player);
            }
        }
        // Fetch-Zustände von verschwundenen Hunden aufräumen
        Iterator<Map.Entry<UUID, Fetch>> it = fetches.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Fetch> e = it.next();
            Wolf w = plugin.dogs().loaded(e.getKey());
            if (w == null || DogManager.owner(w) == null) {
                Fetch f = e.getValue();
                if (f.display != null) f.display.remove();
                if (f.carrying != null && w != null) w.getWorld().dropItemNaturally(w.getLocation(), f.carrying);
                it.remove();
                if (w != null) restoreFollow(w);
            }
        }
    }

    private void syncMode(Wolf wolf, DogData d) {
        // Spieler kann per Rechtsklick (Vanilla) Sitz umschalten
        if (d.mode() == DogData.Mode.WACHE && wolf.isSitting()) {
            d.mode(DogData.Mode.SITZ);
            restoreFollow(wolf);
        } else if (d.mode() == DogData.Mode.SITZ && !wolf.isSitting()) {
            d.mode(DogData.Mode.FOLGEN);
        } else if (d.mode() == DogData.Mode.FOLGEN && wolf.isSitting()) {
            d.mode(DogData.Mode.SITZ);
        }
    }

    private void tickSecond() {
        seconds++;
        int hungerEvery = Math.max(5, plugin.getConfig().getInt("bedarf.hunger-intervall-sekunden", 75));
        int moodEvery = Math.max(5, plugin.getConfig().getInt("bedarf.laune-intervall-sekunden", 120));
        for (Player player : Bukkit.getOnlinePlayers()) {
            for (Wolf wolf : plugin.dogs().loadedDogs(player.getUniqueId())) {
                DogData d = new DogData(wolf);
                if (seconds % hungerEvery == 0) d.hunger(d.hunger() - 1);
                if (seconds % moodEvery == 0) d.mood(d.mood() - (d.hunger() < 15 ? 3 : 1));
                if (seconds % 20 == 0) d.energy(d.energy() + (wolf.isSitting() ? 3 : 1));
                int robust = d.level(Skill.ROBUSTHEIT);
                if (robust > 0 && d.hunger() > 20 && seconds % Math.max(2, 12 - robust * 2) == 0
                        && wolf.getHealth() < DogManager.maxHealth(wolf)) {
                    wolf.setHealth(Math.min(DogManager.maxHealth(wolf), wolf.getHealth() + 1));
                }
                if (d.hunger() < 15 && seconds % 240 == 0) {
                    wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_WHINE, 1f, 1f);
                    player.sendActionBar(Ui.mm("<#FF8A8A>" + Ui.esc(d.name()) + " hat Hunger! <gray>Gib ihm ein Leckerli oder Fleisch."));
                }
                // Trank-Effekte auffrischen (kurze Dauer, damit Abschalten sofort wirkt)
                if (seconds % 5 == 0) applyEffects(wolf, d);
                // Rüstung regeneriert außerhalb des Kampfes
                regenArmor(wolf, d);
                // Aura kostet etwas Energie; ohne Energie erlischt sie
                int drain = plugin.getConfig().getInt("aura.energie-pro-minute", 2);
                if (d.aura() && drain > 0 && seconds % Math.max(1, 60 / drain) == 0) {
                    d.energy(d.energy() - 1);
                    if (d.energy() <= 0) {
                        d.aura(false);
                        player.sendMessage(Ui.msg(Ui.esc(d.name()) + " ist erschöpft – die <#B08CFF>Aura</#B08CFF> erlischt."));
                    }
                }
                if (d.aura() && seconds % 60 == 0) plugin.dogs().addXp(wolf, Skill.AURA, 1, true);
                if (seconds % 30 == 0) {
                    plugin.index().update(wolf);
                    Location last = walkTrack.put(wolf.getUniqueId(), wolf.getLocation());
                    if (last != null && last.getWorld() == wolf.getWorld() && d.mode() == DogData.Mode.FOLGEN
                            && last.distanceSquared(wolf.getLocation()) > 25 * 25) {
                        plugin.dogs().addXp(wolf, Skill.BEI_FUSS, 3, true);
                    }
                }
            }
        }
        if (seconds % 60 == 0) plugin.index().save();
    }

    // ------------------------------------------------------------------ Wache

    private void guard(Wolf wolf, DogData d) {
        Location home = d.guardPos();
        if (home == null || home.getWorld() != wolf.getWorld()) {
            d.guardPos(wolf.getLocation());
            return;
        }
        int radius = 6 + 2 * d.level(Skill.BEWACHEN);
        double dist = wolf.getLocation().distance(home);
        if (dist > radius + 10) {
            wolf.teleport(home);
            wolf.setTarget(null);
            return;
        }
        LivingEntity target = wolf.getTarget();
        if (target != null && (target.isDead() || target.getLocation().distance(home) > radius + 4 + (isRetaliationTarget(wolf, target) ? 8 : 0))) {
            wolf.setTarget(null);
            target = null;
        }
        if (target == null) {
            LivingEntity best = null;
            double bestDist = Double.MAX_VALUE;
            for (Entity e : home.getWorld().getNearbyEntities(home, radius, radius / 2.0 + 2, radius)) {
                if (!Hostility.isGuardTarget(e)) continue;
                LivingEntity m = (LivingEntity) e;
                double dd = m.getLocation().distanceSquared(home);
                if (dd < bestDist && wolf.hasLineOfSight(m)) {
                    best = m;
                    bestDist = dd;
                }
            }
            if (best != null) {
                wolf.setTarget(best);
                wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_GROWL, 1f, 1f);
                wolf.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, wolf.getLocation().add(0, wolf.getHeight() + 0.3, 0), 1);
            } else if (dist > 1.8) {
                wolf.getPathfinder().moveTo(home, 1.0);
            }
        }
    }

    // ------------------------------------------------------------------ Begleitschutz

    /** Bewachen im Bei-Fuß-Modus: verteidigt die Umgebung des Besitzers. @return true, wenn gerade gekämpft wird */
    /**
     * "Bei Fuß": Der Hund läuft dicht rechts neben/hinter dem Besitzer und streunt nicht herum.
     * Gibt false zurück, wenn er gerade etwas anderes tun darf (Ball holen, kämpfen).
     */
    private boolean heel(Wolf wolf, DogData d, Player owner) {
        if (d.level(Skill.BEI_FUSS) < 1) {
            d.heel(false);
            return false;
        }
        if (fetches.containsKey(wolf.getUniqueId()) || wolf.getTarget() != null) return false;
        if (wolf.getWorld() != owner.getWorld() || owner.isFlying() || owner.isGliding() || owner.isInsideVehicle()) return false;
        Location o = owner.getLocation();
        Vector fwd = o.getDirection().setY(0);
        if (fwd.lengthSquared() < 1e-4) fwd = new Vector(0, 0, 1);
        fwd.normalize();
        Vector right = new Vector(-fwd.getZ(), 0, fwd.getX());
        double side = 0.9 + wolf.getWidth() / 2;
        Location spot = o.clone().add(right.multiply(side)).subtract(fwd.multiply(0.4));
        double dist = wolf.getLocation().distance(o);
        if (dist > 14) {
            // zu weit weg (z. B. durch Teleport/Elytra) – direkt neben dich holen
            if (spot.getBlock().isPassable() && spot.clone().add(0, 1, 0).getBlock().isPassable()) wolf.teleport(spot.setDirection(fwd));
            else wolf.teleport(o);
            return true;
        }
        double spotDist = wolf.getLocation().distance(spot);
        if (spotDist > 1.1) {
            double speed = 1.25 + 0.08 * d.level(Skill.BEI_FUSS) + (spotDist > 5 ? 0.35 : 0);
            wolf.getPathfinder().moveTo(spot, speed);
        } else {
            wolf.getPathfinder().stopPathfinding();
            wolf.lookAt(o.clone().add(fwd.multiply(4)).add(0, 1, 0));
        }
        return true;
    }

    // ------------------------------------------------------------------ Gegenwehr

    private record Retaliation(UUID attacker, long until) {
    }

    /** Wer den Hund zuletzt angegriffen hat – gegen den darf er sich wehren (auch wenn es kein "Monster" ist). */
    private final Map<UUID, Retaliation> retaliations = new java.util.HashMap<>();

    /** Der Hund wurde von einem Mob angegriffen: zurückbeißen. */
    public void retaliate(Wolf wolf, LivingEntity attacker) {
        if (attacker == null || attacker.isDead() || attacker instanceof Player || attacker == wolf) return;
        if (attacker instanceof org.bukkit.entity.Creeper || attacker instanceof org.bukkit.entity.AbstractVillager) return;
        if (attacker instanceof org.bukkit.entity.Tameable t && t.isTamed() && t.getOwnerUniqueId() != null
                && t.getOwnerUniqueId().equals(wolf.getOwnerUniqueId())) return; // eigene Tiere nicht
        if (plugin.training().isTraining(wolf) || !wolf.getPassengers().isEmpty()) return;
        retaliations.put(wolf.getUniqueId(), new Retaliation(attacker.getUniqueId(), System.currentTimeMillis() + 30_000L));
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!wolf.isValid() || attacker.isDead()) return;
            LivingEntity current = wolf.getTarget();
            if (current != null && !current.isDead() && current != attacker) return; // kämpft schon
            if (wolf.isSitting()) wolf.setSitting(false);
            wolf.setTarget(attacker);
            wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_GROWL, 1f, 1.1f);
        });
    }

    public boolean isRetaliationTarget(Wolf wolf, Entity target) {
        Retaliation r = retaliations.get(wolf.getUniqueId());
        if (r == null || target == null) return false;
        if (System.currentTimeMillis() > r.until() || target.isDead() && r.attacker().equals(target.getUniqueId())) {
            retaliations.remove(wolf.getUniqueId());
            return false;
        }
        return r.attacker().equals(target.getUniqueId());
    }

    private boolean escort(Wolf wolf, DogData d, Player owner) {
        if (wolf.getWorld() != owner.getWorld()) return false;
        int radius = 6 + 2 * d.level(Skill.BEWACHEN);
        LivingEntity target = wolf.getTarget();
        if (target != null) {
            boolean tooFar = target.getLocation().distanceSquared(owner.getLocation()) > (radius + 6) * (radius + 6);
            if (isRetaliationTarget(wolf, target)) return true; // wehrt sich gerade
            if (target.isDead() || tooFar || !Hostility.isHostile(target) && !(target instanceof Player)) {
                wolf.setTarget(null);
                return false;
            }
            return true;
        }
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : owner.getNearbyEntities(radius, radius / 2.0 + 2, radius)) {
            if (!Hostility.isGuardTarget(e)) continue;
            double dd = e.getLocation().distanceSquared(owner.getLocation());
            if (dd < bestDist && wolf.hasLineOfSight(e)) {
                best = (LivingEntity) e;
                bestDist = dd;
            }
        }
        if (best == null) return false;
        wolf.setTarget(best);
        wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_GROWL, 1f, 1f);
        wolf.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, wolf.getLocation().add(0, wolf.getHeight() + 0.3, 0), 1);
        return true;
    }

    // ------------------------------------------------------------------ Aura

    public static final int AURA_RADIUS = 20;

    private void aura(Wolf wolf, DogData d) {
        int level = d.level(Skill.AURA);
        if (level < 1) {
            d.aura(false);
            return;
        }
        Location center = wolf.getLocation();
        for (Entity e : wolf.getNearbyEntities(AURA_RADIUS, AURA_RADIUS / 2.0, AURA_RADIUS)) {
            if (!Hostility.scaredBy(e, level)) continue;
            org.bukkit.entity.Mob mob = (org.bukkit.entity.Mob) e;
            Vector away = mob.getLocation().toVector().subtract(center.toVector()).setY(0);
            if (away.lengthSquared() < 0.01) away = new Vector(1, 0, 0);
            away.normalize();
            // Ziel nicht weiter verfolgen, Creeper hören auf zu zischen
            LivingEntity t = mob.getTarget();
            if (t != null && t.getLocation().distanceSquared(center) < (AURA_RADIUS + 4) * (AURA_RADIUS + 4)) mob.setTarget(null);
            if (mob instanceof Creeper c) {
                c.setIgnited(false);
                c.setFuseTicks(0);
            }
            if (mob instanceof org.bukkit.entity.Phantom || mob instanceof org.bukkit.entity.Ghast) {
                mob.setVelocity(away.clone().multiply(0.6).setY(0.25));
            } else {
                Location flee = center.clone().add(away.multiply(AURA_RADIUS + 4));
                flee.setY(mob.getLocation().getY());
                mob.getPathfinder().moveTo(flee, 1.35);
            }
            if (seconds % 3 == 0) mob.getWorld().spawnParticle(Particle.SMOKE, mob.getEyeLocation(), 3, 0.2, 0.2, 0.2, 0.01);
        }
        // sichtbarer Aura-Ring etwa alle zwei Sekunden
        if (System.currentTimeMillis() / 250 % 8 == 0) {
            double radius = 0.9 * Math.max(0.7, d.breed().scale());
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * i / 12;
                wolf.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME,
                        center.clone().add(Math.cos(a) * radius, 0.15, Math.sin(a) * radius), 1, 0, 0, 0, 0);
            }
        }
    }

    // ------------------------------------------------------------------ Effekte & Rüstung

    public void applyEffects(Wolf wolf, DogData d) {
        java.util.List<Elixir> active = d.effects();
        int slots = d.effectSlots();
        if (active.size() > slots) {
            active = new java.util.ArrayList<>(active.subList(0, slots));
            d.effects(active);
        }
        for (Elixir e : Elixir.values()) {
            if (active.contains(e)) {
                wolf.addPotionEffect(new PotionEffect(e.type, 20 * 12, 0, true, false, true));
            } else {
                PotionEffect cur = wolf.getPotionEffect(e.type);
                if (cur != null && cur.isAmbient() && cur.getDuration() <= 20 * 12) wolf.removePotionEffect(e.type);
            }
        }
    }

    private final Map<UUID, Long> lastHit = new HashMap<>();

    public void onArmorHit(Wolf wolf) {
        lastHit.put(wolf.getUniqueId(), System.currentTimeMillis());
    }

    private void regenArmor(Wolf wolf, DogData d) {
        Long hit = lastHit.get(wolf.getUniqueId());
        if (hit != null && System.currentTimeMillis() - hit < 8_000) return;
        if (wolf.getTarget() != null) return;
        double max = d.maxArmor();
        double cur = d.armor();
        if (cur < max && seconds % 2 == 0) {
            d.armor(cur + 1);
            plugin.dogs().applyArmor(wolf);
            if (cur + 1 >= max) wolf.getWorld().playSound(wolf.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 0.5f, 1.4f);
        }
    }

    // ------------------------------------------------------------------ Apportieren

    public boolean throwBall(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        ItemStack one = hand.clone();
        one.setAmount(1);
        hand.setAmount(hand.getAmount() - 1);
        Location eye = player.getEyeLocation();
        Item item = player.getWorld().dropItem(eye.clone().add(eye.getDirection().multiply(0.4)), one);
        item.setVelocity(eye.getDirection().multiply(1.15).add(new Vector(0, 0.12, 0)));
        item.setPickupDelay(30);
        item.getPersistentDataContainer().set(ballKey, PersistentDataType.STRING, player.getUniqueId().toString());
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 0.8f, 0.8f);

        // nächster freier Hund rennt los
        Wolf best = null;
        double bestDist = 32 * 32;
        for (Wolf w : plugin.dogs().loadedDogs(player.getUniqueId())) {
            DogData d = new DogData(w);
            if (w.isSitting() || d.mode() != DogData.Mode.FOLGEN || fetches.containsKey(w.getUniqueId())
                    || plugin.training().isTraining(w) || w.getWorld() != player.getWorld()) continue;
            double dd = w.getLocation().distanceSquared(player.getLocation());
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
            fetches.put(best.getUniqueId(), f);
            suppressFollow(best);
            best.getWorld().playSound(best.getLocation(), Sound.ENTITY_WOLF_AMBIENT, 1f, 1.5f);
        }
        return true;
    }

    private void fetch(Wolf wolf, DogData d, Player owner) {
        Fetch f = fetches.get(wolf.getUniqueId());
        if (f == null) {
            if (!d.fetchEnabled() || d.level(Skill.APPORTIEREN) < 1 || seconds % 2 != 0) return;
            Item loot = findLoot(wolf, d, owner);
            if (loot == null) return;
            f = new Fetch();
            f.target = loot;
            f.started = System.currentTimeMillis();
            fetches.put(wolf.getUniqueId(), f);
            suppressFollow(wolf);
        }
        if (wolf.getWorld() != owner.getWorld()) {
            finishFetch(wolf, f, owner, false);
            return;
        }
        if (f.carrying == null) {
            if (f.target == null || !f.target.isValid() || System.currentTimeMillis() - f.started > 15_000) {
                finishFetch(wolf, f, owner, false);
                return;
            }
            double speed = 1.35 + 0.08 * d.level(Skill.APPORTIEREN);
            wolf.getPathfinder().moveTo(f.target.getLocation(), speed);
            if (wolf.getLocation().distanceSquared(f.target.getLocation()) < 1.8 * 1.8 && f.target.isOnGround()) {
                f.carrying = f.target.getItemStack();
                f.thrownDistance = f.target.getLocation().distance(owner.getLocation());
                f.target.remove();
                f.target = null;
                f.started = System.currentTimeMillis();
                wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 0.9f);
                spawnCarryDisplay(wolf, f);
            }
        } else {
            wolf.getPathfinder().moveTo(owner.getLocation(), 1.3);
            if (wolf.getLocation().distanceSquared(owner.getLocation()) < 2.4 * 2.4) {
                finishFetch(wolf, f, owner, true);
            } else if (System.currentTimeMillis() - f.started > 20_000) {
                plugin.dogs().teleportToOwner(wolf, owner);
            }
        }
    }

    private Item findLoot(Wolf wolf, DogData d, Player owner) {
        double r = 3 + 2 * d.level(Skill.APPORTIEREN);
        Item best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : wolf.getNearbyEntities(r, 3, r)) {
            if (!(e instanceof Item item) || !item.isOnGround() || item.getTicksLived() < 40) continue;
            if (owner.getUniqueId().equals(item.getThrower())) continue; // selbst fallen gelassen
            if (item.getPersistentDataContainer().has(ballKey)) continue;
            if (isTargeted(item)) continue;
            if (item.getLocation().distanceSquared(owner.getLocation()) > 24 * 24) continue;
            double dd = item.getLocation().distanceSquared(wolf.getLocation());
            if (dd < bestDist) {
                best = item;
                bestDist = dd;
            }
        }
        return best;
    }

    private boolean isTargeted(Item item) {
        for (Fetch f : fetches.values()) if (f.target == item) return true;
        return false;
    }

    private void finishFetch(Wolf wolf, Fetch f, Player owner, boolean delivered) {
        fetches.remove(wolf.getUniqueId());
        if (f.display != null) f.display.remove();
        restoreFollow(wolf);
        if (f.carrying == null) return;
        if (!delivered) {
            Item dropped = wolf.getWorld().dropItemNaturally(wolf.getLocation(), f.carrying);
            if (f.ball) dropped.getPersistentDataContainer().set(ballKey, PersistentDataType.STRING, owner.getUniqueId().toString());
            return;
        }
        for (ItemStack rest : owner.getInventory().addItem(f.carrying).values()) {
            owner.getWorld().dropItemNaturally(owner.getLocation(), rest);
        }
        owner.playSound(owner.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 1.2f);
        wolf.getWorld().spawnParticle(Particle.HEART, wolf.getLocation().add(0, wolf.getHeight() + 0.2, 0), 2, 0.2, 0.1, 0.2, 0);
        DogData d = new DogData(wolf);
        d.mood(d.mood() + (f.ball ? 3 : 1));
        if (f.ball && f.thrownDistance >= 5) {
            int xp = plugin.dogs().addXp(wolf, Skill.APPORTIEREN, 4 + Math.min(6, f.thrownDistance / 3), true);
            if (xp > 0) owner.sendActionBar(Ui.mm("<#FFD36B>Apportieren <gray>+" + xp + " XP  <dark_gray>|</dark_gray>  <white>Braver Hund!"));
            d.energy(d.energy() - 1);
        } else if (!f.ball) {
            plugin.dogs().addXp(wolf, Skill.APPORTIEREN, 1, true);
        }
    }

    private void spawnCarryDisplay(Wolf wolf, Fetch f) {
        ItemStack shown = f.carrying.clone();
        shown.setAmount(1);
        f.display = wolf.getWorld().spawn(wolf.getLocation(), ItemDisplay.class, disp -> {
            disp.setItemStack(shown);
            disp.setPersistent(false);
            disp.setTeleportDuration(2);
            float s = (float) (0.42 * new DogData(wolf).breed().scale());
            disp.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f((float) Math.toRadians(90), 1, 0, 0),
                    new Vector3f(s, s, s), new AxisAngle4f()));
        });
    }

    private void tickCarry() {
        for (Map.Entry<UUID, Fetch> e : fetches.entrySet()) {
            Fetch f = e.getValue();
            if (f.display == null || !f.display.isValid()) continue;
            Wolf w = plugin.dogs().loaded(e.getKey());
            if (w == null) continue;
            double scale = new DogData(w).breed().scale();
            float yaw = w.getYaw();
            double rad = Math.toRadians(yaw);
            Vector forward = new Vector(-Math.sin(rad), 0, Math.cos(rad));
            Location mouth = w.getLocation().add(forward.multiply(0.62 * scale)).add(0, 0.5 * scale, 0);
            mouth.setYaw(yaw);
            mouth.setPitch(0);
            f.display.teleport(mouth);
        }
    }

    public boolean isBall(Item item) {
        return item.getPersistentDataContainer().has(ballKey);
    }

    // ------------------------------------------------------------------ Schnüffeln

    public void sniff(Wolf wolf, Player owner) {
        DogData d = new DogData(wolf);
        int level = d.level(Skill.SPUERNASE);
        long now = System.currentTimeMillis();
        Long until = sniffCooldown.get(wolf.getUniqueId());
        if (until != null && until > now) {
            owner.sendMessage(Ui.msg(Ui.esc(d.name()) + "s Nase braucht noch <white>" + ((until - now) / 1000 + 1) + "s</white> Pause."));
            return;
        }
        if (d.energy() < 4) {
            owner.sendMessage(Ui.msg(Ui.esc(d.name()) + " ist zu müde zum Schnüffeln."));
            return;
        }
        sniffCooldown.put(wolf.getUniqueId(), now + 25_000);
        d.energy(d.energy() - 3);
        wolf.setInterested(true);
        wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_SNIFFER_SNIFFING, 1f, 1.6f);
        wolf.getWorld().spawnParticle(Particle.WAX_OFF, wolf.getLocation().add(0, 0.4, 0), 10, 0.4, 0.2, 0.4, 0);
        Bukkit.getScheduler().runTaskLater(plugin, () -> wolf.setInterested(false), 40L);

        StringBuilder result = new StringBuilder();
        // Monster aufleuchten lassen
        int radius = 12 + 8 * level;
        int count = 0;
        for (Entity e : wolf.getNearbyEntities(radius, radius / 2.0, radius)) {
            if (e instanceof Monster m) {
                m.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 20 * (5 + 2 * level), 0, false, false));
                count++;
            }
        }
        result.append(count == 0 ? "riecht keine Monster" : "wittert <#FF8A8A>" + count + " Monster</#FF8A8A>");

        if (level >= 3) {
            int r = 6 + 2 * level;
            Block best = null;
            int bestTier = -1;
            double bestDist = Double.MAX_VALUE;
            Block center = wolf.getLocation().getBlock();
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    for (int dz = -r; dz <= r; dz++) {
                        Block b = center.getRelative(dx, dy, dz);
                        int tier = oreTier(b.getType(), level);
                        if (tier < 0) continue;
                        double dist = dx * dx + dy * dy + dz * dz;
                        if (tier > bestTier || tier == bestTier && dist < bestDist) {
                            best = b;
                            bestTier = tier;
                            bestDist = dist;
                        }
                    }
                }
            }
            if (best != null) {
                result.append(" und <#C59BFF>").append(oreName(best.getType())).append("</#C59BFF> in ")
                        .append((int) Math.sqrt(bestDist)).append(" Blöcken");
                trail(wolf, owner, best.getLocation().add(0.5, 0.5, 0.5), bestTier);
            } else {
                result.append(", aber keine Erze in der Nähe");
            }
        }
        owner.sendMessage(Ui.msg("<white>" + Ui.esc(d.name()) + "</white> " + result + "."));
        plugin.dogs().addXp(wolf, Skill.SPUERNASE, 5, true);
    }

    private static int oreTier(Material m, int level) {
        for (int t = 0; t < ORES.size() && t <= level - 3; t++) if (ORES.get(t).contains(m)) return t;
        return -1;
    }

    private static String oreName(Material m) {
        String n = m.name().replace("DEEPSLATE_", "").replace("NETHER_", "");
        return switch (n) {
            case "COAL_ORE" -> "Kohle";
            case "COPPER_ORE" -> "Kupfer";
            case "IRON_ORE" -> "Eisen";
            case "GOLD_ORE" -> "Gold";
            case "REDSTONE_ORE" -> "Redstone";
            case "LAPIS_ORE" -> "Lapislazuli";
            case "QUARTZ_ORE" -> "Quarz";
            case "DIAMOND_ORE" -> "Diamanten";
            case "EMERALD_ORE" -> "Smaragde";
            case "ANCIENT_DEBRIS" -> "Antiken Schrott";
            default -> "Erz";
        };
    }

    private void trail(Wolf wolf, Player owner, Location target, int tier) {
        Color color = switch (tier) {
            case 2 -> Color.fromRGB(0x5FF0FF);
            case 1 -> Color.fromRGB(0xFFD24A);
            default -> Color.fromRGB(0xD9D9D9);
        };
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.1f);
        new BukkitRunnable() {
            int runs = 0;

            @Override
            public void run() {
                if (!wolf.isValid() || !owner.isOnline() || runs++ > 24) {
                    cancel();
                    return;
                }
                Location from = wolf.getLocation().add(0, 0.5, 0);
                if (from.getWorld() != target.getWorld()) return;
                Vector dir = target.toVector().subtract(from.toVector());
                double len = dir.length();
                dir.normalize();
                for (double t = 0.5; t < len; t += 0.6) {
                    owner.spawnParticle(Particle.DUST, from.clone().add(dir.clone().multiply(t)), 1, 0, 0, 0, 0, dust);
                }
            }
        }.runTaskTimer(plugin, 0L, 5L);
    }

    // ------------------------------------------------------------------ Pfeife

    public void whistle(Player player, boolean sneaking) {
        List<DogIndex.Entry> entries = plugin.index().of(player.getUniqueId());
        if (entries.isEmpty()) {
            player.sendMessage(Ui.msg("Du hast noch keinen Hund. <white>/hund tierheim</white>"));
            return;
        }
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_FLUTE, 1f, 2f);
        if (sneaking) {
            List<Wolf> near = plugin.dogs().loadedDogs(player.getUniqueId()).stream()
                    .filter(w -> w.getWorld() == player.getWorld() && w.getLocation().distanceSquared(player.getLocation()) < 40 * 40)
                    .toList();
            boolean anyStanding = near.stream().anyMatch(w -> !w.isSitting());
            for (Wolf w : near) setMode(w, anyStanding ? DogData.Mode.SITZ : DogData.Mode.FOLGEN);
            player.sendActionBar(Ui.mm(anyStanding ? "<#7FD1FF><b>Sitz!</b>" : "<#9CFF8A><b>Auf, komm!</b>"));
            return;
        }
        int called = 0, skipped = 0;
        for (DogIndex.Entry e : entries) {
            if (!e.callable) {
                skipped++;
                continue;
            }
            Wolf w = plugin.dogs().loaded(e.dog);
            boolean canTeleport;
            if (w != null) {
                canTeleport = new DogData(w).level(Skill.GEHORSAM) >= 2
                        || w.getWorld() == player.getWorld() && w.getLocation().distanceSquared(player.getLocation()) < 64 * 64;
                if (!canTeleport) continue;
                plugin.dogs().teleportToOwner(w, player);
                called++;
            } else if (e.obedience >= 2) {
                plugin.dogs().call(player, e, () -> {
                });
                called++;
            }
        }
        String extra = skipped > 0 ? " <dark_gray>(" + skipped + " bleiben, wo sie sind)" : "";
        player.sendActionBar(Ui.mm(called > 0 ? "<#9CFF8A>Pfiff! <gray>" + called + " Hund(e) kommen." + extra
                : skipped > 0 && called == 0 ? "<gray>Kein Hund ist zum Rufen eingestellt. <dark_gray>(Schleichen + Linksklick)"
                : "<gray>Kein Hund hört dich. <dark_gray>(Gehorsam Lv2 für weite Rufe)"));
    }
}
