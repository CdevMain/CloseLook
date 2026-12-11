package br.com.closelook.core;

import br.com.closelook.investigation.Investigation;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.PlayerMatch;
import br.com.closelook.network.dto.ReceivedInvite;
import br.com.closelook.network.packets.S2CInviteList;
import br.com.closelook.network.packets.S2CInviteNotification;
import br.com.closelook.sharing.Invitation;
import com.mojang.authlib.GameProfile;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Parte do compartilhamento que fala com jogadores: notificações, lista de convites e pesquisa de nomes. */
public final class SharingService {
    public static final int MAX_SEARCH_RESULTS = 8;
    public static final String INVITES_COMMAND = "/closelook invites";

    private SharingService() {
    }

    public static void sendInviteList(ServerPlayer player) {
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        List<ReceivedInvite> out = new ArrayList<>();
        for (Invitation i : storage.invitationsFor(player.getUUID())) {
            Investigation inv = storage.get(i.investigationId());
            if (inv == null) continue;
            out.add(new ReceivedInvite(i.id(), inv.name(), inv.ownerName(), i.inviterName(), i.role(), i.permissions(),
                    i.createdAt()));
        }
        out.sort(Comparator.comparingLong(ReceivedInvite::createdAt).reversed());
        NetworkHandler.sendTo(player, new S2CInviteList(out));
    }

    private static MutableComponent openInvitesLink() {
        return Component.translatable("closelook.message.invites_open").withStyle(s -> s
                .withColor(ChatFormatting.GOLD).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, INVITES_COMMAND))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(INVITES_COMMAND))));
    }

    /** Avisa o convidado, se estiver online: notificação na tela e mensagem com atalho para os convites. */
    public static void notifyInvited(MinecraftServer server, Invitation invitation, String investigationName) {
        ServerPlayer target = server.getPlayerList().getPlayer(invitation.invitee());
        if (target == null) return;
        NetworkHandler.sendTo(target, new S2CInviteNotification(investigationName, invitation.inviterName()));
        target.sendSystemMessage(Component.translatable("closelook.message.invite_received", invitation.inviterName(),
                investigationName).append(" ").append(openInvitesLink()));
    }

    /** Ao entrar no servidor: lembra convites recebidos enquanto o jogador estava offline. */
    public static void remindPending(ServerPlayer player) {
        int count = InvestigationStorage.get(player.server).invitationsFor(player.getUUID()).size();
        if (count > 0)
            player.sendSystemMessage(Component.translatable("closelook.message.invites_pending", count).append(" ").append(openInvitesLink()));
    }

    public static void message(MinecraftServer server, UUID player, Component msg) {
        if (player == null) return;
        ServerPlayer p = server.getPlayerList().getPlayer(player);
        if (p != null) p.sendSystemMessage(msg);
    }

    /**
     * Pesquisa jogadores pelo nome entre os online, os já conhecidos pelo Close Look e o cache de
     * perfis do servidor. Exclui quem já participa ou já tem convite pendente.
     */
    public static List<PlayerMatch> search(MinecraftServer server, Investigation inv, UUID searcher, String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty() || query.length() > 16) return List.of();
        InvestigationStorage storage = InvestigationStorage.get(server);
        Set<UUID> excluded = new HashSet<>(inv.members().keySet());
        excluded.add(inv.owner());
        excluded.add(searcher);
        storage.invitationsOf(inv.id()).forEach(i -> excluded.add(i.invitee()));

        Map<UUID, PlayerMatch> found = new LinkedHashMap<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            String name = p.getGameProfile().getName();
            if (!excluded.contains(p.getUUID()) && name.toLowerCase(Locale.ROOT).contains(query))
                found.put(p.getUUID(), new PlayerMatch(p.getUUID(), name, true));
        }
        for (PlayerInvestigationData d : storage.players()) {
            String name = d.lastKnownName();
            if (name.isEmpty() || excluded.contains(d.playerId()) || found.containsKey(d.playerId())) continue;
            if (name.toLowerCase(Locale.ROOT).contains(query))
                found.put(d.playerId(), new PlayerMatch(d.playerId(), name, false));
        }
        if (server.getProfileCache() != null) {
            Optional<GameProfile> exact = server.getProfileCache().get(rawQuery.trim());
            exact.ifPresent(gp -> {
                if (gp.getId() != null && !excluded.contains(gp.getId()) && !found.containsKey(gp.getId()))
                    found.put(gp.getId(), new PlayerMatch(gp.getId(), gp.getName(), false));
            });
        }
        List<PlayerMatch> out = new ArrayList<>(found.values());
        out.sort(Comparator.comparing((PlayerMatch m) -> !m.online()).thenComparing(m -> m.name().toLowerCase(Locale.ROOT)));
        return out.size() > MAX_SEARCH_RESULTS ? out.subList(0, MAX_SEARCH_RESULTS) : out;
    }

    /** Resolve o nome atual de um jogador para registrar no convite. */
    public static String resolveName(MinecraftServer server, UUID id) {
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (p != null) return p.getGameProfile().getName();
        PlayerInvestigationData known = InvestigationStorage.get(server).findPlayer(id);
        if (known != null && !known.lastKnownName().isEmpty()) return known.lastKnownName();
        if (server.getProfileCache() != null) {
            Optional<GameProfile> gp = server.getProfileCache().get(id);
            if (gp.isPresent()) return gp.get().getName();
        }
        return null;
    }
}
