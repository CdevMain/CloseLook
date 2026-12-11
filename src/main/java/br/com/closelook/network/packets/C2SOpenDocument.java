package br.com.closelook.network.packets;

import br.com.closelook.core.DocumentService;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.dto.DocumentView;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Pede um documento: para abrir a tela ou só para a miniatura do quadro ({@code preview}). */
public record C2SOpenDocument(DocContext context, boolean preview) {
    public void encode(FriendlyByteBuf buf) {
        context.write(buf);
        buf.writeBoolean(preview);
    }

    public static C2SOpenDocument decode(FriendlyByteBuf buf) {
        return new C2SOpenDocument(DocContext.read(buf), buf.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null)
            DocumentService.open(player, context, preview ? DocumentView.Mode.PREVIEW : DocumentView.Mode.OPEN);
        ctx.get().setPacketHandled(true);
    }
}
