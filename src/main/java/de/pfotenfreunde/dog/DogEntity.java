package de.pfotenfreunde.dog;

import de.pfotenfreunde.Config;
import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.util.Ui;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Ein Rassehund. Erbt alles vom Wolf (Sitzen, Folgen, Kämpfen, Züchten), hat aber eine Rasse mit
 * eigener Textur und Größe, Pflege- und Trainingsdaten und einen Reitmodus mit Schwimmen.
 * Normale Wölfe bleiben normale Wölfe – Hunde entstehen nur im Tierheim, durch Zucht oder
 * wenn ein Spieler beim Zähmen ausdrücklich zustimmt.
 */
public class DogEntity extends Wolf implements PlayerRideableJumping {

    private static final EntityDataAccessor<String> DATA_BREED = SynchedEntityData.defineId(DogEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> DATA_RIDE = SynchedEntityData.defineId(DogEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DATA_SCALE = SynchedEntityData.defineId(DogEntity.class, EntityDataSerializers.FLOAT);

    private CompoundTag pfoten = new CompoundTag();
    /** Animation beim Wachsen/Schrumpfen: Start, Ziel, Fortschritt. */
    private float growFrom = -1, growTo = -1;
    private int growTick = -1;
    private float pendingJump;
    /** Für Behavior: Zähler, Zustände ohne Speicherung. */
    public int brainTicks;
    public long lastArmorHit;
    public java.util.UUID retaliateAgainst;
    public long retaliateUntil;

    public DogEntity(EntityType<? extends Wolf> type, Level level) {
        super(type, level);
        setDropChance(EquipmentSlot.MAINHAND, 0f);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Wolf.createAttributes().add(Attributes.ATTACK_KNOCKBACK, 0.0);
    }

    // ------------------------------------------------------------------ Daten

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_BREED, "mischling");
        entityData.define(DATA_RIDE, false);
        entityData.define(DATA_SCALE, 1f);
    }

    public CompoundTag pfoten() {
        return pfoten;
    }

    /** Übernimmt gespeicherte Hundedaten (z. B. aus einer Seele). */
    public void loadPfoten(CompoundTag tag) {
        pfoten = tag.copy();
        Breed b = DogData.breedOr(pfoten.getString("breed"));
        entityData.set(DATA_BREED, b.id());
        entityData.set(DATA_RIDE, pfoten.getBoolean("ride"));
        entityData.set(DATA_SCALE, targetScale());
    }

    public DogData data() {
        return new DogData(this);
    }

    public Breed breed() {
        Breed b = Breeds.byId(entityData.get(DATA_BREED));
        return b != null ? b : Breeds.byId("mischling");
    }

    public void setBreed(Breed breed) {
        entityData.set(DATA_BREED, breed.id());
        pfoten.putString("breed", breed.id());
        entityData.set(DATA_SCALE, (float) breed.scale());
    }

    public boolean isRideMode() {
        return entityData.get(DATA_RIDE);
    }

    public void setRideMode(boolean ride) {
        entityData.set(DATA_RIDE, ride);
        pfoten.putBoolean("ride", ride);
    }

    /** Aktuelle Größe relativ zum normalen Wolf (Rasse bzw. Reitgröße). */
    public float visualScale() {
        return entityData.get(DATA_SCALE);
    }

    public void setVisualScale(float scale) {
        entityData.set(DATA_SCALE, scale);
    }

    public static double rideScale(Breed b) {
        return Math.min(3.4, Math.max(2.3, b.scale() * 2.3));
    }

    /** Zielgröße für den aktuellen Zustand. */
    public float targetScale() {
        Breed b = breed();
        return (float) (isRideMode() && !isBaby() ? rideScale(b) : b.scale());
    }

    /** Größe sanft über ~1,5 s ändern (Wachsen/Schrumpfen im Reitmodus). */
    public void animateScaleTo(float target) {
        growFrom = visualScale();
        growTo = target;
        growTick = 0;
    }

