package br.com.closelook.client.compat;

import br.com.closelook.compat.CompatLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Blocos: usa o modelo do item do bloco; se o bloco não tiver item com modelo, cai no modelo do próprio
 * bloco. Blocos invisíveis ou sem modelo são "não suportados" e ganham um marcador.
 */
public final class DefaultBlockModelAdapter implements BlockModelAdapter {
    @Override
    public String id() {
        return "minecraft:block_model";
    }

    @Override
    public boolean matches(BlockState state) {
        return true;
    }

    @Override
    public CompatLevel level(BlockState state) {
        var key = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (key == null || state.getRenderShape() == RenderShape.INVISIBLE) return CompatLevel.UNSUPPORTED;
        ItemStack item = new ItemStack(state.getBlock());
        if (!item.isEmpty()) {
            CompatLevel l = BakedModels.level(Minecraft.getInstance().getItemRenderer().getModel(item, null, null, 0), key);
            if (l != CompatLevel.UNSUPPORTED) return l;
        }
        return BakedModels.level(Minecraft.getInstance().getBlockRenderer().getBlockModel(state), key);
    }

    @Override
    public void render(GuiGraphics g, BlockState state, int x, int y) {
        g.renderItem(new ItemStack(state.getBlock()), x, y);
    }
}
