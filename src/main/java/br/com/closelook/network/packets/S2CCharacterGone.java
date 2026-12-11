package br.com.closelook.network.packets;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** O jogador perdeu o acesso à ficha aberta. */
public record S2CCharacterGone(UUID id) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(id);
    }

    public static S2CCharacterGone decode(FriendlyByteBuf buf) {
        return new S2CCharacterGone(buf.readUUID());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.ClientPacketHandler.characterGone(id));
        ctx.get().setPacketHandled(true);
    }
}
