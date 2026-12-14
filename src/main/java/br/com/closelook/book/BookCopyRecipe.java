package br.com.closelook.book;

import br.com.closelook.item.RealBookItem;
import br.com.closelook.registry.ModRecipes;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Cópia de um livro importado: o livro e um livro em branco. O original fica na grade; a cópia sai igual a ele, com os
 * riscos e as folhas que faltam (os marcadores de página são itens e continuam só no original).
 */
public class BookCopyRecipe extends CustomRecipe {
    public BookCopyRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    private static int source(CraftingContainer c) {
        int source = -1, blank = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (s.isEmpty()) continue;
            if (RealBookItem.copyId(s) != null) {
                if (source >= 0) return -1;
                source = i;
            } else if (RealBookItem.isBlank(s)) blank++;
            else return -1;
        }
        return blank == 1 ? source : -1;
    }

    @Override
    public boolean matches(CraftingContainer c, Level level) {
        return source(c) >= 0;
    }

    @Override
    public ItemStack assemble(CraftingContainer c, RegistryAccess access) {
        int i = source(c);
        return i < 0 ? ItemStack.EMPTY : RealBookItem.pendingCopy(c.getItem(i));
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer c) {
        NonNullList<ItemStack> out = super.getRemainingItems(c);
        int i = source(c);
        if (i >= 0) out.set(i, c.getItem(i).copyWithCount(1));
        return out;
    }

    @Override
    public boolean canCraftInDimensions(int w, int h) {
        return w * h >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.BOOK_COPY.get();
    }
}
