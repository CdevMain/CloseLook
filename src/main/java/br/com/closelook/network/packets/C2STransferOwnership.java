package br.com.closelook.network.packets;

import br.com.closelook.core.InvestigationManager;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.InvestigationSync;
import br.com.closelook.core.SharingManager;
import br.com.closelook.core.SharingService;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.network.AccessContext;
import net.minecraft.network.chat.Component;
import br.com.closelook.sharing.SharingResult;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Transferência explícita de propriedade; {@code confirmation} precisa ser o nome exato da investigação. */
public record C2STransferOwnership(UUID investigationId, UUID target, String confirmation, AccessContext context) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(investigationId);
        buf.writeUUID(target);
        buf.writeUtf(confirmation, Investigation.MAX_NAME * 4);
        context.write(buf);
    }

    public static C2STransferOwnership decode(FriendlyByteBuf buf) {
        return new C2STransferOwnership(buf.readUUID(), buf.readUUID(), buf.readUtf(Investigation.MAX_NAME * 4),
                AccessContext.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) {
            InvestigationStorage storage = InvestigationStorage.get(player.server);
            Investigation inv = storage.get(investigationId);
            SharingResult r = SharingManager.transferOwnership(storage, InvestigationManager.defaultLimit(), inv,
                    SharingManager.Actor.of(storage, player), target, confirmation);
            if (r.ok()) {
                player.displayClientMessage(Component.translatable("closelook.message.ownership_transferred",
                        inv.ownerName(), inv.name()), true);
                SharingService.message(player.server, target, Component.translatable("closelook.message.you_are_owner", inv.name()));
                InvestigationSync.changed(player.server, inv.id());
            } else {
                player.displayClientMessage(Component.translatable(r.translationKey()), true);
            }
        }
        ctx.get().setPacketHandled(true);
    }
}
