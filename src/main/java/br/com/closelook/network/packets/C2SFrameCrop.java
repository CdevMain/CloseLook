package br.com.closelook.network.packets;

import br.com.closelook.core.WorldDocuments;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.UUID;
import java.util.function.Supplier;

/** Recorte escolhido para a foto de uma moldura ({@code crop} nulo = voltar ao centralizado). */
public record C2SFrameCrop(UUID frame, UUID document, @Nullable float[] crop) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(frame);
        buf.writeUUID(document);
        buf.writeBoolean(crop != null);
        if (crop != null) for (float f : crop) buf.writeFloat(f);
    }

    public static C2SFrameCrop decode(FriendlyByteBuf buf) {
        UUID f = buf.readUUID(), d = buf.readUUID();
        float[] c = null;
        if (buf.readBoolean()) c = new float[]{buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()};
        return new C2SFrameCrop(f, d, c);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null) WorldDocuments.setFrameCrop(p, frame, document, crop);
        ctx.get().setPacketHandled(true);
    }
}
