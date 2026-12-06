package de.pfotenfreunde.item;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.util.Ui;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;

/** Die Mod-Items: Leckerli, Ball, Pfeife, Bürste, Vertrag, Seele, Ritual-Knochen und ein Menü-Symbol. */
public final class PfotenItems {

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Pfotenfreunde.MODID);

    public static final RegistryObject<Item> LECKERLI = ITEMS.register("leckerli", () -> new Described(new Item.Properties().stacksTo(64),
            "Rechtsklick auf deinen Hund: füttern.", "Wird beim Training als Belohnung gebraucht."));
    public static final RegistryObject<Item> BALL = ITEMS.register("ball", () -> new Described(new Item.Properties().stacksTo(16),
            "Rechtsklick: werfen. Dein Hund holt ihn", "zurück und lernt dabei Apportieren."));
    public static final RegistryObject<Item> PFEIFE = ITEMS.register("pfeife", () -> new Described(new Item.Properties().stacksTo(1),
            "Rechtsklick: alle Hunde zu dir rufen.", "Schleichen + Rechtsklick: Sitz / Auf!",
            "Schleichen + Linksklick: wer gerufen wird", "Teleport über weite Strecken ab Gehorsam Lv2."));
    public static final RegistryObject<Item> BUERSTE = ITEMS.register("buerste", () -> new Described(new Item.Properties().stacksTo(1),
            "Rechtsklick auf deinen Hund: bürsten.", "Macht gute Laune und stärkt die Bindung."));
    public static final RegistryObject<Item> VERTRAG = ITEMS.register("vertrag", () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<Item> SEELE = ITEMS.register("seele", () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
    public static final RegistryObject<Item> RITUAL = ITEMS.register("ritual", () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));
    /** Nur für Menüs (Rassen-Symbole, Herz). */
    public static final RegistryObject<Item> ICON = ITEMS.register("icon", () -> new Item(new Item.Properties().stacksTo(1)));

    private PfotenItems() {
    }

    /** Item mit fester Beschreibung im Tooltip. */
    public static class Described extends Item {
        private final String[] lines;

        public Described(Properties props, String... lines) {
            super(props);
            this.lines = lines;
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            for (String l : lines) tooltip.add(Component.literal(l).withStyle(ChatFormatting.GRAY));
        }
    }

    /** Symbol-Item für Menüs: Rasse oder "herz". */
    public static ItemStack icon(String key) {
        ItemStack stack = new ItemStack(ICON.get());
        int model = key.equals("herz") ? 1 : 100 + de.pfotenfreunde.breed.Breeds.all().indexOf(de.pfotenfreunde.breed.Breeds.byId(key));
        stack.getOrCreateTag().putInt("CustomModelData", model);
        return stack;
    }

    public static ItemStack named(Item item, String name, String... lore) {
        return Ui.item(item, name, lore);
    }

    public static int countTreats(Player player) {
        int n = 0;
        for (ItemStack it : player.getInventory().items) if (it.is(LECKERLI.get())) n += it.getCount();
        for (ItemStack it : player.getInventory().offhand) if (it.is(LECKERLI.get())) n += it.getCount();
        return n;
    }

    public static boolean takeTreat(Player player) {
        if (player.getAbilities().instabuild && countTreats(player) > 0) return true;
        for (ItemStack it : player.getInventory().items) {
            if (it.is(LECKERLI.get())) {
                it.shrink(1);
                return true;
            }
        }
        for (ItemStack it : player.getInventory().offhand) {
            if (it.is(LECKERLI.get())) {
                it.shrink(1);
                return true;
            }
        }
        return false;
    }

    public static void sync(ServerPlayer p) {
        p.inventoryMenu.broadcastChanges();
    }
}
