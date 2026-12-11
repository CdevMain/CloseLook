package br.com.closelook.compat;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

import java.util.function.Consumer;

/** Genérico: armazenamentos de outros mods que expõem inventário pela capability do Forge. */
public final class CapabilityStorageAdapter implements ExternalStorageAdapter {
    @Override
    public String id() {
        return "forge:item_handler";
    }

    @Override
    public CompatLevel level() {
        return CompatLevel.GENERIC;
    }

    @Override
    public boolean matches(BlockEntity be) {
        return be.getCapability(ForgeCapabilities.ITEM_HANDLER).isPresent();
    }

    @Override
    public void forEach(BlockEntity be, Consumer<ItemStack> action) {
        be.getCapability(ForgeCapabilities.ITEM_HANDLER).ifPresent(h -> {
            for (int i = 0; i < h.getSlots(); i++) if (!h.getStackInSlot(i).isEmpty()) action.accept(h.getStackInSlot(i));
        });
    }
}
