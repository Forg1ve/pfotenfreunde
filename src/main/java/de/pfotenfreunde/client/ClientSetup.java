package de.pfotenfreunde.client;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Nur auf dem Client: Renderer anmelden und Schleichen + Linksklick in die Luft an den Server melden. */
public final class ClientSetup {

    private ClientSetup() {
    }

    @Mod.EventBusSubscriber(modid = Pfotenfreunde.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModEvents {
        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(Pfotenfreunde.DOG.get(), DogRenderer::new);
        }
    }

    @Mod.EventBusSubscriber(modid = Pfotenfreunde.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeEvents {
        private static long last;

        @SubscribeEvent
        public static void leftClickAir(PlayerInteractEvent.LeftClickEmpty event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || !mc.player.isShiftKeyDown()) return;
            long now = System.currentTimeMillis();
            if (now - last < 500) return;
            last = now;
            Net.CHANNEL.sendToServer(new Net.OpenCallList());
        }
    }
}
