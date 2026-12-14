package br.com.closelook.network.packets;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Som do ambiente guardado numa fita, saindo do aparelho ({@code holder}: a pessoa que o leva, ou -1). Volume 0 para aquele som; sem nome, para todos. */
public record S2CTapeSound(BlockPos pos, int holder, String sound, float volume, float pitch) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(holder);
        buf.writeUtf(sound, 256);
        buf.writeFloat(volume);
        buf.writeFloat(pitch);
    }

    public static S2CTapeSound decode(FriendlyByteBuf buf) {
        return new S2CTapeSound(buf.readBlockPos(), buf.readVarInt(), buf.readUtf(256), buf.readFloat(), buf.readFloat());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.audio.TapeSoundPlayer.receive(this));
        ctx.get().setPacketHandled(true);
    }
}
