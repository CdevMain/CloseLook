package br.com.closelook.network.packets;

import br.com.closelook.core.InvestigationAccess;
import br.com.closelook.network.AccessContext;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Pede o quadro investigativo de uma investigação (o servidor exige VIEW). */
public record C2SOpenBoard(UUID investigationId, AccessContext context) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(investigationId);
        context.write(buf);
    }

    public static C2SOpenBoard decode(FriendlyByteBuf buf) {
        return new C2SOpenBoard(buf.readUUID(), AccessContext.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null)
            InvestigationAccess.sendBoard(player, investigationId, InvestigationAccess.effectiveContext(player, context), false);
        ctx.get().setPacketHandled(true);
    }
}
