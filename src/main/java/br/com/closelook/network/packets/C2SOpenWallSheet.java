package br.com.closelook.network.packets;

import br.com.closelook.core.WorldDocuments;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Abre o papel da parede que estava sob o contorno. O servidor confere alcance e se o papel está mesmo ali. */
public record C2SOpenWallSheet(UUID entity, UUID document) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(entity);
        buf.writeUUID(document);
    }

    public static C2SOpenWallSheet decode(FriendlyByteBuf buf) {
        return new C2SOpenWallSheet(buf.readUUID(), buf.readUUID());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null) WorldDocuments.openSheet(p, entity, document);
        ctx.get().setPacketHandled(true);
    }
}
