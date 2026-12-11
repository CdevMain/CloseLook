package br.com.closelook.client.compat;

import br.com.closelook.compat.CompatLevel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

/** Desenha itens e blocos de qualquer mod nas telas do Close Look (quadro, fichas, pastas). */
public interface RenderingAdapter {
    /** Desenha o ícone 16×16 em (x, y); nunca lança exceção para quem chama. */
    void renderIcon(GuiGraphics g, ItemStack stack, int x, int y);

    /** Nível de suporte visual do item. */
    CompatLevel level(ItemStack stack);
}
