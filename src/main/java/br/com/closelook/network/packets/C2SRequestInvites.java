package br.com.closelook.network.packets;

import br.com.closelook.core.SharingService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Pede os convites pendentes do próprio jogador. */
public record C2SRequestInvites() {
    public void encode(FriendlyByteBuf buf) {
    }

    public static C2SRequestInvites decode(FriendlyByteBuf buf) {
        return new C2SRequestInvites();
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) SharingService.sendInviteList(player);
        ctx.get().setPacketHandled(true);
    }
}
