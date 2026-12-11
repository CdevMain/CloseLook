package br.com.closelook.network.packets;

import br.com.closelook.client.ClientPacketHandler;
import br.com.closelook.network.dto.ReceivedInvite;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Convites pendentes recebidos pelo jogador. */
public record S2CInviteList(List<ReceivedInvite> invites) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeCollection(invites, (b, i) -> i.write(b));
    }

    public static S2CInviteList decode(FriendlyByteBuf buf) {
        return new S2CInviteList(buf.readList(ReceivedInvite::read));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.openInvites(invites));
        ctx.get().setPacketHandled(true);
    }
}
