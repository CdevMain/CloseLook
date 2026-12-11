package br.com.closelook.network.packets;

import br.com.closelook.core.WorldDocuments;
import br.com.closelook.network.dto.DocumentView;
import br.com.closelook.network.DocContext;
import br.com.closelook.core.DocumentService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Pedido sobre um papel exposto no mundo (parede ou pilha): ler ou retirar. O servidor revalida alcance e permissão. */
public record C2SWorldDocOp(UUID entity, UUID document, Op op) {
    public enum Op {OPEN, TAKE}

    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(entity);
        buf.writeUUID(document);
        buf.writeEnum(op);
    }

    public static C2SWorldDocOp decode(FriendlyByteBuf buf) {
        return new C2SWorldDocOp(buf.readUUID(), buf.readUUID(), buf.readEnum(Op.class));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null) {
            if (op == Op.TAKE) WorldDocuments.take(p, entity, document);
            else DocumentService.open(p, DocContext.world(entity, document), DocumentView.Mode.OPEN);
        }
        ctx.get().setPacketHandled(true);
    }
}
