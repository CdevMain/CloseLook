package br.com.closelook.network.packets;

import br.com.closelook.core.DocumentService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** O jogador fechou o documento: deixa de receber atualizações dele. */
public record C2SCloseDocument() {
    public void encode(FriendlyByteBuf buf) {
    }

    public static C2SCloseDocument decode(FriendlyByteBuf buf) {
        return new C2SCloseDocument();
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) DocumentService.untrack(player.getUUID());
        ctx.get().setPacketHandled(true);
    }
}
