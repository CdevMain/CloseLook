package br.com.bobeffects;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.Tags;

/** Óculos + linha = óculos com cordão, mantendo a cor e o nome. */
public class StrapRecipe extends CustomRecipe {
    public StrapRecipe(ResourceLocation id, CraftingBookCategory c) {
        super(id, c);
    }

    private static ItemStack glasses(CraftingContainer in) {
        ItemStack glasses = ItemStack.EMPTY;
        int string = 0;
        for (int i = 0; i < in.getContainerSize(); i++) {
            ItemStack s = in.getItem(i);
            if (s.isEmpty()) continue;
            if (s.getItem() instanceof GlassesItem && !GlassesItem.hasStrap(s) && glasses.isEmpty()) glasses = s;
            else if (s.is(Tags.Items.STRING) && string == 0) string++;
            else return ItemStack.EMPTY;
        }
        return string == 1 ? glasses : ItemStack.EMPTY;
    }

    @Override
    public boolean matches(CraftingContainer in, Level level) {
        return !glasses(in).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingContainer in, RegistryAccess access) {
        ItemStack g = glasses(in);
        return g.isEmpty() ? g : GlassesItem.strapped(g);
    }

    @Override
    public boolean canCraftInDimensions(int w, int h) {
        return w * h >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return BobEffects.STRAP.get();
    }
}
