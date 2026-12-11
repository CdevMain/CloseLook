package br.com.closelook.network.packets;

import br.com.closelook.core.InvestigationAccess;
import br.com.closelook.network.AccessContext;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Pede para abrir uma investigação. Conhecer o UUID não basta: o servidor exige VIEW.
 */
public record C2SOpenInvestigation(UUID investigationId, AccessContext context) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(investigationId);
        context.write(buf);
    }

    public static C2SOpenInvestigation decode(FriendlyByteBuf buf) {
        return new C2SOpenInvestigation(buf.readUUID(), AccessContext.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) {
            AccessContext effective = context.isBlock() && InvestigationAccess.resolveBlock(player, context) == null
                    ? AccessContext.RECORDER : context;
            InvestigationAccess.sendView(player, investigationId, effective);
        }
        ctx.get().setPacketHandled(true);
    }
}
