package br.com.closelook.network.packets;

import br.com.closelook.core.ImageTransfer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Parte de um PNG enviado pelo jogador (ver {@link ImageTransfer}). */
public record C2SImageUpload(int uploadId, int part, int parts, int totalBytes, byte[] data) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(uploadId);
        buf.writeVarInt(part);
        buf.writeVarInt(parts);
        buf.writeVarInt(totalBytes);
        buf.writeByteArray(data);
    }

    public static C2SImageUpload decode(FriendlyByteBuf buf) {
        return new C2SImageUpload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readByteArray(ImageTransfer.UPLOAD_CHUNK));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) ImageTransfer.receive(player, uploadId, part, parts, totalBytes, data);
        ctx.get().setPacketHandled(true);
    }
}
