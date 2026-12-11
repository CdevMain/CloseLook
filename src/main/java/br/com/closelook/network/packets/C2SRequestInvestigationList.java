package br.com.closelook.network.packets;

import br.com.closelook.block.LinkedInvestigationBlockEntity;
import br.com.closelook.core.InvestigationAccess;
import br.com.closelook.network.AccessContext;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Pede a lista de investigações acessíveis ao jogador. */
public record C2SRequestInvestigationList(AccessContext context) {

    public void encode(FriendlyByteBuf buf) {
        context.write(buf);
    }

    public static C2SRequestInvestigationList decode(FriendlyByteBuf buf) {
        return new C2SRequestInvestigationList(AccessContext.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) {
            AccessContext effective = context;
            if (context.isBlock()) {
                LinkedInvestigationBlockEntity be = InvestigationAccess.resolveBlock(player, context);
                // Contexto de bloco inválido (longe, removido): degrada para acesso sem bloco.
                if (be == null) effective = AccessContext.RECORDER;
            }
            InvestigationAccess.sendList(player, effective, false);
        }
        ctx.get().setPacketHandled(true);
    }
}
