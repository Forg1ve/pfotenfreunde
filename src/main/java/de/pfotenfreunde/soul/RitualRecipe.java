package de.pfotenfreunde.soul;

import de.pfotenfreunde.Pfotenfreunde;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Erweckungsritual (Werkbank):
 * <pre>
 *   .  Ghast-Träne  .
 *   Goldener Apfel  Seele  Goldener Apfel
 *   .  Knochenblock .
 * </pre>
 * Das Ergebnis übernimmt alle Daten der Seele.
 */
public final class RitualRecipe extends CustomRecipe {

    public RitualRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer inv, Level level) {
        if (inv.getWidth() != 3 || inv.getHeight() != 3) return false;
        for (int i = 0; i < 9; i++) {
            ItemStack it = inv.getItem(i);
            boolean ok = switch (i) {
                case 1 -> it.is(Items.GHAST_TEAR);
                case 3, 5 -> it.is(Items.GOLDEN_APPLE);
                case 4 -> Souls.isSoul(it);
                case 7 -> it.is(Items.BONE_BLOCK);
                default -> it.isEmpty();
            };
            if (!ok) return false;
        }
        return true;
    }

    @Override
    public ItemStack assemble(CraftingContainer inv, RegistryAccess access) {
        ItemStack soul = inv.getItem(4);
        return Souls.isSoul(soul) ? Souls.ritualFrom(soul) : ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width >= 3 && height >= 3;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return Pfotenfreunde.RITUAL_SERIALIZER.get();
    }
}
