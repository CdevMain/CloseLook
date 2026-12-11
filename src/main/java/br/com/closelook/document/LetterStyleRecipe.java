package br.com.closelook.document;

import br.com.closelook.item.LetterItem;
import br.com.closelook.registry.ModRecipes;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Carta vazia + corante = carta colorida; + pétalas rosa = branquinha com coração rosa; + pó de blaze = branquinha
 * com foguinho.
 */
public class LetterStyleRecipe extends CustomRecipe {
    public LetterStyleRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    /** Carta + um ou mais corantes (mistura como na armadura de couro), ou carta + um enfeite (pétalas / pó de blaze). */
    private record Found(ItemStack letter, java.util.List<net.minecraft.world.item.DyeColor> dyes, ItemStack motif) {
    }

    private static Found find(CraftingContainer inv) {
        ItemStack letter = ItemStack.EMPTY, motif = ItemStack.EMPTY;
        java.util.List<net.minecraft.world.item.DyeColor> dyes = new java.util.ArrayList<>();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            if (s.getItem() instanceof LetterItem && letter.isEmpty()) letter = s;
            else if (s.getItem() instanceof DyeItem d) dyes.add(d.getDyeColor());
            else if (motif.isEmpty() && (s.is(Items.PINK_PETALS) || s.is(Items.BLAZE_POWDER))) motif = s;
            else return null;
        }
        if (letter.isEmpty() || (dyes.isEmpty() == motif.isEmpty()) || LetterItem.hasContent(letter)
                || LetterItem.seal(letter) != LetterItem.Seal.NONE || LetterItem.stamp(letter) != null) return null;
        return new Found(letter, dyes, motif);
    }

    @Override
    public boolean matches(CraftingContainer inv, Level level) {
        return find(inv) != null;
    }

    @Override
    public ItemStack assemble(CraftingContainer inv, RegistryAccess access) {
        Found f = find(inv);
        if (f == null) return ItemStack.EMPTY;
        ItemStack out = f.letter().copyWithCount(1);
        // Tingir mantém o enfeite (coração/foguinho) e mistura com a cor que a carta já tinha.
        if (!f.dyes().isEmpty()) LetterItem.setLook(out, LetterItem.style(out), LetterItem.mix(LetterItem.dyed(out), f.dyes()));
        else if (f.motif().is(Items.PINK_PETALS)) LetterItem.setLook(out, LetterItem.Style.HEART, LetterItem.WHITE);
        else LetterItem.setLook(out, LetterItem.Style.FIRE, LetterItem.WHITE);
        return out;
    }

    @Override
    public boolean canCraftInDimensions(int w, int h) {
        return w * h >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.LETTER_STYLE.get();
    }
}
