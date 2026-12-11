package br.com.closelook.client.compat;

import br.com.closelook.compat.CompatLevel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

/** Modelo de um item (inclusive de outros mods) dentro das telas. */
public interface ItemModelAdapter {
    String id();

    boolean matches(ItemStack stack);

    CompatLevel level(ItemStack stack);

    void render(GuiGraphics g, ItemStack stack, int x, int y);
}
