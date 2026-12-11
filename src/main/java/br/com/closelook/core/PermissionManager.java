package br.com.closelook.core;

import br.com.closelook.admin.AdminPermissions;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.server.level.ServerPlayer;

import java.util.EnumSet;
import java.util.UUID;

/**
 * Validação de permissões, sempre executada no servidor.
 * Regras: administração do servidor tem acesso total; investigações bloqueadas e jogadores com
 * edição bloqueada ficam restritos a leitura; caso contrário valem as permissões do vínculo.
 */
public final class PermissionManager {
    private PermissionManager() {
    }

    public static boolean has(InvestigationStorage storage, Investigation inv, ServerPlayer player, InvestigationPermission perm) {
        return has(inv, player.getUUID(), AdminPermissions.isAdmin(player),
                storage.player(player.getUUID()).isEditLocked(), perm);
    }

    public static boolean has(Investigation inv, UUID player, boolean serverAdmin, boolean playerEditLocked,
                              InvestigationPermission perm) {
        if (inv == null) return false;
        if (serverAdmin) return true;
        EnumSet<InvestigationPermission> perms = inv.permissionsOf(player);
        if (!perms.contains(perm)) return false;
        if (perm != InvestigationPermission.VIEW && (inv.isLocked() || inv.isArchived() || playerEditLocked)) return false;
        return true;
    }

    /** Permissões efetivas que o cliente recebe para habilitar/ocultar controles (a validação real é refeita a cada ação). */
    public static EnumSet<InvestigationPermission> effective(InvestigationStorage storage, Investigation inv, ServerPlayer player) {
        EnumSet<InvestigationPermission> out = EnumSet.noneOf(InvestigationPermission.class);
        for (InvestigationPermission p : InvestigationPermission.values())
            if (has(storage, inv, player, p)) out.add(p);
        return out;
    }
}
