package de.pfotenfreunde.net;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.data.PfotenData;
import de.pfotenfreunde.gui.CallMenu;
import de.pfotenfreunde.item.PfotenItems;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Supplier;

/** Ein einziges Paket: Schleichen + Linksklick in die Luft (das sieht nur der Client) → Rufliste öffnen. */
public final class Net {

    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Pfotenfreunde.MODID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private Net() {
    }

    public static void register() {
        CHANNEL.registerMessage(0, OpenCallList.class, (msg, buf) -> {
        }, buf -> new OpenCallList(), Net::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    public record OpenCallList() {
    }

    private static void handle(OpenCallList msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> {
            ServerPlayer p = c.getSender();
            if (p == null || !p.isShiftKeyDown()) return;
            boolean whistle = p.getMainHandItem().is(PfotenItems.PFEIFE.get());
            if ((whistle || p.getMainHandItem().isEmpty()) && PfotenData.get().count(p.getUUID()) > 0) new CallMenu(p).open();
        });
        c.setPacketHandled(true);
    }

    static void unused(FriendlyByteBuf buf) {
    }
}
