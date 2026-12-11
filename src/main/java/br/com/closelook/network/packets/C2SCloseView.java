package br.com.closelook.network.packets;

import br.com.closelook.core.InvestigationSync;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** O jogador fechou a tela da investigação: deixa de receber atualizações dela. */
public record C2SCloseView() {
    public void encode(FriendlyByteBuf buf) {
    }

    public static C2SCloseView decode(FriendlyByteBuf buf) {
        return new C2SCloseView();
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) InvestigationSync.untrack(player.getUUID());
        ctx.get().setPacketHandled(true);
    }
}
