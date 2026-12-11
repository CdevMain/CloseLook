package br.com.closelook.network.packets;

import br.com.closelook.client.ClientPacketHandler;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** O jogador perdeu o acesso a uma investigação que estava aberta: o cliente fecha a tela. */
public record S2CAccessRevoked(UUID investigationId, String investigationName) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(investigationId);
        buf.writeUtf(investigationName);
    }

    public static S2CAccessRevoked decode(FriendlyByteBuf buf) {
        return new S2CAccessRevoked(buf.readUUID(), buf.readUtf());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.accessRevoked(investigationId, investigationName));
        ctx.get().setPacketHandled(true);
    }
}
