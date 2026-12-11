package br.com.closelook.network.packets;

import br.com.closelook.entity.ChairSeatEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Jogador sentado girou a cadeira (Ctrl + mouse). Só vale para a cadeira em que ele está sentado. */
public record C2SChairTurn(float yaw) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeFloat(yaw);
    }

    public static C2SChairTurn decode(FriendlyByteBuf buf) {
        return new C2SChairTurn(buf.readFloat());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null && Float.isFinite(yaw) && p.getVehicle() instanceof ChairSeatEntity seat) {
            var chair = seat.chair();
            if (chair != null) chair.setYaw(yaw);
        }
        ctx.get().setPacketHandled(true);
    }
}
