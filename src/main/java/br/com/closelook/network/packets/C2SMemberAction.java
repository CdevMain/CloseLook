package br.com.closelook.network.packets;

import br.com.closelook.core.InvestigationAccess;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.InvestigationSync;
import br.com.closelook.core.SharingManager;
import br.com.closelook.core.SharingService;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.network.AccessContext;
import br.com.closelook.sharing.InvestigationMember;
import br.com.closelook.sharing.InvestigationPermission;
import br.com.closelook.sharing.InvestigationRole;
import br.com.closelook.sharing.SharingResult;
import net.minecraft.network.chat.Component;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Ação sobre um participante: remover (revogar acesso), sair, trocar papel, conceder ou retirar
 * uma permissão específica. {@code argument} é o nome do papel ou da permissão.
 */
public record C2SMemberAction(UUID investigationId, UUID target, Action action, String argument, AccessContext context) {
    public enum Action {REMOVE, SET_ROLE, GRANT, REVOKE}

    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(investigationId);
        buf.writeUUID(target);
        buf.writeEnum(action);
        buf.writeUtf(argument, 32);
        context.write(buf);
    }

    public static C2SMemberAction decode(FriendlyByteBuf buf) {
        return new C2SMemberAction(buf.readUUID(), buf.readUUID(), buf.readEnum(Action.class), buf.readUtf(32),
                AccessContext.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) process(player);
        ctx.get().setPacketHandled(true);
    }

    private void process(ServerPlayer player) {
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        Investigation inv = storage.get(investigationId);
        SharingManager.Actor actor = SharingManager.Actor.of(storage, player);
        InvestigationMember before = inv == null ? null : inv.members().get(target);
        SharingResult r = switch (action) {
            case REMOVE -> SharingManager.removeMember(storage, inv, actor, target);
            case SET_ROLE -> SharingManager.setRole(storage, inv, actor, target, InvestigationRole.byName(argument));
            case GRANT, REVOKE -> SharingManager.setPermission(storage, inv, actor, target,
                    InvestigationPermission.byName(argument), action == Action.GRANT);
        };
        if (!r.ok()) {
            player.displayClientMessage(Component.translatable(r.translationKey()), true);
            return;
        }
        boolean self = target.equals(player.getUUID());
        if (action == Action.REMOVE) {
            player.displayClientMessage(Component.translatable(self ? "closelook.message.left" : "closelook.message.member_removed",
                    before == null ? "" : before.playerName(), inv.name()), true);
            if (!self) SharingService.message(player.server, target,
                    Component.translatable("closelook.message.access_revoked", inv.name()));
        } else {
            player.displayClientMessage(Component.translatable("closelook.message.permissions_updated"), true);
            if (!self) SharingService.message(player.server, target,
                    Component.translatable("closelook.message.your_permissions_changed", inv.name()));
        }
        InvestigationSync.changed(player.server, inv.id());
        if (self && action == Action.REMOVE) InvestigationAccess.sendList(player, InvestigationAccess.effectiveContext(player, context), false);
    }
}
