package br.com.closelook.block;

import br.com.closelook.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Guarda para onde o assento da cadeira está virado (graus, mesma convenção do yRot do jogador). */
public class SwivelChairBlockEntity extends BlockEntity {
    private float yaw = 180f;

    public SwivelChairBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SWIVEL_CHAIR.get(), pos, state);
    }

    public float yaw() {
        return yaw;
    }

    public void setYaw(float y) {
        y = Mth.wrapDegrees(y);
        if (Math.abs(Mth.wrapDegrees(y - yaw)) < 0.01f) return;
        yaw = y;
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    /** Só no cliente: giro local imediato enquanto o jogador segura Ctrl (o servidor confirma depois). */
    public void setYawClient(float y) {
        yaw = Mth.wrapDegrees(y);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putFloat("Yaw", yaw);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        yaw = tag.getFloat("Yaw");
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag t = new CompoundTag();
        t.putFloat("Yaw", yaw);
        return t;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** O encosto passa do bloco: sem isto a cadeira sumia na beira da tela (ou era desenhada até fora dela). */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition).inflate(0.4, 0, 0.4).expandTowards(0, 1, 0);
    }
}
