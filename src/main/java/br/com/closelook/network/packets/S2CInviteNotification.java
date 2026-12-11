package br.com.closelook.network.packets;

import br.com.closelook.client.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Notificação na tela de um convite recebido. */
public record S2CInviteNotification(String investigationName, String inviterName) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(investigationName);
        buf.writeUtf(inviterName);
    }

    public static S2CInviteNotification decode(FriendlyByteBuf buf) {
        return new S2CInviteNotification(buf.readUtf(), buf.readUtf());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.inviteToast(investigationName, inviterName));
        ctx.get().setPacketHandled(true);
    }
}
