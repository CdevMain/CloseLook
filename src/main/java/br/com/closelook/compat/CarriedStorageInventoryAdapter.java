package br.com.closelook.compat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

/**
 * Genérico: itens carregados que expõem um inventário pelo Forge (mochilas e bolsas de outros mods). O
 * conteúdo é só observado.
 */
public final class CarriedStorageInventoryAdapter implements InventoryAdapter {
    @Override
    public String id() {
        return "forge:item_handler";
    }

    @Override
    public CompatLevel level() {
        return CompatLevel.GENERIC;
    }

    @Override
    public void forEach(ServerPlayer player, StackVisitor visitor) {
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            s.getCapability(ForgeCapabilities.ITEM_HANDLER).ifPresent(h -> {
                for (int j = 0; j < h.getSlots(); j++) {
                    ItemStack inner = h.getStackInSlot(j);
                    if (!inner.isEmpty()) visitor.visit(inner.copy(), false);
                }
            });
        }
    }
}
