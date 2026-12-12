package de.pfotenfreunde;

import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.cmd.HundCommand;
import de.pfotenfreunde.contract.Contracts;
import de.pfotenfreunde.data.PfotenData;
import de.pfotenfreunde.dog.Care;
import de.pfotenfreunde.dog.DogBrain;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogEntity;
import de.pfotenfreunde.dog.Dogs;
import de.pfotenfreunde.gui.Prompt;
import de.pfotenfreunde.item.PfotenItems;
import de.pfotenfreunde.soul.Souls;
import de.pfotenfreunde.train.Training;
import de.pfotenfreunde.util.Fx;
import de.pfotenfreunde.util.Ui;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.AnimalTameEvent;
import net.minecraftforge.event.entity.living.BabyEntitySpawnEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingSwapItemsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

/** Alle Spiel-Ereignisse rund um Hunde (Server-Seite). */
@Mod.EventBusSubscriber(modid = Pfotenfreunde.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class Events {

    private static final String SAFE_LANDING = "pfoten_safe_landing";

    private Events() {
    }

    // ------------------------------------------------------------------ Server

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) Fx.tick();
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        Training.stopAll();
        Fx.clear();
        DogBrain.clear();
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        HundCommand.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void join(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Fx.later(15, () -> {
            if (p.hasDisconnected()) return;
            Contracts.payoutOnJoin(p);
            Souls.giveOnJoin(p);
        });
    }

    @SubscribeEvent
    public static void quit(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Training.stop(p);
        Prompt.forget(p.getUUID());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void chat(ServerChatEvent event) {
        if (Prompt.onChat(event.getPlayer(), event.getRawText())) event.setCanceled(true);
    }

    // ------------------------------------------------------------------ Items

    @SubscribeEvent
    public static void rightClickItem(PlayerInteractEvent.RightClickItem event) {
        ItemStack stack = event.getItemStack();
        boolean ours = stack.is(PfotenItems.BALL.get()) || stack.is(PfotenItems.PFEIFE.get()) || stack.is(PfotenItems.VERTRAG.get())
                || stack.is(PfotenItems.SEELE.get()) || stack.is(PfotenItems.RITUAL.get()) || stack.is(PfotenItems.BUERSTE.get());
        if (!ours) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        if (stack.is(PfotenItems.BALL.get())) {
            DogBrain.throwBall(p, stack);
        } else if (stack.is(PfotenItems.PFEIFE.get())) {
            DogBrain.whistle(p, p.isShiftKeyDown());
        } else if (Contracts.isContract(stack)) {
            Contracts.use(p, stack);
        } else if (stack.is(PfotenItems.SEELE.get()) || stack.is(PfotenItems.RITUAL.get())) {
            Vec3 look = p.getLookAngle();
            Vec3 at = p.position().add(new Vec3(look.x, 0, look.z).normalize().scale(2));
            Souls.use(p, stack, at);
        }
    }

    @SubscribeEvent
    public static void rightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        ItemStack stack = event.getItemStack();
        if (!stack.is(PfotenItems.RITUAL.get()) && !stack.is(PfotenItems.SEELE.get())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        Vec3 at = Vec3.atBottomCenterOf(event.getPos().relative(event.getFace() == null ? net.minecraft.core.Direction.UP : event.getFace()));
        Souls.use(p, stack, at);
    }

    /**
     * Rechtsklick auf einen Hund – mit höchster Priorität, damit andere Mods (z. B. Quark "Pat the Dogs"
     * bei Schleichen + Rechtsklick) den Klick nicht vorher abfangen.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void interactDog(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof DogEntity dog) || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        InteractionResult r = de.pfotenfreunde.dog.DogInteract.interact(dog, event.getEntity(), event.getHand());
        if (r != null) {
            event.setCanceled(true);
            event.setCancellationResult(r);
        } else {
            de.pfotenfreunde.dog.DogInteract.markHandled(dog, event.getEntity());
        }
    }

    /** Taste F während des Trainings = Leckerli geben. */
    @SubscribeEvent
    public static void swapHands(LivingSwapItemsEvent.Hands event) {
        if (event.getEntity() instanceof ServerPlayer p && Training.isTraining(p)) {
            event.setCanceled(true);
            Training.input(p);
        }
    }

    /** Seelen gehen nicht verloren: kein Verschwinden, kein Verbrennen. */
    @SubscribeEvent
    public static void joinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) return;
        Entity e = event.getEntity();
        if (e instanceof ItemEntity item) {
            ItemStack s = item.getItem();
            if (s.is(PfotenItems.SEELE.get()) || s.is(PfotenItems.RITUAL.get())) {
                item.setUnlimitedLifetime();
                item.setInvulnerable(true);
            }
        } else if (e instanceof DogEntity dog && dog.getOwnerUUID() != null && !event.loadedFromDisk()) {
            Fx.later(1, () -> {
                if (dog.isAlive()) PfotenData.get().update(dog);
            });
        }
    }

    // ------------------------------------------------------------------ Zähmen und Züchten

    @SubscribeEvent
    public static void tame(AnimalTameEvent event) {
        if (!(event.getAnimal() instanceof Wolf wolf) || wolf instanceof DogEntity) return;
        if (!(event.getTamer() instanceof ServerPlayer player)) return;
        String setting = Config.FRISCH_GEZAEHMT.get().toLowerCase(Locale.ROOT);
        if (setting.equals("aus")) return;
        // nach dem Zähmen (das Ereignis kommt davor) – bereits gezähmte Wölfe werden nie angefasst
        Fx.later(1, () -> {
            if (!wolf.isAlive() || !wolf.isTame() || !player.getUUID().equals(wolf.getOwnerUUID()) || player.hasDisconnected()) return;
            if (!Dogs.canTakeAnotherDog(player)) return;
            if (setting.equals("automatisch")) {
                HundCommand.convert(player, wolf);
                return;
            }
            HundCommand.offer(wolf.getUUID(), player.getUUID());
            player.sendSystemMessage(Ui.msg("Gezähmt! Möchtest du aus deinem Wolf einen Rassehund machen? ")
                    .append(Ui.mm("<#7CFF7A><b>[Ja, Rasse zuweisen]</b>").withStyle(s -> s
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/hund umwandeln " + wolf.getUUID()))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Ui.mm(
                                    "<gray>Er bekommt eine zufällige Rasse,\n<gray>Training, Pflege und ein Menü.\n<#FF8A8A>Lässt sich nicht rückgängig machen.")))))
                    .append(Ui.mm(" <dark_gray>(sonst bleibt er ein normaler Wolf)")));
        });
    }

    /** Welpe aus normalem Wolf (zuerst) und Hund: wird ebenfalls ein Hund. */
    @SubscribeEvent
    public static void baby(BabyEntitySpawnEvent event) {
        if (event.getChild() instanceof DogEntity || !(event.getChild() instanceof Wolf)) return;
        DogEntity dogParent = event.getParentA() instanceof DogEntity a ? a : event.getParentB() instanceof DogEntity b ? b : null;
        if (dogParent == null || !(dogParent.level() instanceof ServerLevel level)) return;
        AgeableMob other = (AgeableMob) (dogParent == event.getParentA() ? event.getParentB() : event.getParentA());
        Wolf child = dogParent.getBreedOffspring(level, other);
        if (child != null) event.setChild(child);
    }

    // ------------------------------------------------------------------ Kampf, Tod, Fallschaden

    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getEntity() instanceof Enemy && event.getSource().getEntity() instanceof DogEntity killer && killer.getOwnerUUID() != null) {
            Dogs.addXp(killer, Skill.KAMPF, 6, true);
            if (killer.data().mode() == DogData.Mode.WACHE) Dogs.addXp(killer, Skill.BEWACHEN, 5, true);
        }
    }

    /** Greift ein beruhigter Spieler den Besitzer erneut an, dürfen sich die Hunde wieder wehren. */
    @SubscribeEvent
    public static void hurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim) || !(event.getSource().getEntity() instanceof Player attacker)) return;
        for (DogEntity w : Dogs.loadedDogs(victim.getUUID())) Care.forgetCalm(w.getUUID(), attacker.getUUID());
    }

    /** Kein Fallschaden beim Reiten und nach dem Absteigen. */
    @SubscribeEvent
    public static void fall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (p.getVehicle() instanceof DogEntity dog && dog.isRideMode()) {
            event.setCanceled(true);
            return;
        }
        long until = p.getPersistentData().getLong(SAFE_LANDING);
        if (until > 0) {
            p.getPersistentData().remove(SAFE_LANDING);
            if (p.level().getGameTime() <= until) {
                event.setDistance(0);
                event.setCanceled(true);
            }
        }
    }
}
