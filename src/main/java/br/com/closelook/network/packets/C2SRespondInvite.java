package br.com.closelook.network.packets;

import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.InvestigationSync;
import br.com.closelook.core.SharingManager;
import br.com.closelook.core.SharingService;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.sharing.Invitation;
import br.com.closelook.sharing.SharingResult;
import net.minecraft.network.chat.Component;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Resposta do convidado: aceitar ou recusar. Só o próprio convidado pode responder. */
public record C2SRespondInvite(UUID invitationId, boolean accept) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(invitationId);
        buf.writeBoolean(accept);
    }

    public static C2SRespondInvite decode(FriendlyByteBuf buf) {
        return new C2SRespondInvite(buf.readUUID(), buf.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) process(player);
        ctx.get().setPacketHandled(true);
    }

    private void process(ServerPlayer player) {
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        Invitation invitation = storage.invitation(invitationId);
        Investigation inv = invitation == null ? null : storage.get(invitation.investigationId());
        String name = player.getGameProfile().getName();
        SharingResult result = accept
                ? SharingManager.accept(storage, SharingManager.Rules.fromConfig(), invitationId, player.getUUID(), name)
                : SharingManager.decline(storage, invitationId, player.getUUID(), name);
        if (result.ok() && inv != null) {
            player.displayClientMessage(Component.translatable(accept ? "closelook.message.invite_accepted"
                    : "closelook.message.invite_declined", inv.name()), true);
            SharingService.message(player.server, invitation.inviter(), Component.translatable(accept
                    ? "closelook.message.invite_accepted_by" : "closelook.message.invite_declined_by", name, inv.name()));
            InvestigationSync.changed(player.server, inv.id());
        } else {
            player.displayClientMessage(Component.translatable(result.translationKey()), true);
        }
        SharingService.sendInviteList(player);
    }
}
