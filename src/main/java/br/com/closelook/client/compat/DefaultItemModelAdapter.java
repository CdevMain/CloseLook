package br.com.closelook.client.compat;

import br.com.closelook.compat.CompatLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/** Itens comuns: o modelo assado do próprio item (inclui renderizadores especiais de outros mods). */
public final class DefaultItemModelAdapter implements ItemModelAdapter {
    @Override
    public String id() {
        return "minecraft:item_model";
    }

    @Override
    public boolean matches(ItemStack stack) {
        return !(stack.getItem() instanceof BlockItem);
    }

    @Override
    public CompatLevel level(ItemStack stack) {
        var key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (key == null || stack.isEmpty()) return CompatLevel.UNSUPPORTED;
        return BakedModels.level(Minecraft.getInstance().getItemRenderer().getModel(stack, null, null, 0), key);
    }

    @Override
    public void render(GuiGraphics g, ItemStack stack, int x, int y) {
        g.renderItem(stack, x, y);
    }
}
