package br.com.closelook.core;

import br.com.closelook.config.CloseLookConfig;
import br.com.closelook.investigation.Investigation;
import net.minecraft.server.MinecraftServer;

import java.util.UUID;

/**
 * Regras de criação e edição de investigações. Toda chamada vem do servidor; as entradas do
 * cliente são saneadas aqui (tamanho de texto, limites).
 */
public final class InvestigationManager {
    private InvestigationManager() {
    }

    public enum CreateStatus {CREATED, LIMIT_REACHED, INVALID_NAME}

    public record CreateResult(CreateStatus status, Investigation investigation) {
    }

    public static int defaultLimit() {
        return CloseLookConfig.SERVER.investigationsPerPlayer.get();
    }

    public static int limitFor(InvestigationStorage storage, UUID player, int defaultLimit) {
        int override = storage.player(player).limitOverride();
        return override >= 0 ? override : defaultLimit;
    }

    public static int ownedCount(InvestigationStorage storage, UUID player) {
        return storage.ownedBy(player).size();
    }

    public static String sanitizeName(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("[\\p{Cntrl}]", "").trim();
        return s.length() > Investigation.MAX_NAME ? s.substring(0, Investigation.MAX_NAME) : s;
    }

    public static String sanitizeDescription(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("[\\p{Cntrl}&&[^\n]]", "").trim();
        return s.length() > Investigation.MAX_DESCRIPTION ? s.substring(0, Investigation.MAX_DESCRIPTION) : s;
    }

    public static CreateResult create(MinecraftServer server, UUID owner, String ownerName, String name, String description) {
        return create(InvestigationStorage.get(server), defaultLimit(), owner, ownerName, name, description);
    }

    public static CreateResult create(InvestigationStorage storage, int defaultLimit, UUID owner, String ownerName,
                                      String name, String description) {
        String cleanName = sanitizeName(name);
        if (cleanName.isEmpty()) return new CreateResult(CreateStatus.INVALID_NAME, null);
        if (ownedCount(storage, owner) >= limitFor(storage, owner, defaultLimit))
            return new CreateResult(CreateStatus.LIMIT_REACHED, null);
        long now = System.currentTimeMillis();
        Investigation inv = new Investigation(UUID.randomUUID(), cleanName, sanitizeDescription(description), owner, ownerName, now);
        inv.touch(now, owner, ownerName, "created", cleanName);
        storage.put(inv);
        storage.player(owner).setLastKnownName(ownerName);
        return new CreateResult(CreateStatus.CREATED, inv);
    }

    /** Atualiza nome e descrição. A permissão EDIT_SETTINGS deve ter sido validada pelo chamador. */
    public static boolean updateInfo(InvestigationStorage storage, Investigation inv, UUID actor, String actorName,
                                     String name, String description) {
        String cleanName = sanitizeName(name);
        if (cleanName.isEmpty()) return false;
        String cleanDesc = sanitizeDescription(description);
        if (cleanName.equals(inv.name()) && cleanDesc.equals(inv.description())) return true;
        inv.setName(cleanName);
        inv.setDescription(cleanDesc);
        inv.touch(System.currentTimeMillis(), actor, actorName, "info_updated", cleanName);
        storage.setDirty();
        return true;
    }
}
