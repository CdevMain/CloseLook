package br.com.closelook.lore;

import net.minecraft.nbt.CompoundTag;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Movimentação de um objeto de lore efetivamente observada pelo servidor: quando, o quê, quem e onde.
 */
public record LoreEvent(long time, Kind kind, @Nullable UUID player, String playerName, int x, int y, int z, String dimension,
                        String detail) {
    public enum Kind {
        MARKED, PICKUP, TRANSFER, STORE, WITHDRAW, DROP, DESTROY, OBSERVED, DUPLICATE;

        public String translationKey() {
            return "closelook.lore.event." + name().toLowerCase();
        }

        public static Kind byName(String s) {
            for (Kind k : values()) if (k.name().equals(s)) return k;
            return OBSERVED;
        }
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putLong("t", time);
        t.putString("k", kind.name());
        if (player != null) t.putUUID("p", player);
        t.putString("pn", playerName);
        t.putInt("x", x);
        t.putInt("y", y);
        t.putInt("z", z);
        t.putString("dim", dimension);
        t.putString("d", detail);
        return t;
    }

    public static LoreEvent load(CompoundTag t) {
        return new LoreEvent(t.getLong("t"), Kind.byName(t.getString("k")), t.hasUUID("p") ? t.getUUID("p") : null,
                t.getString("pn"), t.getInt("x"), t.getInt("y"), t.getInt("z"), t.getString("dim"), t.getString("d"));
    }
}
