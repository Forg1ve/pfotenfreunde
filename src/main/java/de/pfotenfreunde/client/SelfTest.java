package de.pfotenfreunde.client;

import com.mojang.blaze3d.platform.InputConstants;
import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.dog.DogEntity;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.function.Supplier;

/**
 * Automatischer Spieltest im echten Client (nur mit -Dpfoten.selftest=true aktiv).
 * Spielt Schleichen + Rechtsklick, Folgen, Menüs, Leckerli, Ball, Reiten und Schwimmen durch
 * und schreibt PASS/FAIL nach run/selftest.log.
 */
@Mod.EventBusSubscriber(modid = Pfotenfreunde.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class SelfTest {

    private static final boolean ENABLED = Boolean.getBoolean("pfoten.selftest");
    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static final List<String> CHAT = new ArrayList<>();
    private static PrintWriter log;
    private static boolean started;
    private static int wait;
    private static int pendingTicks;
    private static int joinedTicks;
    private static int pass, fail;
    private static DogEntity dog;
    private static Vec3 mark;

    private record Step(String name, int after, Runnable action) {
    }

    private SelfTest() {
    }

    @SubscribeEvent
    public static void chat(ClientChatReceivedEvent event) {
        if (ENABLED) {
            String s = event.getMessage().getString();
            CHAT.add(s);
            out("  chat: " + s);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (!ENABLED || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            connectWhenReady(mc);
            return;
        }
        if (!started) {
            if (++joinedTicks < 80) return;
            started = true;
            mc.options.pauseOnLostFocus = false;
            script();
        }
        // Pausenmenü (z. B. nach Fokusverlust) würde Eingaben schlucken
        if (mc.screen instanceof net.minecraft.client.gui.screens.PauseScreen) mc.setScreen(null);
        if (PENDING_USE != null) {
            if (++pendingTicks >= 4) {
                Entity t = PENDING_USE;
                PENDING_USE = null;
                pendingTicks = 0;
                aimAndClick(t, ++useTries < 3);
            }
            return;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        Step s = STEPS.poll();
        if (s == null) return;
        try {
            s.action.run();
        } catch (Throwable t) {
            check(s.name + " (Ausnahme)", false, t.toString());
        }
        wait = s.after;
    }

    private static int menuTicks;
    private static int attempts;

    /** Verbindet erst, wenn das Hauptmenü fertig geladen ist (Schnellstart beim Spielstart ist unzuverlässig). */
    private static void connectWhenReady(Minecraft mc) {
        String addr = System.getProperty("pfoten.selftest.server");
        if (addr == null || started) return;
        // Titelbild, Barrierefreiheits-Begrüßung beim ersten Start oder "Verbindung getrennt"
        boolean idle = mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen
                || mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen
                || mc.screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen;
        if (!idle || mc.getOverlay() != null) {
            menuTicks = 0;
            return;
        }
        if (++menuTicks < 60 || attempts >= 4) return;
        menuTicks = 0;
        attempts++;
        System.out.println("[SELFTEST] Verbinde mit " + addr + " (Versuch " + attempts + ")");
        net.minecraft.client.gui.screens.ConnectScreen.startConnecting(new net.minecraft.client.gui.screens.TitleScreen(), mc,
                net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(addr),
                new net.minecraft.client.multiplayer.ServerData("Pfotenfreunde-Test", addr, false), false);
    }

    // ------------------------------------------------------------------ Testablauf

    private static void script() {
        try {
            log = new PrintWriter(Files.newBufferedWriter(Path.of("selftest.log"), StandardCharsets.UTF_8), true);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        if (Boolean.getBoolean("pfoten.selftest.gallery")) {
            gallery();
            return;
        }
        out("=== Pfotenfreunde Selbsttest ===");
        cmd("gamemode survival", 2);
        cmd("time set day", 1);
        cmd("weather clear", 1);
        cmd("gamerule doMobSpawning false", 1);
        cmd("gamerule doDaylightCycle false", 1);
        cmd("kill @e[type=!player]", 2);
        cmd("clear", 1);
        cmd("effect give @s resistance 99999 4 true", 1);
        cmd("effect give @s saturation 99999 1 true", 1);
        cmd("fill -20 -60 -20 80 -56 20 air", 2);
        cmd("fill -20 -63 -20 80 -61 20 grass_block", 2);
        cmd("tp @s 0 -60 0 0 0", 20);
        cmd("hund admin geben labrador", 40);
        step("Hund gefunden", 5, () -> {
            dog = nearestDog();
            check("Hund gefunden", dog != null, dog == null ? "kein Hund in der Nähe" : dog.getName().getString());
        });

        // --- Schleichen + Rechtsklick öffnet das Menü
        step("Schleichen an", 4, () -> shift(true));
        step("Rechtsklick (Schleichen)", 15, () -> use(dog));
        step("Menü offen (Schleichen + Rechtsklick)", 2, () -> checkScreen("Menü offen (Schleichen + Rechtsklick)"));
        step("Menü-Inhalt", 2, SelfTest::dumpMenu);
        step("Schleichen aus", 4, () -> {
            shift(false);
            close();
        });

        // --- Rechtsklick ohne Schleichen = Sitz umschalten
        step("Rechtsklick Sitz", 15, () -> use(dog));
        step("Sitzt", 2, () -> check("Rechtsklick: Hund sitzt", dog.isInSittingPose(), "sitting=" + dog.isInSittingPose()));
        step("Rechtsklick Aufstehen", 15, () -> use(dog));
        step("Steht", 2, () -> check("Rechtsklick: Hund steht auf", !dog.isInSittingPose(), "sitting=" + dog.isInSittingPose()));

        // --- Folgen
        cmd("tp @s 14 -60 0 90 0", 140);
        step("Folgen 14 Blöcke", 2, () -> checkNear("Folgt auf 14 Blöcke", 5));
        cmd("tp @s 45 -60 0 90 0", 80);
        step("Folgen 31 Blöcke (Teleport)", 2, () -> checkNear("Folgt auf 31 Blöcke (teleportiert)", 6));
        cmd("tp @s 45 -60 0 90 0", 5);
        step("Laufen Start", 0, () -> {
            mark = Minecraft.getInstance().player.position();
            Minecraft.getInstance().options.keyUp.setDown(true);
        });
        wait("laufen", 100);
        step("Laufen Ende", 60, () -> Minecraft.getInstance().options.keyUp.setDown(false));
        step("Folgt beim Laufen", 2, () -> {
            double walked = Minecraft.getInstance().player.position().distanceTo(mark);
            out("  gelaufen: " + String.format("%.1f", walked));
            checkNear("Folgt beim Laufen", 6);
        });

        // --- Menü-Befehl, Modus-Knöpfe
        cmd("hund menu", 15);
        step("/hund menu", 2, () -> checkScreen("/hund menu öffnet Menü"));
        step("Klick Sitz", 15, () -> click(29));
        step("Sitz per Menü", 2, () -> check("Menü: Sitz", dog.isInSittingPose(), "sitting=" + dog.isInSittingPose()));
        step("Klick Folgen", 15, () -> click(28));
        step("Folgen per Menü", 2, () -> check("Menü: Folgen", !dog.isInSittingPose(), "sitting=" + dog.isInSittingPose()));
        step("Klick Streicheln", 15, () -> click(19));
        step("Schließen", 5, SelfTest::close);

        // --- Leckerli
        cmd("clear", 1);
        cmd("give @s pfotenfreunde:leckerli 5", 5);
        step("Hotbar 0", 3, () -> Minecraft.getInstance().player.getInventory().selected = 0);
        step("Leckerli geben", 15, () -> {
            CHAT.clear();
            use(dog);
        });
        step("Leckerli verbraucht", 2, () -> {
            int n = Minecraft.getInstance().player.getInventory().countItem(de.pfotenfreunde.item.PfotenItems.LECKERLI.get());
            check("Leckerli wird gefüttert", n == 4, "übrig=" + n);
        });
        step("Schleichen + Rechtsklick mit Leckerli", 4, () -> shift(true));
        step("Rechtsklick", 15, () -> use(dog));
        step("Menü mit Item", 2, () -> {
            out("  (Schleichen + Leckerli: Screen=" + screenTitle() + ")");
            shift(false);
            close();
        });

        // --- Schleichen + Rechtsklick mit Stock in der Hand
        cmd("clear", 1);
        cmd("give @s stick", 5);
        step("Schleichen", 4, () -> shift(true));
        step("Rechtsklick mit Stock", 15, () -> use(dog));
        step("Menü mit Stock", 2, () -> checkScreen("Schleichen + Rechtsklick mit Stock öffnet Menü"));
        step("Schleichen aus", 4, () -> {
            shift(false);
            close();
        });
        cmd("clear", 2);

        // --- Rufliste: Schleichen + Linksklick in die Luft
        step("Nach oben schauen", 2, () -> Minecraft.getInstance().player.setXRot(-80));
        step("Schleichen", 4, () -> shift(true));
        step("Linksklick Luft", 15, () -> KeyMapping.click(key(Minecraft.getInstance().options.keyAttack)));
        step("Rufliste", 2, () -> checkScreen("Schleichen + Linksklick öffnet Rufliste"));
        step("Schleichen aus", 4, () -> {
            shift(false);
            close();
            Minecraft.getInstance().player.setXRot(0);
        });

        // --- Ball
        step("Hund holen", 10, () -> Minecraft.getInstance().player.connection.sendCommand("tp " + dog.getStringUUID() + " @s"));
        cmd("give @s pfotenfreunde:ball 1", 5);
        step("Hotbar 0", 3, () -> Minecraft.getInstance().player.getInventory().selected = 0);
        step("Ball werfen", 0, () -> {
            CHAT.clear();
            Minecraft.getInstance().player.setXRot(-20);
            KeyMapping.click(key(Minecraft.getInstance().options.keyUse));
        });
        wait("Ball holen", 260);
        step("Ball zurück", 2, () -> {
            int n = Minecraft.getInstance().player.getInventory().countItem(de.pfotenfreunde.item.PfotenItems.BALL.get());
            check("Ball wird zurückgebracht", n == 1, "Bälle im Inventar=" + n + " | " + String.join(" | ", CHAT));
            Minecraft.getInstance().player.setXRot(0);
        });
        cmd("clear", 2);

        // --- Reiten + Schwimmen
        cmd("hund admin max", 20);
        step("Hund holen", 10, () -> Minecraft.getInstance().player.connection.sendCommand("tp " + dog.getStringUUID() + " @s"));
        cmd("hund reiten", 40);
        step("Reitmodus aktiv", 2, () -> check("Reitmodus an", dog.isRideMode(), String.join(" | ", CHAT)));
        step("Aufsitzen", 15, () -> use(dog));
        step("Sitzt auf", 2, () -> check("Aufsitzen per Rechtsklick", Minecraft.getInstance().player.getVehicle() == dog,
                "vehicle=" + Minecraft.getInstance().player.getVehicle()));
        cmd("fill 50 -63 -6 75 -61 6 water", 5);
        step("Reiten Start", 0, () -> {
            Minecraft.getInstance().player.setYRot(-90);
            mark = dog.position();
            Minecraft.getInstance().options.keyUp.setDown(true);
        });
        wait("reiten", 60);
        step("Geritten", 0, () -> {
            double moved = dog.position().distanceTo(mark);
            check("Reiten: Hund läuft", moved > 4, String.format("Weg=%.1f", moved));
        });
        wait("schwimmen", 100);
        step("Schwimmen", 0, () -> {
            boolean riding = Minecraft.getInstance().player.getVehicle() == dog;
            check("Schwimmen: noch im Sattel", riding, "vehicle=" + Minecraft.getInstance().player.getVehicle());
            check("Schwimmen: im/über Wasser unterwegs", dog.getX() > 50, String.format("x=%.1f y=%.1f inWater=%s", dog.getX(), dog.getY(), dog.isInWater()));
            check("Schwimmen: nicht untergegangen", dog.getY() > -62.5 || dog.getX() > 75, String.format("y=%.2f", dog.getY()));
        });
        wait("ans Ufer", 80);
        step("Ufer", 2, () -> {
            Minecraft.getInstance().options.keyUp.setDown(false);
            check("Schwimmen: drüben angekommen", dog.getX() > 74, String.format("x=%.1f y=%.1f", dog.getX(), dog.getY()));
        });
        step("Absteigen", 10, () -> shift(true));
        step("Abgestiegen", 4, () -> {
            check("Absteigen mit Schleichen", Minecraft.getInstance().player.getVehicle() == null, "");
            shift(false);
        });

        cmd("tp @s 0 -60 0 0 0", 20);
        // --- Tierheim
        cmd("give @s emerald 64", 3);
        cmd("hund tierheim", 15);
        step("Tierheim", 2, () -> checkScreen("/hund tierheim öffnet Tierheim"));
        step("Rasse wählen", 20, () -> {
            CHAT.clear();
            click(10);
        });
        step("Nach Namen gefragt", 2, () -> {
            out("  Screen nach Klick: " + screenTitle());
            check("Tierheim: Hund adoptiert", CHAT.stream().anyMatch(s -> s.contains("Willkommen zu Hause")), String.join(" | ", CHAT));
        });
        step("Name eingeben", 20, () -> {
            close();
            Minecraft.getInstance().player.connection.sendChat("Testi");
        });
        step("Name gesetzt", 2, () -> {
            boolean named = Minecraft.getInstance().level.getEntitiesOfClass(DogEntity.class,
                    Minecraft.getInstance().player.getBoundingBox().inflate(16)).stream()
                    .anyMatch(d -> d.getCustomName() != null && d.getCustomName().getString().contains("Testi"));
            check("Tierheim: Name per Chat gesetzt", named, String.join(" | ", CHAT));
        });

        step("Ende", 0, () -> {
            out("=== Ergebnis: " + pass + " bestanden, " + fail + " fehlgeschlagen ===");
            if (Boolean.getBoolean("pfoten.selftest.exit")) Minecraft.getInstance().stop();
        });
    }

    // ------------------------------------------------------------------ Galerie (Screenshots aller Rassenmodelle)

    private static final List<DogEntity> SHOWN = new ArrayList<>();

    private static void gallery() {
        out("=== Pfotenfreunde Galerie ===");
        cmd("gamemode creative", 2);
        cmd("time set noon", 1);
        cmd("weather clear", 1);
        cmd("gamerule doMobSpawning false", 1);
        cmd("gamerule doDaylightCycle false", 1);
        cmd("kill @e[type=!player]", 2);
        cmd("fill -12 -60 -6 12 -54 14 air", 2);
        cmd("fill -12 -61 -6 12 -61 14 grass_block", 2);
        cmd("tp @s 0 -60 0 0 18", 20);
        step("HUD aus", 2, () -> Minecraft.getInstance().options.hideGui = true);
        List<String> ids = de.pfotenfreunde.breed.Breeds.all().stream().map(de.pfotenfreunde.breed.Breed::id).toList();
        int per = 3;
        for (int start = 0, shot = 1; start < ids.size(); start += per, shot++) {
            List<String> batch = ids.subList(start, Math.min(ids.size(), start + per));
            String tag = String.format("%02d", shot);
            cmd("kill @e[type=pfotenfreunde:dog]", 10);
            for (String id : batch) cmd("hund admin geben " + id, 25);
            step("Aufstellen " + tag, 10, () -> {
                SHOWN.clear();
                Minecraft mc = Minecraft.getInstance();
                for (String id : batch) {
                    mc.level.getEntitiesOfClass(DogEntity.class, mc.player.getBoundingBox().inflate(40))
                            .stream().filter(d -> d.breed().id().equals(id) && !SHOWN.contains(d)).findFirst().ifPresent(SHOWN::add);
                }
                out("Galerie " + tag + ": " + String.join(", ", batch) + " (" + SHOWN.size() + " gefunden)");
                for (DogEntity d : SHOWN) mc.player.connection.sendCommand("data merge entity " + d.getStringUUID() + " {NoAI:1b}");
            });
            arrange(90, 25);
            shot("gallery_" + tag + "_side");
            arrange(135, 25);
            shot("gallery_" + tag + "_front");
            step("Rennen " + tag, 5, () -> DogModel.forcedPose = "run");
            arrange(90, 25);
            shot("gallery_" + tag + "_run");
            step("Schnüffeln " + tag, 5, () -> DogModel.forcedPose = "sniff");
            shot("gallery_" + tag + "_sniff");
            step("Normal " + tag, 5, () -> DogModel.forcedPose = "");
            arrange(135, 25);
            step("Sitzen " + tag, 25, () -> {
                for (DogEntity d : SHOWN)
                    Minecraft.getInstance().player.connection.sendCommand("data merge entity " + d.getStringUUID() + " {Sitting:1b}");
            });
            shot("gallery_" + tag + "_sit");
        }
        // Welpen: die letzte Gruppe noch einmal als Welpe
        step("Welpen", 30, () -> {
            for (DogEntity d : SHOWN)
                Minecraft.getInstance().player.connection.sendCommand("data merge entity " + d.getStringUUID() + " {Sitting:0b,Age:-24000}");
        });
        arrange(150, 25);
        shot("gallery_baby");
        step("Ende", 0, () -> {
            out("=== Galerie fertig ===");
            if (Boolean.getBoolean("pfoten.selftest.exit")) Minecraft.getInstance().stop();
        });
    }

    /** Hunde nebeneinander in 4,5 Blöcken Abstand vor der Kamera aufstellen. */
    private static void arrange(float yaw, int after) {
        step("Aufstellen " + yaw, 10, () -> {
            Minecraft mc = Minecraft.getInstance();
            for (int i = 0; i < SHOWN.size(); i++) {
                double x = -3.0 + i * 3.0;
                mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp %s %.2f -60 4.5 %.0f 0", SHOWN.get(i).getStringUUID(), -x, yaw));
            }
            mc.player.setYRot(0);
            mc.player.setXRot(18);
        });
        // Ohne KI dreht sich der Körper nach einem Teleport nicht mit – auf dem Client direkt ausrichten
        step("Ausrichten " + yaw, after, () -> {
            for (DogEntity d : SHOWN) {
                d.yBodyRot = d.yBodyRotO = yaw;
                d.yHeadRot = d.yHeadRotO = yaw;
                d.setYRot(yaw);
                d.yRotO = yaw;
            }
        });
    }

    private static void shot(String name) {
        step("Screenshot " + name, 5, () -> {
            Minecraft mc = Minecraft.getInstance();
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), msg -> out("  " + name + ": " + msg.getString()));
        });
    }

    // ------------------------------------------------------------------ Hilfen

    private static void step(String name, int after, Runnable r) {
        STEPS.add(new Step(name, after, r));
    }

    private static void wait(String name, int ticks) {
        STEPS.add(new Step(name, ticks, () -> {
        }));
    }

    private static void cmd(String c, int after) {
        step("/" + c, after, () -> Minecraft.getInstance().player.connection.sendCommand(c));
    }

    private static InputConstants.Key key(KeyMapping k) {
        return k.getKey();
    }

    private static void shift(boolean down) {
        Minecraft.getInstance().options.keyShift.setDown(down);
    }

    /** Holt den Hund auf 2 Blöcke heran (Reichweite im Überlebensmodus ist 3), dann zielen und klicken. */
    private static void use(Entity target) {
        Minecraft mc = Minecraft.getInstance();
        if (target.distanceTo(mc.player) > 2.6) {
            useTries = 0;
            fetch(target);
            return;
        }
        useTries = 0;
        aimAndClick(target, true);
    }

    private static int useTries;

    private static void fetch(Entity target) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 p = mc.player.position().add(mc.player.getLookAngle().multiply(1, 0, 1).normalize().scale(2));
        mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp %s %.2f %.2f %.2f", target.getStringUUID(), p.x, mc.player.getY(), p.z));
        PENDING_USE = target;
    }

    private static Entity PENDING_USE;

    private static void aimAndClick(Entity target, boolean mayRetry) {
        Minecraft mc = Minecraft.getInstance();
        mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
        mc.gameRenderer.pick(1.0f);
        HitResult hit = mc.hitResult;
        boolean onDog = hit instanceof EntityHitResult eh && eh.getEntity() == target;
        if (!onDog && mayRetry) {
            // Hund ist gerade weggelaufen oder etwas steht im Weg: noch einmal direkt vor den Spieler holen
            fetch(target);
            return;
        }
        if (!onDog) out("  WARN: Fadenkreuz nicht auf dem Hund (" + (hit == null ? "null" : hit.getType()
                + (hit instanceof EntityHitResult eh ? " " + eh.getEntity() : "")) + ", Ziel " + target + ")");
        KeyMapping.click(key(mc.options.keyUse));
    }

    private static void click(int slot) {
        Minecraft mc = Minecraft.getInstance();
        mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, slot, 0, ClickType.PICKUP, mc.player);
    }

    private static void close() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) mc.player.closeContainer();
    }

    private static String screenTitle() {
        Minecraft mc = Minecraft.getInstance();
        return mc.screen == null ? "<kein Screen>" : mc.screen.getClass().getSimpleName() + " '" + mc.screen.getTitle().getString() + "'";
    }

    private static void checkScreen(String name) {
        check(name, Minecraft.getInstance().screen instanceof AbstractContainerScreen<?>, screenTitle());
    }

    private static void dumpMenu() {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof AbstractContainerScreen<?>)) return;
        StringBuilder sb = new StringBuilder("  Slots:");
        for (int i = 0; i < Math.min(54, mc.player.containerMenu.slots.size()); i++) {
            ItemStack s = mc.player.containerMenu.getSlot(i).getItem();
            if (!s.isEmpty() && !s.getHoverName().getString().isBlank()) sb.append(" [").append(i).append("]").append(s.getHoverName().getString());
        }
        out(sb.toString());
    }

    private static void checkNear(String name, double max) {
        Minecraft mc = Minecraft.getInstance();
        double d = dog == null ? -1 : dog.position().distanceTo(mc.player.position());
        check(name, dog != null && d <= max, String.format("Abstand=%.1f sitting=%s", d, dog == null ? "?" : dog.isInSittingPose()));
    }

    private static DogEntity nearestDog() {
        Minecraft mc = Minecraft.getInstance();
        Supplier<List<DogEntity>> all = () -> mc.level.getEntitiesOfClass(DogEntity.class, mc.player.getBoundingBox().inflate(12));
        return all.get().stream().filter(d -> mc.player.getUUID().equals(d.getOwnerUUID()))
                .min(Comparator.comparingDouble(d -> d.distanceToSqr(mc.player))).orElse(null);
    }

    private static void check(String name, boolean ok, String detail) {
        if (ok) pass++;
        else fail++;
        out((ok ? "PASS " : "FAIL ") + name + (detail == null || detail.isEmpty() ? "" : "  -> " + detail));
    }

    private static void out(String s) {
        System.out.println("[SELFTEST] " + s);
        if (log != null) log.println(s);
    }
}
