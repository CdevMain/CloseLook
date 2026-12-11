package br.com.closelook.network.packets;

import br.com.closelook.core.ImageTransfer;
import br.com.closelook.network.DocContext;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Pede uma imagem pelo hash, informando o documento por onde ela é vista (pode ser nulo para as próprias imagens). */
public record C2SRequestImage(String hash, DocContext context) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(hash, 64);
        buf.writeBoolean(context != null);
        if (context != null) context.write(buf);
    }

    public static C2SRequestImage decode(FriendlyByteBuf buf) {
        return new C2SRequestImage(buf.readUtf(64), buf.readBoolean() ? DocContext.read(buf) : null);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) ImageTransfer.request(player, hash, context);
        ctx.get().setPacketHandled(true);
    }
}
