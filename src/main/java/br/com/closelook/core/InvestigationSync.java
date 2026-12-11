package br.com.closelook.core;

import br.com.closelook.board.BoardDelta;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.network.AccessContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.S2CAccessRevoked;
import br.com.closelook.network.packets.S2CBoardDelta;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Sincronização multiplayer: registra quais jogadores estão com uma investigação aberta e, a cada
 * alteração, reenvia os dados atualizados a eles. Quem perdeu o acesso tem a tela fechada.
 * Apenas memória do servidor; nada aqui é persistido.
 */
public final class InvestigationSync {
    public enum Kind {OVERVIEW, MEMBERS, BOARD}

    private record Viewing(UUID investigationId, AccessContext context, Kind kind) {
    }

    private static final Map<UUID, Viewing> VIEWERS = new HashMap<>();

    private InvestigationSync() {
    }

    public static void track(ServerPlayer player, UUID investigationId, AccessContext ctx, Kind kind) {
        VIEWERS.put(player.getUUID(), new Viewing(investigationId, ctx, kind));
    }

    public static void untrack(UUID player) {
        VIEWERS.remove(player);
    }

    public static void clear() {
        VIEWERS.clear();
    }

    public static boolean isViewing(UUID player, UUID investigationId) {
        Viewing v = VIEWERS.get(player);
        return v != null && v.investigationId().equals(investigationId);
    }

    /** Reenvia a investigação a todos que a estão vendo; fecha a tela de quem não tem mais VIEW. */
    public static void changed(MinecraftServer server, UUID investigationId) {
        InvestigationStorage storage = InvestigationStorage.get(server);
        Investigation inv = storage.get(investigationId);
        List<Map.Entry<UUID, Viewing>> entries = new ArrayList<>(VIEWERS.entrySet());
        for (Map.Entry<UUID, Viewing> e : entries) {
            Viewing v = e.getValue();
            if (!v.investigationId().equals(investigationId)) continue;
            ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
            if (player == null) {
                VIEWERS.remove(e.getKey());
                continue;
            }
            if (inv == null || !PermissionManager.has(storage, inv, player, InvestigationPermission.VIEW)) {
                VIEWERS.remove(e.getKey());
                NetworkHandler.sendTo(player, new S2CAccessRevoked(investigationId, inv == null ? "" : inv.name()));
                continue;
            }
            switch (v.kind()) {
                case MEMBERS -> InvestigationAccess.sendMembers(player, investigationId, v.context(), true);
                case BOARD -> InvestigationAccess.sendBoard(player, investigationId, v.context(), true);
                default -> InvestigationAccess.sendView(player, investigationId, v.context(), true);
            }
        }
    }

    /**
     * Mudança no quadro: quem está com o quadro aberto recebe só o delta; quem está na visão geral
     * recebe a visão atualizada (contagens e histórico).
     */
    public static void boardChanged(MinecraftServer server, UUID investigationId, BoardDelta delta, UUID actor) {
        InvestigationStorage storage = InvestigationStorage.get(server);
        Investigation inv = storage.get(investigationId);
        if (inv == null) {
            changed(server, investigationId);
            return;
        }
        S2CBoardDelta packet = new S2CBoardDelta(investigationId, actor, delta);
        for (Map.Entry<UUID, Viewing> e : new ArrayList<>(VIEWERS.entrySet())) {
            Viewing v = e.getValue();
            if (!v.investigationId().equals(investigationId)) continue;
            ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
            if (player == null) {
                VIEWERS.remove(e.getKey());
                continue;
            }
            if (!PermissionManager.has(storage, inv, player, InvestigationPermission.VIEW)) {
                VIEWERS.remove(e.getKey());
                NetworkHandler.sendTo(player, new S2CAccessRevoked(investigationId, inv.name()));
                continue;
            }
            if (v.kind() == Kind.BOARD) NetworkHandler.sendTo(player, packet);
            else if (v.kind() == Kind.OVERVIEW) InvestigationAccess.sendView(player, investigationId, v.context(), true);
        }
    }
}
