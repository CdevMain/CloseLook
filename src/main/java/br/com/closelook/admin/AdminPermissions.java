package br.com.closelook.admin;

import br.com.closelook.config.CloseLookConfig;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/** Define quem é administrador (DM) do Close Look no servidor. */
public final class AdminPermissions {
    private AdminPermissions() {
    }

    public static boolean isAdmin(ServerPlayer player) {
        if (player == null) return false;
        if (isListed(player.getUUID())) return true;
        return player.hasPermissions(CloseLookConfig.SERVER.adminPermissionLevel.get());
    }

    public static boolean isAdmin(CommandSourceStack source) {
        ServerPlayer p = source.getPlayer();
        if (p != null) return isAdmin(p);
        return source.hasPermission(CloseLookConfig.SERVER.adminPermissionLevel.get());
    }

    private static boolean isListed(UUID id) {
        String s = id.toString();
        for (String entry : CloseLookConfig.SERVER.adminPlayers.get()) if (s.equalsIgnoreCase(entry.trim())) return true;
        return false;
    }
}
