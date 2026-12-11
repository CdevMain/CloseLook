package br.com.closelook.core;

import br.com.closelook.config.CloseLookConfig;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.sharing.InvestigationMember;
import br.com.closelook.sharing.InvestigationPermission;
import br.com.closelook.sharing.InvestigationRole;
import br.com.closelook.sharing.Invitation;
import br.com.closelook.sharing.SharingResult;
import net.minecraft.server.level.ServerPlayer;
import br.com.closelook.admin.AdminPermissions;

import java.util.EnumSet;
import java.util.UUID;

/**
 * Regras de compartilhamento executadas no servidor: convites, aceitação, recusa, cancelamento,
 * remoção de participantes, papéis, permissões individuais e transferência de propriedade.
 * Não depende de jogadores online, o que permite testar as regras diretamente.
 */
public final class SharingManager {
    /** Participantes + convites pendentes por investigação. */
    public static final int MAX_PARTICIPANTS = 64;

    private SharingManager() {
    }

    /** Quem executa a operação, com as condições que afetam suas permissões. */
    public record Actor(UUID id, String name, boolean serverAdmin, boolean editLocked) {
        public static Actor of(InvestigationStorage storage, ServerPlayer p) {
            return new Actor(p.getUUID(), p.getGameProfile().getName(), AdminPermissions.isAdmin(p),
                    storage.player(p.getUUID()).isEditLocked());
        }
    }

    /** Configuração do servidor que controla o compartilhamento. */
    public record Rules(boolean allowSharing, boolean allowInvites) {
        public static Rules fromConfig() {
            return new Rules(CloseLookConfig.SERVER.allowSharing.get(), CloseLookConfig.SERVER.allowInvites.get());
        }
    }

    public record InviteOutcome(SharingResult result, Invitation invitation) {
    }

    private static boolean can(Investigation inv, Actor a, InvestigationPermission p) {
        return PermissionManager.has(inv, a.id(), a.serverAdmin(), a.editLocked(), p);
    }

