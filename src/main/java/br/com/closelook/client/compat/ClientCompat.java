package br.com.closelook.client.compat;

import br.com.closelook.CloseLook;
import br.com.closelook.compat.CompatLevel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Renderização protegida. Escolhe o adaptador de bloco (para itens de bloco) ou de item; se o renderizador de
 * outro mod lançar exceção, o item passa a ser desenhado como marcador "?" e o erro é registrado uma vez só,
 * sem derrubar a tela.
 */
public final class ClientCompat implements RenderingAdapter {
    public static final ClientCompat INSTANCE = new ClientCompat();
    private static final List<ItemModelAdapter> ITEMS = new CopyOnWriteArrayList<>(List.of(new DefaultItemModelAdapter()));
    private static final List<BlockModelAdapter> BLOCKS = new CopyOnWriteArrayList<>(List.of(new DefaultBlockModelAdapter()));
    private static final Set<ResourceLocation> BROKEN = ConcurrentHashMap.newKeySet();

    private ClientCompat() {
    }

    /** Adaptadores específicos entram antes dos padrões. */
    public static void registerItem(ItemModelAdapter a) {
        ITEMS.add(0, a);
    }

    public static void registerBlock(BlockModelAdapter a) {
        BLOCKS.add(0, a);
    }

    private static ResourceLocation key(ItemStack stack) {
        ResourceLocation k = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return k == null ? new ResourceLocation("minecraft", "air") : k;
    }

    @Override
    public void renderIcon(GuiGraphics g, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) return;
        ResourceLocation key = key(stack);
        if (!BROKEN.contains(key)) {
            g.pose().pushPose();
            try {
                if (stack.getItem() instanceof BlockItem bi) {
                    BlockState state = bi.getBlock().defaultBlockState();
                    for (BlockModelAdapter a : BLOCKS) if (a.matches(state)) {
                        a.render(g, state, x, y);
                        return;
                    }
                }
                for (ItemModelAdapter a : ITEMS) if (a.matches(stack)) {
                    a.render(g, stack, x, y);
                    return;
                }
                g.renderItem(stack, x, y);
                return;
            } catch (RuntimeException e) {
                BROKEN.add(key);
                CloseLook.LOGGER.warn("Close Look: o modelo de {} falhou ao desenhar; usando marcador", key, e);
            } finally {
                g.pose().popPose();
            }
        }
        g.fill(x + 1, y + 1, x + 15, y + 15, 0xFF5A4A3A);
        g.drawString(net.minecraft.client.Minecraft.getInstance().font, "?", x + 5, y + 4, 0xFFF3EBC8, false);
    }

    @Override
    public CompatLevel level(ItemStack stack) {
        if (stack.isEmpty() || BROKEN.contains(key(stack))) return CompatLevel.UNSUPPORTED;
        try {
            if (stack.getItem() instanceof BlockItem bi) {
                BlockState state = bi.getBlock().defaultBlockState();
                for (BlockModelAdapter a : BLOCKS) if (a.matches(state)) return a.level(state);
            }
            for (ItemModelAdapter a : ITEMS) if (a.matches(stack)) return a.level(stack);
        } catch (RuntimeException e) {
            return CompatLevel.UNSUPPORTED;
        }
        return CompatLevel.GENERIC;
    }
}
