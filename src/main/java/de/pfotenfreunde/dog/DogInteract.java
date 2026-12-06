package de.pfotenfreunde.dog;

import de.pfotenfreunde.contract.Contracts;
import de.pfotenfreunde.gui.DogMenu;
import de.pfotenfreunde.item.PfotenItems;
import de.pfotenfreunde.train.Training;
import de.pfotenfreunde.util.Ui;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Rechtsklick eines Spielers auf einen Hund. */
public final class DogInteract {

    private DogInteract() {
    }

    private static boolean ours(ItemStack stack) {
        return stack.is(PfotenItems.LECKERLI.get()) || stack.is(PfotenItems.BALL.get()) || stack.is(PfotenItems.PFEIFE.get())
                || stack.is(PfotenItems.BUERSTE.get()) || stack.is(PfotenItems.VERTRAG.get()) || stack.is(PfotenItems.SEELE.get())
                || stack.is(PfotenItems.RITUAL.get());
    }

    /** @return Ergebnis, oder null = normales Wolf-Verhalten (Sitz umschalten, Fleisch fressen, Halsband färben) */
    public static InteractionResult interact(DogEntity dog, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        boolean owner = Dogs.isOwner(dog, player);
        boolean custom = ours(held);
        boolean food = dog.isFood(held);

        if (dog.level().isClientSide) {
            // Client: nur grob vorhersagen, damit keine falsche Sitz-Animation entsteht
            if (custom || owner && (player.isShiftKeyDown() || dog.isRideMode() && !food && !held.is(net.minecraft.tags.ItemTags.WOOL))) {
                return InteractionResult.SUCCESS;
            }
            return null;
        }
        ServerPlayer sp = (ServerPlayer) player;

        if (Training.isTraining(sp)) {
            Training.input(sp, dog);
            return InteractionResult.CONSUME;
        }
        if (Contracts.isContract(held)) {
            Contracts.use(sp, held);
            return InteractionResult.CONSUME;
        }
        if (held.is(PfotenItems.LECKERLI.get()) && Care.isAngryAtPlayer(dog) && (owner || Care.mayCalmAsVictim(dog, sp))) {
            Care.calm(sp, dog);
            return InteractionResult.CONSUME;
        }
        if (!owner) {
            if (player.isShiftKeyDown()) {
                DogData d = dog.data();
                String ownerName = "niemandem";
                if (dog.getOwnerUUID() != null) {
                    ServerPlayer o = sp.server.getPlayerList().getPlayer(dog.getOwnerUUID());
                    if (o != null) ownerName = o.getGameProfile().getName();
                    else if (sp.server.getProfileCache() != null) {
                        ownerName = sp.server.getProfileCache().get(dog.getOwnerUUID()).map(com.mojang.authlib.GameProfile::getName).orElse("jemandem");
                    }
                }
                String c = dog.breed().textColor();
                Ui.bar(sp, "<" + c + ">" + Ui.esc(d.name()) + "</" + c + "> <gray>(" + dog.breed().name() + ", Lv " + d.totalLevel()
                        + ") gehört <white>" + Ui.esc(ownerName));
                return InteractionResult.CONSUME;
            }
            return custom ? InteractionResult.CONSUME : null;
        }

        if (held.is(PfotenItems.LECKERLI.get())) {
            Care.feedTreat(sp, dog);
            return InteractionResult.CONSUME;
        }
        if (held.is(PfotenItems.BUERSTE.get())) {
            Care.brush(sp, dog);
            return InteractionResult.CONSUME;
        }
        if (held.is(PfotenItems.BALL.get())) {
            DogBrain.throwBall(sp, held);
            return InteractionResult.CONSUME;
        }
        if (held.is(PfotenItems.PFEIFE.get())) {
            DogBrain.whistle(sp, sp.isShiftKeyDown());
            return InteractionResult.CONSUME;
        }
        // Im Reitmodus aufsitzen (Rechtsklick ohne Schleichen, keine Mod-Items, kein Futter)
        if (!player.isShiftKeyDown() && !custom && !food && dog.isRideMode() && DogBrain.tryMount(sp, dog)) {
            return InteractionResult.CONSUME;
        }
        if (player.isShiftKeyDown() && (held.isEmpty() || custom || !food)) {
            new DogMenu(sp, dog).open();
            return InteractionResult.CONSUME;
        }
        if (food) {
            Care.feedMeat(dog, held.getItem().getFoodProperties() == null ? 3 : Math.max(1, held.getItem().getFoodProperties().getNutrition() / 2 + 1));
        }
        return null;
    }
}
