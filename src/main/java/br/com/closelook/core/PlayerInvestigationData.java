package br.com.closelook.core;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/**
 * Dados administrativos por jogador: limite individual de investigações (-1 = usar o padrão
 * do servidor) e bloqueio de edição imposto pelo administrador.
 */
public final class PlayerInvestigationData {
    private final UUID playerId;
    private String lastKnownName;
    private int limitOverride = -1;
    private boolean editLocked;

    public PlayerInvestigationData(UUID playerId) {
        this.playerId = playerId;
    }

    public UUID playerId() { return playerId; }
    public String lastKnownName() { return lastKnownName == null ? "" : lastKnownName; }
    public void setLastKnownName(String n) { this.lastKnownName = n; }
    public int limitOverride() { return limitOverride; }
    public void setLimitOverride(int v) { this.limitOverride = Math.max(-1, v); }
    public boolean isEditLocked() { return editLocked; }
    public void setEditLocked(boolean v) { this.editLocked = v; }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", playerId);
        t.putString("name", lastKnownName());
        t.putInt("limit", limitOverride);
        t.putBoolean("editLocked", editLocked);
        return t;
    }

    public static PlayerInvestigationData load(CompoundTag t) {
        PlayerInvestigationData d = new PlayerInvestigationData(t.getUUID("id"));
        d.lastKnownName = t.getString("name");
        d.limitOverride = t.contains("limit") ? t.getInt("limit") : -1;
        d.editLocked = t.getBoolean("editLocked");
        return d;
    }
}
