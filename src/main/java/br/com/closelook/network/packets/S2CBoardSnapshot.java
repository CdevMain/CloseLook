package br.com.closelook.network.packets;

import br.com.closelook.client.ClientPacketHandler;
import br.com.closelook.network.dto.BoardView;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Quadro completo. {@code refresh}: ressincronização; só aplica se o quadro já estiver aberto. */
public record S2CBoardSnapshot(BoardView view, boolean refresh) {
    public void encode(FriendlyByteBuf buf) {
        view.write(buf);
        buf.writeBoolean(refresh);
    }

    public static S2CBoardSnapshot decode(FriendlyByteBuf buf) {
        return new S2CBoardSnapshot(BoardView.read(buf), buf.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.openBoard(view, refresh));
        ctx.get().setPacketHandled(true);
    }
}
