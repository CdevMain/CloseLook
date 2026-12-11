package br.com.closelook.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** Inventário, item no cursor e o conteúdo de caixas (shulker e afins) guardado no NBT. */
public final class VanillaInventoryAdapter implements InventoryAdapter {
    @Override
    public String id() {
        return "minecraft:inventory";
    }

    @Override
    public CompatLevel level() {
        return CompatLevel.NATIVE;
    }

    @Override
    public void forEach(ServerPlayer player, StackVisitor visitor) {
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            visitor.visit(s, true);
            boxContents(s, visitor);
        }
        ItemStack carried = player.containerMenu.getCarried();
        if (!carried.isEmpty()) visitor.visit(carried, true);
    }

    /** Itens dentro de um bloco-item com inventário (BlockEntityTag.Items), só para observação. */
    static void boxContents(ItemStack box, StackVisitor visitor) {
        if (!(box.getItem() instanceof BlockItem)) return;
        CompoundTag be = BlockItem.getBlockEntityData(box);
        if (be == null || !be.contains("Items", Tag.TAG_LIST)) return;
        ListTag items = be.getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            ItemStack inner = ItemStack.of(items.getCompound(i));
            if (!inner.isEmpty()) visitor.visit(inner, false);
        }
    }
}