    public static EnumSet<InvestigationPermission> effective(Investigation inv, Actor a) {
        EnumSet<InvestigationPermission> out = EnumSet.noneOf(InvestigationPermission.class);
        for (InvestigationPermission p : InvestigationPermission.values()) if (can(inv, a, p)) out.add(p);
        return out;
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    public static InviteOutcome invite(InvestigationStorage storage, Rules rules, Investigation inv, Actor actor,
                                       UUID target, String targetName, InvestigationRole role,
                                       EnumSet<InvestigationPermission> requested) {
        if (inv == null) return new InviteOutcome(SharingResult.NOT_FOUND, null);
        if (!rules.allowSharing() || (!rules.allowInvites() && !actor.serverAdmin()))
            return new InviteOutcome(SharingResult.DISABLED, null);
        if (!can(inv, actor, InvestigationPermission.INVITE)) return new InviteOutcome(SharingResult.NO_PERMISSION, null);
        if (target == null) return new InviteOutcome(SharingResult.NOT_FOUND, null);
        if (target.equals(actor.id())) return new InviteOutcome(SharingResult.SELF, null);
        if (inv.isOwner(target)) return new InviteOutcome(SharingResult.IS_OWNER, null);
        if (inv.members().containsKey(target)) return new InviteOutcome(SharingResult.ALREADY_MEMBER, null);
        if (storage.invitationsOf(inv.id()).stream().anyMatch(i -> i.invitee().equals(target)))
            return new InviteOutcome(SharingResult.ALREADY_INVITED, null);
        if (inv.members().size() + storage.invitationsOf(inv.id()).size() >= MAX_PARTICIPANTS)
            return new InviteOutcome(SharingResult.MEMBER_LIMIT, null);

        boolean fullControl = can(inv, actor, InvestigationPermission.CHANGE_PERMISSIONS);
        if (role == InvestigationRole.ADMIN && !fullControl) return new InviteOutcome(SharingResult.ROLE_NOT_ALLOWED, null);
        EnumSet<InvestigationPermission> perms = requested == null || requested.isEmpty()
                ? EnumSet.copyOf(role.defaults()) : EnumSet.copyOf(requested);
        if (perms.stream().anyMatch(InvestigationPermission::isOwnerOnly))
            return new InviteOutcome(SharingResult.PERMISSION_NOT_ALLOWED, null);
        // Quem não controla permissões não pode conceder algo que ele mesmo não tem.
        if (!fullControl && !effective(inv, actor).containsAll(perms))
            return new InviteOutcome(SharingResult.PERMISSION_NOT_ALLOWED, null);

        long now = now();
        Invitation invitation = new Invitation(UUID.randomUUID(), inv.id(), actor.id(), actor.name(), target,
                targetName, role, perms, now);
        storage.putInvitation(invitation);
        inv.touch(now, actor.id(), actor.name(), "member_invited", targetName);
        storage.setDirty();
        return new InviteOutcome(SharingResult.OK, invitation);
    }

    public static SharingResult accept(InvestigationStorage storage, Rules rules, UUID invitationId, UUID player, String playerName) {
        Invitation invitation = storage.invitation(invitationId);
        if (invitation == null) return SharingResult.NOT_FOUND;
        if (!invitation.invitee().equals(player)) return SharingResult.NOT_INVITEE;
        Investigation inv = storage.get(invitation.investigationId());
        if (inv == null) {
            storage.removeInvitation(invitationId);
            return SharingResult.NOT_FOUND;
        }
        if (!rules.allowSharing()) return SharingResult.DISABLED;
        if (inv.hasAccess(player)) {
            storage.removeInvitation(invitationId);
            return SharingResult.ALREADY_MEMBER;
        }
        long now = now();
        InvestigationMember member = invitation.toMember(now);
        member.setPlayerName(playerName);
        inv.members().put(player, member);
        storage.removeInvitation(invitationId);
        inv.touch(now, player, playerName, "member_joined", playerName);
        storage.setDirty();
        return SharingResult.OK;
    }

    public static SharingResult decline(InvestigationStorage storage, UUID invitationId, UUID player, String playerName) {
        Invitation invitation = storage.invitation(invitationId);
        if (invitation == null) return SharingResult.NOT_FOUND;
        if (!invitation.invitee().equals(player)) return SharingResult.NOT_INVITEE;
        storage.removeInvitation(invitationId);
        Investigation inv = storage.get(invitation.investigationId());
        if (inv != null) inv.touch(now(), player, playerName, "invite_declined", playerName);
        storage.setDirty();
        return SharingResult.OK;
    }

    /** Cancela um convite pendente: quem convidou, quem gerencia participantes ou quem controla permissões. */
    public static SharingResult cancel(InvestigationStorage storage, UUID invitationId, Actor actor) {
        Invitation invitation = storage.invitation(invitationId);
        if (invitation == null) return SharingResult.NOT_FOUND;
        Investigation inv = storage.get(invitation.investigationId());
        if (inv == null) {
            storage.removeInvitation(invitationId);
            return SharingResult.NOT_FOUND;
        }
        boolean allowed = (invitation.inviter().equals(actor.id()) && can(inv, actor, InvestigationPermission.INVITE))
                || can(inv, actor, InvestigationPermission.MANAGE_MEMBERS)
                || can(inv, actor, InvestigationPermission.CHANGE_PERMISSIONS);
        if (!allowed) return SharingResult.NO_PERMISSION;
        storage.removeInvitation(invitationId);
        inv.touch(now(), actor.id(), actor.name(), "invite_cancelled", invitation.inviteeName());
        storage.setDirty();
        return SharingResult.OK;
    }

    /**
     * Remove um participante (revogação total do acesso). O próprio participante sempre pode sair.
     * Quem controla permissões remove qualquer participante; quem apenas gerencia participantes
     * não remove administradores.
     */
    public static SharingResult removeMember(InvestigationStorage storage, Investigation inv, Actor actor, UUID target) {
        if (inv == null) return SharingResult.NOT_FOUND;
        if (inv.isOwner(target)) return SharingResult.IS_OWNER;
        InvestigationMember m = inv.members().get(target);
        if (m == null) return SharingResult.NOT_MEMBER;
        boolean self = target.equals(actor.id());
        if (!self) {
            boolean full = can(inv, actor, InvestigationPermission.CHANGE_PERMISSIONS);
            boolean manage = can(inv, actor, InvestigationPermission.MANAGE_MEMBERS) && m.role() != InvestigationRole.ADMIN;
            if (!full && !manage) return SharingResult.NO_PERMISSION;
        }
        inv.members().remove(target);
        inv.touch(now(), actor.id(), actor.name(), self ? "member_left" : "member_removed", m.playerName());
        storage.setDirty();
        return SharingResult.OK;
    }

    public static SharingResult setRole(InvestigationStorage storage, Investigation inv, Actor actor, UUID target,
                                        InvestigationRole role) {
        if (inv == null) return SharingResult.NOT_FOUND;
        if (!can(inv, actor, InvestigationPermission.CHANGE_PERMISSIONS)) return SharingResult.NO_PERMISSION;
        if (inv.isOwner(target)) return SharingResult.IS_OWNER;
        InvestigationMember m = inv.members().get(target);
        if (m == null) return SharingResult.NOT_MEMBER;
        if (m.role() == role) return SharingResult.OK;
        m.setRole(role);
        inv.touch(now(), actor.id(), actor.name(), "role_changed", m.playerName());
        storage.setDirty();
        return SharingResult.OK;
    }

    /**
     * Concede ou retira uma permissão específica sem remover o participante. VIEW não pode ser
     * retirada (equivale a remover o participante) e permissões do proprietário não são concedidas.
     */
    public static SharingResult setPermission(InvestigationStorage storage, Investigation inv, Actor actor, UUID target,
                                              InvestigationPermission perm, boolean enabled) {
        if (inv == null) return SharingResult.NOT_FOUND;
        if (!can(inv, actor, InvestigationPermission.CHANGE_PERMISSIONS)) return SharingResult.NO_PERMISSION;
        if (inv.isOwner(target)) return SharingResult.IS_OWNER;
        InvestigationMember m = inv.members().get(target);
        if (m == null) return SharingResult.NOT_MEMBER;
        if (perm == null || perm.isOwnerOnly() || perm == InvestigationPermission.VIEW)
            return SharingResult.PERMISSION_NOT_ALLOWED;
        if (m.effectivePermissions().contains(perm) == enabled) return SharingResult.OK;
        if (enabled) m.grant(perm);
        else m.revoke(perm);
        inv.touch(now(), actor.id(), actor.name(), enabled ? "permission_granted" : "permission_revoked",
                m.playerName() + ": " + perm.name().toLowerCase());
        storage.setDirty();
        return SharingResult.OK;
    }

    /**
     * Transferência explícita de propriedade: exige digitar o nome exato da investigação, o novo
     * proprietário precisa já participar e ter espaço no seu limite. O antigo proprietário passa
     * a Administrador.
     */
    public static SharingResult transferOwnership(InvestigationStorage storage, int defaultLimit, Investigation inv,
                                                  Actor actor, UUID target, String confirmation) {
        if (inv == null) return SharingResult.NOT_FOUND;
        if (!can(inv, actor, InvestigationPermission.TRANSFER_OWNERSHIP)) return SharingResult.NO_PERMISSION;
        if (confirmation == null || !confirmation.trim().equals(inv.name())) return SharingResult.CONFIRMATION_MISMATCH;
        if (inv.isOwner(target)) return SharingResult.IS_OWNER;
        InvestigationMember newOwner = inv.members().get(target);
        if (newOwner == null) return SharingResult.NOT_MEMBER;
        if (InvestigationManager.ownedCount(storage, target) >= InvestigationManager.limitFor(storage, target, defaultLimit))
            return SharingResult.TARGET_LIMIT_REACHED;
        long now = now();
        UUID oldOwner = inv.owner();
        String oldOwnerName = inv.ownerName();
        inv.members().remove(target);
        inv.members().put(oldOwner, new InvestigationMember(oldOwner, oldOwnerName, InvestigationRole.ADMIN, now, target));
        inv.setOwner(target, newOwner.playerName());
        inv.touch(now, actor.id(), actor.name(), "ownership_transferred", newOwner.playerName());
        storage.setDirty();
        return SharingResult.OK;
    }

    /** Atualiza o nome exibido de um jogador em todas as investigações em que aparece. */
    public static void refreshPlayerName(InvestigationStorage storage, UUID player, String name) {
        boolean changed = false;
        for (Investigation inv : storage.all()) {
            if (inv.isOwner(player) && !name.equals(inv.ownerName())) {
                inv.setOwner(player, name);
                changed = true;
            }
            InvestigationMember m = inv.members().get(player);
            if (m != null && !name.equals(m.playerName())) {
                m.setPlayerName(name);
                changed = true;
            }
        }
        if (!name.equals(storage.player(player).lastKnownName())) {
            storage.player(player).setLastKnownName(name);
            changed = true;
        }
        if (changed) storage.setDirty();
    }
}
