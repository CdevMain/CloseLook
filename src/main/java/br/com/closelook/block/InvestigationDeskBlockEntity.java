package br.com.closelook.block;

import br.com.closelook.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Block entity da metade principal da mesa de investigação. Além do vínculo com a investigação, guarda as
 * duas gavetas do gaveteiro ({@value #DRAWER_SLOTS} espaços, 9 por gaveta).
 */
public class InvestigationDeskBlockEntity extends LinkedInvestigationBlockEntity {
    public static final int DRAWER_SLOTS = 18;
    private final SimpleContainer drawers = new SimpleContainer(DRAWER_SLOTS) {
        @Override
        public boolean stillValid(Player player) {
            return !isRemoved() && Container.stillValidBlockEntity(InvestigationDeskBlockEntity.this, player);
        }
    };

    public InvestigationDeskBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.INVESTIGATION_DESK.get(), pos, state);
        drawers.addListener(c -> setChanged());
    }

    public SimpleContainer drawers() {
        return drawers;
    }

    public void openDrawers(Player player) {
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new ChestMenu(MenuType.GENERIC_9x2, id, inv, drawers, 2),
                Component.translatable("closelook.container.desk_drawers")));
    }

    public void dropDrawers() {
        if (level != null) Containers.dropContents(level, worldPosition, drawers);
        drawers.clearContent();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        // Guarda o número de cada espaço (SimpleContainer.createTag perde a posição dos itens).
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < drawers.getContainerSize(); i++) {
            var st = drawers.getItem(i);
            if (st.isEmpty()) continue;
            CompoundTag t = st.save(new CompoundTag());
            t.putByte("Slot", (byte) i);
            list.add(t);
        }
        tag.put("drawers", list);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        drawers.clearContent();
        for (net.minecraft.nbt.Tag raw : tag.getList("drawers", 10)) {
            CompoundTag t = (CompoundTag) raw;
            int slot = t.getByte("Slot") & 0xFF;
            if (slot < drawers.getContainerSize()) drawers.setItem(slot, net.minecraft.world.item.ItemStack.of(t));
        }
    }
}
