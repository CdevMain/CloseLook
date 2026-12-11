package br.com.closelook.network.packets;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Backups disponíveis do jogador (data, investigações e dados incluídos). */
public record S2CBackupList(CompoundTag data) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeNbt(data);
    }

    public static S2CBackupList decode(FriendlyByteBuf buf) {
        CompoundTag t = buf.readAnySizeNbt();
        return new S2CBackupList(t == null ? new CompoundTag() : t);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> br.com.closelook.client.backup.BackupScreen.receive(data)));
        ctx.get().setPacketHandled(true);
    }
}
