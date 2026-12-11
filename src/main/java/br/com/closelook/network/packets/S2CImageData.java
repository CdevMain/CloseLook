package br.com.closelook.network.packets;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Parte de uma imagem. {@code parts == 0} significa recusada ou inexistente. */
public record S2CImageData(String hash, int part, int parts, int width, int height, byte[] data) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(hash, 64);
        buf.writeVarInt(part);
        buf.writeVarInt(parts);
        buf.writeVarInt(width);
        buf.writeVarInt(height);
        buf.writeByteArray(data);
    }

    public static S2CImageData decode(FriendlyByteBuf buf) {
        return new S2CImageData(buf.readUtf(64), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readByteArray());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                br.com.closelook.client.document.ClientImages.receive(hash, part, parts, data));
        ctx.get().setPacketHandled(true);
    }
}
