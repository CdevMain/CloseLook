package br.com.closelook.client.compat;

import br.com.closelook.compat.CompatLevel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.block.state.BlockState;

/** Modelo de um bloco (elementos de bloco no quadro). */
public interface BlockModelAdapter {
    String id();

    boolean matches(BlockState state);

    CompatLevel level(BlockState state);

    void render(GuiGraphics g, BlockState state, int x, int y);
}
