package br.com.closelook.network.packets;

import br.com.closelook.core.ExternalService;
import br.com.closelook.network.AccessContext;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Pedido para anexar, transferir ou copiar um livro/fotografia de outro mod que está no slot
 * informado. O servidor reconhece o item pelos adaptadores e valida permissões e limites.
 */
public record C2SAttachExternal(UUID investigationId, AccessContext access, float x, float y, int slot,
                                ExternalService.Action action) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(investigationId != null);
        if (investigationId != null) buf.writeUUID(investigationId);
        access.write(buf);
        buf.writeFloat(x);
        buf.writeFloat(y);
        buf.writeVarInt(slot);
        buf.writeEnum(action);
    }

    public static C2SAttachExternal decode(FriendlyByteBuf buf) {
        UUID inv = buf.readBoolean() ? buf.readUUID() : null;
        return new C2SAttachExternal(inv, AccessContext.read(buf), buf.readFloat(), buf.readFloat(), buf.readVarInt(),
                buf.readEnum(ExternalService.Action.class));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        var player = ctx.get().getSender();
        if (player != null) ExternalService.handle(player, investigationId, access, x, y, slot, action);
        ctx.get().setPacketHandled(true);
    }
}
