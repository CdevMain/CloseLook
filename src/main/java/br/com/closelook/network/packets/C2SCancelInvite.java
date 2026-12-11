package br.com.closelook.network.packets;

import br.com.closelook.core.InvestigationAccess;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.InvestigationSync;
import br.com.closelook.core.SharingManager;
import br.com.closelook.network.AccessContext;
import br.com.closelook.sharing.Invitation;
import br.com.closelook.sharing.SharingResult;
import net.minecraft.network.chat.Component;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Cancela um convite pendente antes de ser respondido. */
public record C2SCancelInvite(UUID invitationId, AccessContext context) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(invitationId);
        context.write(buf);
    }

    public static C2SCancelInvite decode(FriendlyByteBuf buf) {
        return new C2SCancelInvite(buf.readUUID(), AccessContext.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) {
            InvestigationStorage storage = InvestigationStorage.get(player.server);
            Invitation invitation = storage.invitation(invitationId);
            SharingResult r = SharingManager.cancel(storage, invitationId, SharingManager.Actor.of(storage, player));
            player.displayClientMessage(Component.translatable(r.ok() ? "closelook.message.invite_cancelled" : r.translationKey()), true);
            if (r.ok()) {
                InvestigationSync.changed(player.server, invitation.investigationId());
                InvestigationAccess.sendMembers(player, invitation.investigationId(),
                        InvestigationAccess.effectiveContext(player, context), false);
            }
        }
        ctx.get().setPacketHandled(true);
    }
}
