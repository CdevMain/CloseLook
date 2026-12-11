package br.com.closelook.network.packets;

import br.com.closelook.core.InvestigationAccess;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.InvestigationSync;
import br.com.closelook.core.SharingManager;
import br.com.closelook.core.SharingService;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.network.AccessContext;
import br.com.closelook.sharing.InvestigationPermission;
import br.com.closelook.sharing.InvestigationRole;
import br.com.closelook.sharing.SharingResult;
import net.minecraft.network.chat.Component;
import java.util.EnumSet;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Envia um convite com papel e permissões iniciais. Todas as regras são revalidadas no servidor. */
public record C2SInvitePlayer(UUID investigationId, UUID target, InvestigationRole role,
                              EnumSet<InvestigationPermission> permissions, AccessContext context) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(investigationId);
        buf.writeUUID(target);
        buf.writeEnum(role);
        buf.writeEnumSet(permissions, InvestigationPermission.class);
        context.write(buf);
    }

    public static C2SInvitePlayer decode(FriendlyByteBuf buf) {
        return new C2SInvitePlayer(buf.readUUID(), buf.readUUID(), buf.readEnum(InvestigationRole.class),
                buf.readEnumSet(InvestigationPermission.class), AccessContext.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) process(player);
        ctx.get().setPacketHandled(true);
    }

    private void process(ServerPlayer player) {
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        Investigation inv = storage.get(investigationId);
        String targetName = SharingService.resolveName(player.server, target);
        SharingManager.InviteOutcome out = targetName == null
                ? new SharingManager.InviteOutcome(SharingResult.NOT_FOUND, null)
                : SharingManager.invite(storage, SharingManager.Rules.fromConfig(), inv, SharingManager.Actor.of(storage, player),
                target, targetName, role, permissions);
        if (!out.result().ok()) {
            player.displayClientMessage(Component.translatable(out.result().translationKey()), true);
            return;
        }
        player.displayClientMessage(Component.translatable("closelook.message.invite_sent", targetName), true);
        SharingService.notifyInvited(player.server, out.invitation(), inv.name());
        InvestigationSync.changed(player.server, inv.id());
        InvestigationAccess.sendMembers(player, inv.id(), InvestigationAccess.effectiveContext(player, context), false);
    }
}
