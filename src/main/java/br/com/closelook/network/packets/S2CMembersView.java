package br.com.closelook.network.packets;

import br.com.closelook.client.ClientPacketHandler;
import br.com.closelook.network.dto.MembersView;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Abre ou atualiza o gerenciamento de participantes. */
public record S2CMembersView(MembersView view, boolean refresh) {
    public void encode(FriendlyByteBuf buf) {
        view.write(buf);
        buf.writeBoolean(refresh);
    }

    public static S2CMembersView decode(FriendlyByteBuf buf) {
        return new S2CMembersView(MembersView.read(buf), buf.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.openMembers(view, refresh));
        ctx.get().setPacketHandled(true);
    }
}
