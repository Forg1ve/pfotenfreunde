package de.pfotenfreunde.dog;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

import java.util.EnumSet;

/**
 * Folgen wie beim Vanilla-Wolf, aber als eigene Klasse: Mods, die {@code FollowOwnerGoal} per Mixin
 * abschalten (z. B. Domestication Innovation mit seinem Befehl "Herumlaufen"), greifen hier nicht.
 * Ob der Hund folgen darf, entscheidet allein Pfotenfreunde ({@link DogEntity#followAllowed()}).
 */
public class DogFollowGoal extends Goal {

    private static final int TELEPORT_DISTANCE = 12;

    private final DogEntity dog;
    private final double speed;
    private final float startDistance;
    private final float stopDistance;
    private LivingEntity owner;
    /** Einmal losgelaufen, holt der Hund auf, bis er wirklich beim Besitzer ist – auch wenn er unterwegs unterbrochen wird. */
    private boolean catchingUp;
    private int recalc;
    private float oldWaterCost;

    public DogFollowGoal(DogEntity dog, double speed, float startDistance, float stopDistance) {
        this.dog = dog;
        this.speed = speed;
        this.startDistance = startDistance;
        this.stopDistance = stopDistance;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private PathNavigation nav() {
        return dog.getNavigation();
    }

    private boolean unableToMove() {
        return dog.isOrderedToSit() || dog.isPassenger() || dog.isLeashed() || !dog.followAllowed();
    }

    private double arrivedSqr() {
        double d = stopDistance + 1.0D;
        return d * d;
    }

    @Override
    public boolean canUse() {
        LivingEntity o = dog.getOwner();
        if (o == null || o.isSpectator() || unableToMove()) {
            catchingUp = false;
            return false;
        }
        double dist = dog.distanceToSqr(o);
        if (dist <= arrivedSqr()) catchingUp = false;
        if (!catchingUp && dist < (double) (startDistance * startDistance)) return false;
        owner = o;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        if (owner == null || !owner.isAlive() || unableToMove()) {
            catchingUp = false;
            return false;
        }
        double dist = dog.distanceToSqr(owner);
        if (dist <= (double) (stopDistance * stopDistance)) {
            catchingUp = false;
            return false;
        }
        // Pfad zu Ende, aber noch nicht da (Besitzer weitergelaufen o. Ä.): weiterlaufen, tick() plant neu
        return !nav().isDone() || dist > arrivedSqr();
    }

    @Override
    public void start() {
        catchingUp = true;
        recalc = 0;
        oldWaterCost = dog.getPathfindingMalus(BlockPathTypes.WATER);
        dog.setPathfindingMalus(BlockPathTypes.WATER, 0.0F);
    }

    @Override
    public void stop() {
        owner = null;
        nav().stop();
        dog.setPathfindingMalus(BlockPathTypes.WATER, oldWaterCost);
    }

    @Override
    public void tick() {
        if (owner == null) return;
        dog.getLookControl().setLookAt(owner, 10.0F, (float) dog.getMaxHeadXRot());
        if (nav().isDone()) recalc = Math.min(recalc, 3); // Pfad zu Ende: bald neu planen, aber nicht jeden Tick
        if (--recalc > 0) return;
        recalc = adjustedTickDelay(10);
        if (dog.distanceToSqr(owner) >= TELEPORT_DISTANCE * TELEPORT_DISTANCE && owner.level() == dog.level()) {
            teleportToOwner();
        } else {
            nav().moveTo(owner, speed);
        }
    }

    private void teleportToOwner() {
        BlockPos pos = owner.blockPosition();
        for (int i = 0; i < 10; i++) {
            int x = random(-3, 3), y = random(-1, 1), z = random(-3, 3);
            if (tryTeleport(pos.getX() + x, pos.getY() + y, pos.getZ() + z)) return;
        }
    }

    private boolean tryTeleport(int x, int y, int z) {
        if (Math.abs(x - owner.getX()) < 2.0D && Math.abs(z - owner.getZ()) < 2.0D) return false;
        BlockPos target = new BlockPos(x, y, z);
        if (!canTeleportTo(target)) return false;
        dog.moveTo(x + 0.5D, y, z + 0.5D, dog.getYRot(), dog.getXRot());
        nav().stop();
        return true;
    }

    private boolean canTeleportTo(BlockPos pos) {
        if (WalkNodeEvaluator.getBlockPathTypeStatic(dog.level(), pos.mutable()) != BlockPathTypes.WALKABLE) return false;
        BlockState below = dog.level().getBlockState(pos.below());
        if (below.getBlock() instanceof LeavesBlock) return false;
        BlockPos offset = pos.subtract(dog.blockPosition());
        return dog.level().noCollision(dog, dog.getBoundingBox().move(offset));
    }

    private int random(int min, int max) {
        return dog.getRandom().nextInt(max - min + 1) + min;
    }
}
