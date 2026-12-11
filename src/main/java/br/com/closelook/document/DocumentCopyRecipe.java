package br.com.closelook.document;

import br.com.closelook.item.DocumentItem;
import br.com.closelook.registry.ModItems;
import br.com.closelook.registry.ModRecipes;
import net.minecraft.core.NonNullList;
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
 * Cópia de documento na mesa de trabalho: documento + papel + bolsa de tinta. O original volta para
 * a grade intacto; o resultado é uma cópia pendente que recebe identidade própria no servidor ao
 * ser retirada ({@link DocumentItem#onCraftedBy}).
 */
public class DocumentCopyRecipe extends CustomRecipe {
    public DocumentCopyRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    private static int sourceSlot(CraftingContainer c) {
        int source = -1, paper = 0, ink = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (s.isEmpty()) continue;
            if (DocumentItem.isDocument(s) && DocumentItem.documentId(s) != null) {
                if (source >= 0) return -1;
                source = i;
            } else if (s.is(Items.PAPER)) paper++;
            else if (s.is(Items.INK_SAC)) ink++;
            else return -1;
        }
        return paper == 1 && ink == 1 ? source : -1;
    }

    @Override
    public boolean matches(CraftingContainer c, Level level) {
        return sourceSlot(c) >= 0;
    }

    @Override
    public ItemStack assemble(CraftingContainer c, RegistryAccess access) {
        int slot = sourceSlot(c);
        if (slot < 0) return ItemStack.EMPTY;
        ItemStack copy = new ItemStack(ModItems.DOCUMENT.get());
        DocumentItem.markPendingCopy(copy, c.getItem(slot));
        return copy;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer c) {
        NonNullList<ItemStack> out = super.getRemainingItems(c);
        int slot = sourceSlot(c);
        if (slot >= 0) out.set(slot, c.getItem(slot).copyWithCount(1));
        return out;
    }

    @Override
    public boolean canCraftInDimensions(int w, int h) {
        return w * h >= 3;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.DOCUMENT_COPY.get();
    }
}
