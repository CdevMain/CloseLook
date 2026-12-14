package br.com.closelook.network.packets;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** O que o gravador que a pessoa leva está fazendo (0 nada, 1 gravando, 2 tocando, 3 rebobinando) e em que ponto da fita. */
public record S2CRecorderHud(int mode, int headMs, int totalMs) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeByte(mode);
        buf.writeVarInt(headMs);
        buf.writeVarInt(totalMs);
    }

    public static S2CRecorderHud decode(FriendlyByteBuf buf) {
        return new S2CRecorderHud(buf.readByte(), buf.readVarInt(), buf.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.audio.RecorderHud.receive(this));
        ctx.get().setPacketHandled(true);
    }
}
