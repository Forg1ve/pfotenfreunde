package de.pfotenfreunde.item;

import de.pfotenfreunde.gui.Ui;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Locale;

/** Die Plugin-Items: Leckerli, Ball, Hundepfeife und Bürste. */
@SuppressWarnings("UnstableApiUsage")
public final class CustomItems {

    public enum Type {
        LECKERLI(Material.COOKIE, "leckerli", "<#E8A55C>Hundeleckerli", 64,
                "<gray>Rechtsklick auf deinen Hund: füttern.",
                "<gray>Wird beim Training als Belohnung gebraucht."),
        BALL(Material.SNOWBALL, "ball", "<#C9E34B>Tennisball", 16,
                "<gray>Rechtsklick: werfen. Dein Hund holt ihn",
                "<gray>zurück und lernt dabei <yellow>Apportieren</yellow>."),
        PFEIFE(Material.PAPER, "pfeife", "<#C7CDD6>Hundepfeife", 1,
                "<gray>Rechtsklick: alle Hunde zu dir rufen.",
                "<gray>Schleichen + Rechtsklick: Sitz / Auf!",
                "<gray>Schleichen + Linksklick: wer gerufen wird",
                "<dark_gray>Teleport über weite Strecken ab Gehorsam Lv2."),
        BUERSTE(Material.BRUSH, "buerste", "<#C68650>Fellbürste", 1,
                "<gray>Rechtsklick auf deinen Hund: bürsten.",
                "<gray>Macht gute Laune und stärkt die Bindung.");

        public final Material material;
        public final String model;
        public final String name;
        public final int maxStack;
        public final String[] lore;

        Type(Material material, String model, String name, int maxStack, String... lore) {
            this.material = material;
            this.model = model;
            this.name = name;
            this.maxStack = maxStack;
            this.lore = lore;
        }
    }

    private static NamespacedKey key;

    private CustomItems() {
    }

    public static void init(Plugin plugin) {
        key = new NamespacedKey(plugin, "item");
        registerRecipes(plugin);
    }

    public static ItemStack create(Type type, int amount) {
        ItemStack stack = Ui.modelItem(type.material, type.model, type.name, List.of(type.lore));
        stack.setData(DataComponentTypes.MAX_STACK_SIZE, type.maxStack);
        stack.editPersistentDataContainer(pdc -> pdc.set(key, PersistentDataType.STRING, type.name()));
        stack.setAmount(Math.max(1, Math.min(amount, type.maxStack)));
        return stack;
    }

    public static Type typeOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || key == null) return null;
        String id = stack.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (id == null) return null;
        try {
            return Type.valueOf(id.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static boolean is(ItemStack stack, Type type) {
        return typeOf(stack) == type;
    }

    private static void registerRecipes(Plugin plugin) {
        RecipeChoice meat = new RecipeChoice.MaterialChoice(Material.BEEF, Material.PORKCHOP, Material.CHICKEN, Material.MUTTON,
                Material.RABBIT, Material.COOKED_BEEF, Material.COOKED_PORKCHOP, Material.COOKED_CHICKEN, Material.COOKED_MUTTON,
                Material.COOKED_RABBIT, Material.ROTTEN_FLESH);

        ShapelessRecipe treat = new ShapelessRecipe(new NamespacedKey(plugin, "leckerli"), create(Type.LECKERLI, 4));
        treat.addIngredient(Material.WHEAT);
        treat.addIngredient(Material.BONE_MEAL);
        treat.addIngredient(meat);
        add(treat);

        ShapedRecipe ball = new ShapedRecipe(new NamespacedKey(plugin, "ball"), create(Type.BALL, 2));
        ball.shape(" S ", "SWS", " S ");
        ball.setIngredient('S', Material.SLIME_BALL);
        ball.setIngredient('W', new RecipeChoice.MaterialChoice(Material.WHITE_WOOL, Material.LIME_WOOL, Material.YELLOW_WOOL));
        add(ball);

        ShapedRecipe whistle = new ShapedRecipe(new NamespacedKey(plugin, "pfeife"), create(Type.PFEIFE, 1));
        whistle.shape("  S", "II ", "II ");
        whistle.setIngredient('S', Material.STRING);
        whistle.setIngredient('I', Material.IRON_NUGGET);
        add(whistle);

        ShapedRecipe brush = new ShapedRecipe(new NamespacedKey(plugin, "buerste"), create(Type.BUERSTE, 1));
        brush.shape("WWW", " S ", " S ");
        brush.setIngredient('W', new RecipeChoice.MaterialChoice(Material.WHITE_WOOL, Material.BROWN_WOOL, Material.BLACK_WOOL));
        brush.setIngredient('S', Material.STICK);
        add(brush);
    }

    private static void add(Recipe recipe) {
        try {
            Bukkit.addRecipe(recipe, true);
        } catch (IllegalStateException ignored) {
            // bereits registriert
        }
    }

    public static List<NamespacedKey> recipeKeys(Plugin plugin) {
        return List.of(new NamespacedKey(plugin, "leckerli"), new NamespacedKey(plugin, "ball"),
                new NamespacedKey(plugin, "pfeife"), new NamespacedKey(plugin, "buerste"));
    }
}
