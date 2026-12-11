package br.com.closelook.document;

import br.com.closelook.item.LetterItem;
import br.com.closelook.item.TablewareItem;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/** Guardanapo + corantes: tinge como a armadura de couro (mistura com a cor que já tinha). */
public class NapkinDyeRecipe extends CustomRecipe {
    public NapkinDyeRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    private record Found(ItemStack napkin, List<DyeColor> dyes) {
    }

    private static Found find(CraftingContainer inv) {
        ItemStack napkin = ItemStack.EMPTY;
        List<DyeColor> dyes = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            if (TablewareItem.is(s, TablewareItem.Kind.NAPKIN) && napkin.isEmpty()) napkin = s;
            else if (s.getItem() instanceof DyeItem d) dyes.add(d.getDyeColor());
            else return null;
        }
        return napkin.isEmpty() || dyes.isEmpty() ? null : new Found(napkin, dyes);
    }

    @Override
    public boolean matches(CraftingContainer inv, Level level) {
        return find(inv) != null;
    }

    @Override
    public ItemStack assemble(CraftingContainer inv, RegistryAccess access) {
        Found f = find(inv);
        if (f == null) return ItemStack.EMPTY;
        ItemStack out = f.napkin().copyWithCount(1);
        int now = TablewareItem.color(out);
        TablewareItem.setColor(out, LetterItem.mix(now == TablewareItem.WHITE ? null : now, f.dyes()));
        return out;
    }

    @Override
    public boolean canCraftInDimensions(int w, int h) {
        return w * h >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return br.com.closelook.registry.ModRecipes.NAPKIN_DYE.get();
    }
}
