package br.com.closelook.compat;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.function.Consumer;

/** Baús, barris, funis e qualquer bloco que implemente {@link Container}. */
public final class VanillaStorageAdapter implements ExternalStorageAdapter {
    @Override
    public String id() {
        return "minecraft:container";
    }

    @Override
    public CompatLevel level() {
        return CompatLevel.NATIVE;
    }

    @Override
    public boolean matches(BlockEntity be) {
        return be instanceof Container;
    }

    @Override
    public void forEach(BlockEntity be, Consumer<ItemStack> action) {
        Container c = (Container) be;
        for (int i = 0; i < c.getContainerSize(); i++) if (!c.getItem(i).isEmpty()) action.accept(c.getItem(i));
    }
}
