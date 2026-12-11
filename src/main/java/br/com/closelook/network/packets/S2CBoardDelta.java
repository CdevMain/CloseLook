package br.com.closelook.network.packets;

import br.com.closelook.board.BoardDelta;
import br.com.closelook.client.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Mudanças incrementais do quadro, enviadas a todos que estão com ele aberto. {@code actor}: quem alterou. */
public record S2CBoardDelta(UUID investigationId, UUID actor, BoardDelta delta) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(investigationId);
        buf.writeUUID(actor);
        delta.write(buf);
    }

    public static S2CBoardDelta decode(FriendlyByteBuf buf) {
        return new S2CBoardDelta(buf.readUUID(), buf.readUUID(), BoardDelta.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.boardDelta(investigationId, actor, delta));
        ctx.get().setPacketHandled(true);
    }
}