    public boolean isGrowing() {
        return growTick >= 0;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_SCALE.equals(key)) refreshDimensions();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return super.getDimensions(pose).scale(visualScale());
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        pfoten.putString("breed", breed().id());
        pfoten.putBoolean("ride", isRideMode());
        tag.put("Pfoten", pfoten.copy());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        // zuerst die eigenen Daten, damit setTame() beim Laden schon die Rasse kennt
        if (tag.contains("Pfoten")) {
            pfoten = tag.getCompound("Pfoten").copy();
            Breed b = DogData.breedOr(pfoten.getString("breed"));
            entityData.set(DATA_BREED, b.id());
            entityData.set(DATA_RIDE, pfoten.getBoolean("ride"));
        }
        super.readAdditionalSaveData(tag);
        entityData.set(DATA_SCALE, targetScale());
        applyAttributes();
    }

    /** Der Wolf setzt beim Zähmen/Laden Leben und Schaden zurück – wir stellen die Rassewerte wieder her. */
    @Override
    public void setTame(boolean tame) {
        float health = getHealth();
        super.setTame(tame);
        if (tame) {
            applyAttributes();
            if (health > 0) setHealth(Math.min(health, getMaxHealth()));
        }
    }

    // ------------------------------------------------------------------ Werte

    public void applyAttributes() {
        DogData d = data();
        Breed b = breed();
        set(Attributes.MAX_HEALTH, b.health() + 4 * d.level(Skill.ROBUSTHEIT));
        set(Attributes.MOVEMENT_SPEED, 0.3 * b.speed() * (1 + 0.06 * d.level(Skill.BEI_FUSS)));
        set(Attributes.ATTACK_DAMAGE, b.damage() + d.level(Skill.KAMPF));
        set(Attributes.ATTACK_KNOCKBACK, d.level(Skill.KAMPF) >= 4 ? 0.8 : 0.0);
        setMaxUpStep(isRideMode() ? 1.6f : b.scale() >= 1.3 ? 1.1f : 0.6f);
        if (getHealth() > getMaxHealth()) setHealth(getMaxHealth());
        applyArmor();
    }

    public void applyArmor() {
        DogData d = data();
        d.armor(d.armor());
        set(Attributes.ARMOR, d.armor());
    }

    private void set(net.minecraft.world.entity.ai.attributes.Attribute attr, double value) {
        AttributeInstance inst = getAttribute(attr);
        if (inst != null) inst.setBaseValue(value);
    }

    public void updateName() {
        DogData d = data();
        Breed b = breed();
        setCustomName(Ui.mm("<" + b.textColor() + ">" + Ui.esc(d.name()) + "</" + b.textColor() + "> <dark_gray>·</dark_gray> <#FFD36B>Lv " + d.totalLevel()));
        setCustomNameVisible(Config.NAMEN_SICHTBAR.get());
    }

    // ------------------------------------------------------------------ KI

    @Override
    protected void registerGoals() {
        super.registerGoals();
        // Folgen nur, wenn der Hund gerade nichts anderes tut (Wache, Ball holen, Bei Fuß, Reiten)
        List<Goal> follow = new ArrayList<>();
        for (WrappedGoal g : goalSelector.getAvailableGoals()) if (g.getGoal() instanceof FollowOwnerGoal) follow.add(g.getGoal());
        for (Goal g : follow) goalSelector.removeGoal(g);
        goalSelector.addGoal(6, new FollowOwnerGoal(this, 1.0D, 10.0F, 2.0F, false) {
            @Override
            public boolean canUse() {
                return followAllowed() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return followAllowed() && super.canContinueToUse();
            }
        });
    }

    public boolean followAllowed() {
        if (level().isClientSide) return true;
        if (isVehicle() || DogBrain.isFetching(this) || de.pfotenfreunde.train.Training.isTraining(this)) return false;
        DogData d = data();
        return d.mode() != DogData.Mode.WACHE && !d.heel();
    }

    /** Hunde greifen nie Villager, Tiere, Golems oder neutrale Mobs an – außer, sie wurden von ihnen angegriffen. */
    @Override
    public void setTarget(LivingEntity target) {
        if (target != null && !level().isClientSide) {
            if (isVehicle()) return;
            if (target instanceof Player p) {
                if (Care.isCalmedTowards(this, p)) return;
            } else if (!Hostility.isHostile(target) && !isRetaliationTarget(target)) {
                return;
            }
        }
        super.setTarget(target);
    }

    @Override
    public boolean wantsToAttack(LivingEntity target, LivingEntity owner) {
        if (!(target instanceof Player) && !Hostility.isHostile(target) && !isRetaliationTarget(target)) return false;
        return super.wantsToAttack(target, owner);
    }

    public boolean isRetaliationTarget(Entity target) {
        return target != null && retaliateAgainst != null && target.getUUID().equals(retaliateAgainst)
                && level().getGameTime() < retaliateUntil;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide) {
            tickGrow();
            DogBrain.tick(this);
        }
    }

    private void tickGrow() {
        if (growTick < 0) return;
        growTick++;
        float k = Math.min(1f, growTick / 30f);
        float eased = 1 - (float) Math.pow(1 - k, 3);
        setVisualScale(growFrom + (growTo - growFrom) * eased);
        if (growTick % 3 == 0 && level() instanceof ServerLevel sl) {
            sl.sendParticles(growTo > growFrom ? net.minecraft.core.particles.ParticleTypes.CLOUD : net.minecraft.core.particles.ParticleTypes.WHITE_ASH,
                    getX(), getY() + getBbHeight() / 2, getZ(), 8, getBbWidth() / 2, getBbHeight() / 3, getBbWidth() / 2, 0.02);
        }
        if (k >= 1) {
            growTick = -1;
            if (growTo > growFrom && level() instanceof ServerLevel sl) {
                sl.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, getX(), getY() + getBbHeight() / 2, getZ(), 1, 0, 0, 0, 0);
                de.pfotenfreunde.util.Fx.sound(this, net.minecraft.sounds.SoundEvents.WOLF_GROWL, 1f, 0.6f);
            }
            applyAttributes();
        }
    }

    // ------------------------------------------------------------------ Interaktion

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        InteractionResult r = DogInteract.interact(this, player, hand);
        if (r != null) return r;
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && !DogBrain.onHurt(this, source, amount)) return false;
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide) Dogs.onDeath(this, source);
        super.die(source);
    }

    @Override
    public Wolf getBreedOffspring(ServerLevel level, AgeableMob partner) {
        DogEntity child = Pfotenfreunde.DOG.get().create(level);
        if (child == null) return null;
        Breed a = breed();
        Breed b = partner instanceof DogEntity other ? other.breed() : null;
        Breed result = b == null ? a : !a.equals(b) && random.nextDouble() < 0.15 ? Breeds.byId("mischling") : random.nextBoolean() ? a : b;
        child.setBreed(result);
        if (getOwnerUUID() != null) {
            child.setOwnerUUID(getOwnerUUID());
            child.setTame(true);
        }
        child.data().name("Welpe");
        Dogs.initNew(child, result);
        ServerPlayer owner = Dogs.owner(this);
        if (owner != null) {
            owner.sendSystemMessage(Ui.msg("Ein <" + result.textColor() + ">" + result.name() + "</" + result.textColor() + ">-Welpe ist geboren! 🐶"));
        }
        return child;
    }

    // ------------------------------------------------------------------ Reiten

    @Override
    public LivingEntity getControllingPassenger() {
        if (isRideMode() && getFirstPassenger() instanceof Player p) return p;
        return super.getControllingPassenger();
    }

    @Override
    protected void updateControlFlags() {
        super.updateControlFlags();
        if (getControllingPassenger() instanceof Player) {
            goalSelector.setControlFlag(Goal.Flag.MOVE, false);
            goalSelector.setControlFlag(Goal.Flag.JUMP, false);
            goalSelector.setControlFlag(Goal.Flag.LOOK, false);
        }
    }

    @Override
    protected void tickRidden(Player player, Vec3 input) {
        super.tickRidden(player, input);
        setRot(player.getYRot(), player.getXRot() * 0.4f);
        yRotO = yBodyRot = yHeadRot = getYRot();
        if (pendingJump > 0 && onGround() && !isInWater()) {
            Vec3 dm = getDeltaMovement();
            setDeltaMovement(dm.x, 0.5 + 0.32 * pendingJump, dm.z);
            hasImpulse = true;
            if (!level().isClientSide) de.pfotenfreunde.util.Fx.sound(this, net.minecraft.sounds.SoundEvents.WOLF_AMBIENT, 0.6f, 0.7f);
        }
        if (onGround() || isInWater()) pendingJump = 0;
        if (!level().isClientSide && tickCount % 200 == 0 && input.lengthSqr() > 0.01) {
            Dogs.addXp(this, Skill.BEI_FUSS, 1, true);
        }
    }

    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 travel) {
        float strafe = player.xxa * 0.7f;
        float forward = player.zza;
        if (forward <= 0) forward *= 0.45f;
        return new Vec3(strafe, 0, forward);
    }

    @Override
    protected float getRiddenSpeed(Player player) {
        float speed = (float) getAttributeValue(Attributes.MOVEMENT_SPEED) * 1.1f;
        if (level().isClientSide && de.pfotenfreunde.client.ClientHooks.sprintDown() && player.zza > 0) speed *= 1.55f;
        return speed;
    }

    /** Schwimmen: Im Reitmodus treibt der Hund so, dass Kopf und Reiter über Wasser bleiben. */
    @Override
    public void travel(Vec3 input) {
        if (isVehicle() && getControllingPassenger() instanceof Player && (isInWater() || isInLava())) {
            float speed = getSpeed() * 0.42f;
            moveRelative(speed, input);
            move(MoverType.SELF, getDeltaMovement());
            Vec3 dm = getDeltaMovement().multiply(0.86, 0.8, 0.86);
            double depth = isInLava() ? getFluidHeight(FluidTags.LAVA) : getFluidHeight(FluidTags.WATER);
            double surface = getBbHeight() * 0.5;
            double vy = dm.y;
            if (horizontalCollision && input.z > 0) vy = 0.32;                 // am Ufer hochklettern
            else if (pendingJump > 0 || level().isClientSide && de.pfotenfreunde.client.ClientHooks.jumpDown())
                vy = Math.max(vy, 0.2);                                         // Leertaste: nach oben schwimmen
            else if (depth > surface) vy = Math.min(vy + 0.07, 0.14);          // auftreiben
            else vy = Math.max(vy - 0.015, -0.04);                              // an der Oberfläche halten
            pendingJump = 0;
            setDeltaMovement(dm.x, vy, dm.z);
            fallDistance = 0;
            calculateEntityAnimation(false);
            return;
        }
        super.travel(input);
    }

    @Override
    public boolean dismountsUnderwater() {
        return !isRideMode();
    }

    @Override
    public double getPassengersRidingOffset() {
        return getBbHeight() * 0.8;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        if (isRideMode()) return false;
        return super.causeFallDamage(distance, multiplier, source);
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (!level().isClientSide && passenger instanceof Player p) {
            p.fallDistance = 0;
            p.getPersistentData().putLong("pfoten_safe_landing", level().getGameTime() + 300);
        }
    }

    @Override
    public void onPlayerJump(int power) {
        if (!isRideMode()) return;
        pendingJump = power >= 90 ? 1f : 0.35f + 0.65f * Math.max(0, power) / 90f;
    }

    @Override
    public boolean canJump() {
        return isRideMode() && isVehicle();
    }

    @Override
    public void handleStartJump(int power) {
    }

    @Override
    public void handleStopJump() {
    }

    @Override
    public int getJumpCooldown() {
        return 0;
    }
}
