package br.com.closelook.core;

import br.com.closelook.admin.AdminPermissions;
import br.com.closelook.block.InvestigationBoardBlockEntity;
import br.com.closelook.block.InvestigationDeskBlockEntity;
import br.com.closelook.block.LinkedInvestigationBlockEntity;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.network.AccessContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.InvestigationSummary;
import br.com.closelook.network.dto.BoardView;
import br.com.closelook.network.dto.InvestigationView;
import br.com.closelook.network.packets.S2CBoardSnapshot;
import br.com.closelook.network.dto.MembersView;
import br.com.closelook.network.packets.S2CMembersView;
import br.com.closelook.sharing.Invitation;
import br.com.closelook.network.packets.S2CInvestigationList;
import br.com.closelook.network.packets.S2COpenInvestigation;
import br.com.closelook.sharing.InvestigationMember;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Ponto único de validação de acesso no servidor: identifica a investigação vinculada,
 * consulta o UUID do jogador, participantes e permissões, e só então envia dados ao cliente.
 */
public final class InvestigationAccess {
    public static final double MAX_BLOCK_DISTANCE_SQR = 8 * 8;

    private InvestigationAccess() {
    }

    public static void sendList(ServerPlayer player, AccessContext ctx, boolean linkMode) {
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        UUID id = player.getUUID();
        InvestigationSync.untrack(id);
        storage.player(id).setLastKnownName(player.getGameProfile().getName());
        // Ao vincular um bloco, só aparecem investigações livres ou já vinculadas a blocos do mesmo dono.
        br.com.closelook.block.LinkedInvestigationBlockEntity block = linkMode && ctx.isBlock() ? resolveBlock(player, ctx) : null;
        java.util.function.Predicate<Investigation> visible = inv -> block == null || BlockLinks.linkable(inv, block);
        List<InvestigationSummary> owned = new ArrayList<>();
        for (Investigation inv : storage.ownedBy(id)) if (visible.test(inv)) owned.add(summary(inv, "owner"));
        List<InvestigationSummary> shared = new ArrayList<>();
        for (Investigation inv : storage.sharedWith(id)) {
            if (!visible.test(inv)) continue;
            InvestigationMember m = inv.members().get(id);
            shared.add(summary(inv, m.role().name().toLowerCase()));
        }
        Comparator<InvestigationSummary> byDate = Comparator.comparingLong(InvestigationSummary::modifiedAt).reversed();
        owned.sort(byDate);
        shared.sort(byDate);
        int used = InvestigationManager.ownedCount(storage, id);
        int limit = InvestigationManager.limitFor(storage, id, InvestigationManager.defaultLimit());
        int invites = storage.invitationsFor(id).size();
        NetworkHandler.sendTo(player, new S2CInvestigationList(ctx, linkMode, used, limit, owned, shared, invites));
    }

    private static InvestigationSummary summary(Investigation inv, String role) {
        return new InvestigationSummary(inv.id(), inv.name(), inv.description(), inv.ownerName(), role,
                inv.elements().size(), inv.modifiedAt(), inv.isArchived());
    }

    /** Contexto de bloco inválido (longe, removido) degrada para acesso sem bloco. */
    public static AccessContext effectiveContext(ServerPlayer player, AccessContext ctx) {
        return ctx.isBlock() && resolveBlock(player, ctx) == null ? AccessContext.RECORDER : ctx;
    }

    public static boolean sendView(ServerPlayer player, UUID investigationId, AccessContext ctx) {
        return sendView(player, investigationId, ctx, false);
    }

    /**
     * Envia a visão da investigação se o jogador puder visualizá-la; caso contrário avisa e retorna false.
     * {@code refresh}: atualização vinda de outro jogador; o cliente só aplica se a tela ainda estiver aberta.
     */
    public static boolean sendView(ServerPlayer player, UUID investigationId, AccessContext ctx, boolean refresh) {
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        Investigation inv = storage.get(investigationId);
        if (inv == null || !PermissionManager.has(storage, inv, player, InvestigationPermission.VIEW)) {
            deny(player);
            return false;
        }
        boolean canUnlink = false;
        if (ctx.isBlock()) {
            LinkedInvestigationBlockEntity be = resolveBlock(player, ctx);
            canUnlink = be != null && (be.isBlockOwner(player.getUUID()) || AdminPermissions.isAdmin(player));
        }
        String role = inv.isOwner(player.getUUID()) ? "owner"
                : inv.members().containsKey(player.getUUID()) ? inv.members().get(player.getUUID()).role().name().toLowerCase()
                : "server_admin";
        List<InvestigationView.MemberLine> members = new ArrayList<>();
        members.add(new InvestigationView.MemberLine(inv.owner(), inv.ownerName(), "owner"));
        for (InvestigationMember m : inv.members().values())
            members.add(new InvestigationView.MemberLine(m.playerId(), m.playerName(), m.role().name().toLowerCase()));
        InvestigationView view = new InvestigationView(inv.id(), inv.name(), inv.description(), inv.ownerName(), role,
                inv.createdAt(), inv.modifiedAt(), inv.revision(), inv.isArchived(), inv.isLocked(),
                PermissionManager.effective(storage, inv, player), members, inv.countByType(), inv.recentHistory(Investigation.MAX_HISTORY),
                ctx, canUnlink);
        InvestigationSync.track(player, inv.id(), ctx, InvestigationSync.Kind.OVERVIEW);
        NetworkHandler.sendTo(player, new S2COpenInvestigation(view, refresh));
        return true;
    }

