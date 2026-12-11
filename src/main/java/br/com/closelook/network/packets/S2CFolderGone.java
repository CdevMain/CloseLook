package br.com.closelook.network.packets;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** A pasta aberta saiu do alcance ou do acesso do jogador. */
public record S2CFolderGone(UUID id) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(id);
    }

    public static S2CFolderGone decode(FriendlyByteBuf buf) {
        return new S2CFolderGone(buf.readUUID());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.ClientPacketHandler.folderGone(id));
        ctx.get().setPacketHandled(true);
    }
}
