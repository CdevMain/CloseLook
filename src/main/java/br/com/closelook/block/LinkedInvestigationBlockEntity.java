package br.com.closelook.block;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/**
 * Bloco de acesso vinculado a uma investigação (mesa, quadro). Guarda apenas o proprietário do
 * bloco e a referência (UUID) da investigação: os dados ficam no {@code InvestigationStorage},
 * então quebrar o bloco nunca apaga a investigação. O UUID não é sincronizado ao cliente.
 */
public abstract class LinkedInvestigationBlockEntity extends BlockEntity {
    private UUID blockOwner;
    private String blockOwnerName = "";
    private UUID investigationId;

    protected LinkedInvestigationBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public UUID blockOwner() { return blockOwner; }
    public String blockOwnerName() { return blockOwnerName; }
    public UUID investigationId() { return investigationId; }

    public boolean isBlockOwner(UUID player) {
        return blockOwner != null && blockOwner.equals(player);
    }

    public void setBlockOwner(UUID owner, String name) {
        this.blockOwner = owner;
        this.blockOwnerName = name == null ? "" : name;
        setChanged();
    }

    public void setInvestigationId(UUID id) {
        this.investigationId = id;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (blockOwner != null) tag.putUUID("blockOwner", blockOwner);
        tag.putString("blockOwnerName", blockOwnerName);
        if (investigationId != null) tag.putUUID("investigation", investigationId);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        blockOwner = tag.hasUUID("blockOwner") ? tag.getUUID("blockOwner") : null;
        blockOwnerName = tag.getString("blockOwnerName");
        investigationId = tag.hasUUID("investigation") ? tag.getUUID("investigation") : null;
    }
}