    /** Envia o gerenciamento de participantes (exige VIEW; os controles dependem das permissões). */
    public static boolean sendMembers(ServerPlayer player, UUID investigationId, AccessContext ctx, boolean refresh) {
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        Investigation inv = storage.get(investigationId);
        if (inv == null || !PermissionManager.has(storage, inv, player, InvestigationPermission.VIEW)) {
            deny(player);
            return false;
        }
        SharingManager.Actor actor = SharingManager.Actor.of(storage, player);
        boolean full = PermissionManager.has(storage, inv, player, InvestigationPermission.CHANGE_PERMISSIONS);
        boolean manage = PermissionManager.has(storage, inv, player, InvestigationPermission.MANAGE_MEMBERS);
        boolean canInvite = PermissionManager.has(storage, inv, player, InvestigationPermission.INVITE);
        List<MembersView.Member> members = new ArrayList<>();
        for (InvestigationMember m : inv.members().values())
            members.add(new MembersView.Member(m.playerId(), m.playerName(), m.role(), m.effectivePermissions(),
                    m.joinedAt(), player.server.getPlayerList().getPlayer(m.playerId()) != null));
        members.sort(Comparator.comparing((MembersView.Member m) -> m.role().ordinal())
                .thenComparing(m -> m.name().toLowerCase()));
        List<MembersView.PendingInvite> invites = new ArrayList<>();
        // Convites pendentes só aparecem para quem pode convidar ou gerenciar participantes.
        if (full || manage || canInvite) {
            for (Invitation i : storage.invitationsOf(inv.id())) {
                boolean cancellable = full || manage || (canInvite && i.inviter().equals(player.getUUID()));
                invites.add(new MembersView.PendingInvite(i.id(), i.inviteeName(), i.inviterName(), i.role(),
                        i.permissions(), i.createdAt(), cancellable));
            }
        }
        SharingManager.Rules rules = SharingManager.Rules.fromConfig();
        boolean invitesEnabled = rules.allowSharing() && (rules.allowInvites() || actor.serverAdmin());
        MembersView view = new MembersView(inv.id(), inv.name(), inv.owner(), inv.ownerName(),
                player.server.getPlayerList().getPlayer(inv.owner()) != null,
                PermissionManager.effective(storage, inv, player), invitesEnabled, SharingManager.MAX_PARTICIPANTS,
                members, invites, ctx);
        InvestigationSync.track(player, inv.id(), ctx, InvestigationSync.Kind.MEMBERS);
        NetworkHandler.sendTo(player, new S2CMembersView(view, refresh));
        return true;
    }

    /** Envia o quadro completo (exige VIEW; os controles dependem das permissões). */
    public static boolean sendBoard(ServerPlayer player, UUID investigationId, AccessContext ctx, boolean refresh) {
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        Investigation inv = storage.get(investigationId);
        if (inv == null || !PermissionManager.has(storage, inv, player, InvestigationPermission.VIEW)) {
            deny(player);
            return false;
        }
        BoardView view = new BoardView(inv.id(), inv.name(), PermissionManager.effective(storage, inv, player),
                BoardManager.maxElements(), new ArrayList<>(inv.elements().values()),
                new ArrayList<>(inv.relations().values()), new ArrayList<>(inv.groups().values()), ctx);
        InvestigationSync.track(player, inv.id(), ctx, InvestigationSync.Kind.BOARD);
        NetworkHandler.sendTo(player, new S2CBoardSnapshot(view, refresh));
        return true;
    }

    /** Resolve e valida o bloco de acesso referenciado por um contexto vindo do cliente. */
    public static LinkedInvestigationBlockEntity resolveBlock(ServerPlayer player, AccessContext ctx) {
        if (!ctx.isBlock()) return null;
        if (!player.level().isLoaded(ctx.pos())) return null;
        if (player.distanceToSqr(ctx.pos().getCenter()) > MAX_BLOCK_DISTANCE_SQR) return null;
        BlockEntity be = player.level().getBlockEntity(ctx.pos());
        if (ctx.source() == AccessContext.Source.DESK && be instanceof InvestigationDeskBlockEntity d) return d;
        if (ctx.source() == AccessContext.Source.BOARD && be instanceof InvestigationBoardBlockEntity b) return b;
        return null;
    }

    /** Interação com mesa/quadro já resolvidos no servidor. */
    public static void openFromBlock(ServerPlayer player, LinkedInvestigationBlockEntity be, AccessContext ctx) {
        if (be.blockOwner() == null) be.setBlockOwner(player.getUUID(), player.getGameProfile().getName());
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        UUID linked = be.investigationId();
        if (linked == null || storage.get(linked) == null) {
            if (be.isBlockOwner(player.getUUID()) || AdminPermissions.isAdmin(player)) {
                sendList(player, ctx, true);
            } else {
                player.displayClientMessage(Component.translatable("closelook.message.not_linked", be.blockOwnerName()), true);
            }
            return;
        }
        BlockLinks.ensureRecorded(storage, be, storage.get(linked));
        // O quadro físico abre direto o canvas; mesa e gravador abrem a visão geral.
        if (ctx.source() == AccessContext.Source.BOARD) sendBoard(player, linked, ctx, false);
        else sendView(player, linked, ctx);
    }

    public static void deny(ServerPlayer player) {
        player.displayClientMessage(Component.translatable("closelook.message.access_denied"), true);
    }
}
