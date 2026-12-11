package br.com.closelook.entity;

import br.com.closelook.block.SwivelChairBlock;
import br.com.closelook.block.SwivelChairBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Assento invisível da cadeira giratória. O tronco de quem senta acompanha o ângulo da cadeira; a cabeça olha em
 * volta até 100° para cada lado. Some quando ninguém está sentado ou a cadeira sai do lugar.
 */
public class ChairSeatEntity extends Entity {
    public static final float HEAD_LIMIT = 100f;

    public ChairSeatEntity(EntityType<? extends ChairSeatEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public static ChairSeatEntity create(Level level, BlockPos chair, float yaw) {
        ChairSeatEntity e = new ChairSeatEntity(br.com.closelook.registry.ModEntities.CHAIR_SEAT.get(), level);
        e.moveTo(chair.getX() + 0.5, chair.getY() + SwivelChairBlock.SEAT_HEIGHT - 0.2, chair.getZ() + 0.5, yaw, 0);
        return e;
    }

    @Nullable
    public static ChairSeatEntity at(Level level, BlockPos chair) {
        List<ChairSeatEntity> l = level.getEntitiesOfClass(ChairSeatEntity.class, new AABB(chair), e -> !e.isRemoved());
        return l.isEmpty() ? null : l.get(0);
    }

    public BlockPos chairPos() {
        return BlockPos.containing(getX(), getY() + 0.1, getZ());
    }

    @Nullable
    public SwivelChairBlockEntity chair() {
        return level().getBlockEntity(chairPos()) instanceof SwivelChairBlockEntity be ? be : null;
    }

    /** Ângulo atual da cadeira (o do bloco; sem bloco, o próprio). */
    public float chairYaw() {
        SwivelChairBlockEntity be = chair();
        return be == null ? getYRot() : be.yaw();
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (getPassengers().isEmpty() || chair() == null) discard();
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        super.positionRider(passenger, move);
        lockBody(passenger);
    }

    @Override
    public void onPassengerTurned(Entity passenger) {
        lockBody(passenger);
    }

    /** Tronco preso ao encosto; a cabeça gira só até o limite (como no barco). */
    private void lockBody(Entity passenger) {
        float yaw = chairYaw();
        passenger.setYBodyRot(yaw);
        float rel = Mth.wrapDegrees(passenger.getYRot() - yaw);
        float clamped = Mth.clamp(rel, -HEAD_LIMIT, HEAD_LIMIT);
        if (clamped != rel) {
            passenger.yRotO += clamped - rel;
            passenger.setYRot(passenger.getYRot() + clamped - rel);
        }
        passenger.setYHeadRot(passenger.getYRot());
        if (passenger instanceof LivingEntity l) l.yBodyRotO = yaw;
    }

    @Override
    public double getPassengersRidingOffset() {
        return 0.0;
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        BlockPos p = chairPos();
        Vec3 front = Vec3.directionFromRotation(0, chairYaw());
        Vec3 out = new Vec3(p.getX() + 0.5 + front.x * 0.9, p.getY() + 0.1, p.getZ() + 0.5 + front.z * 0.9);
        return level().noCollision(passenger, passenger.getBoundingBox().move(out.subtract(passenger.position())))
                ? out : super.getDismountLocationForPassenger(passenger);
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public boolean shouldBeSaved() {
        return false; // ninguém continua sentado depois de recarregar
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
