package br.com.closelook.block;

import br.com.closelook.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Máquina de escrever: guarda a folha colocada no rolo (papel em branco ou o documento já datilografado). */
public class TypewriterBlockEntity extends BlockEntity {
    private ItemStack sheet = ItemStack.EMPTY;

    public TypewriterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TYPEWRITER.get(), pos, state);
    }

    public ItemStack sheet() {
        return sheet;
    }

    public void setSheet(ItemStack s) {
        sheet = s;
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState st = getBlockState();
            boolean paper = !s.isEmpty();
            if (st.getValue(TypewriterBlock.PAPER) != paper) level.setBlock(worldPosition, st.setValue(TypewriterBlock.PAPER, paper), 3);
            level.sendBlockUpdated(worldPosition, st, getBlockState(), 2);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        if (!sheet.isEmpty()) t.put("Sheet", sheet.save(new CompoundTag()));
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        sheet = t.contains("Sheet") ? ItemStack.of(t.getCompound("Sheet")) : ItemStack.EMPTY;
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
