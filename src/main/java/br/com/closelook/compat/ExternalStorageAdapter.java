package br.com.closelook.compat;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.function.Consumer;

/** Blocos que guardam itens: baús comuns e armazenamentos de outros mods. */
public interface ExternalStorageAdapter {
    String id();

    CompatLevel level();

    boolean matches(BlockEntity blockEntity);

    void forEach(BlockEntity blockEntity, Consumer<ItemStack> action);
}
