package br.com.closelook.network.packets;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** O jogador perdeu o acesso ao documento que estava aberto. */
public record S2CDocumentGone(UUID documentId) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(documentId);
    }

    public static S2CDocumentGone decode(FriendlyByteBuf buf) {
        return new S2CDocumentGone(buf.readUUID());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.ClientPacketHandler.documentGone(documentId));
        ctx.get().setPacketHandled(true);
    }
}
