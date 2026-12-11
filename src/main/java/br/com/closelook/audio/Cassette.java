package br.com.closelook.audio;

import br.com.closelook.item.CassetteItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.UUID;

/** Dados da fita guardados no item: gravação, comprimento gravado, posição da cabeça e etiqueta escrita. */
public final class Cassette {
    public static final String TAG = "closelook_tape";
    public static final int MAX_LABEL = 48;
    /** Gravador rebobina 6 s de fita por tick (5 min em 2,5 s; 20 min em 10 s). */
    public static final int REWIND_MS_PER_TICK = 6000;
    /** No lápis é mais devagar: 2,5 s de fita por tick. */
    public static final int PENCIL_MS_PER_TICK = 2500;

    public static net.minecraft.sounds.SoundEvent rewindSound() {
        return net.minecraft.sounds.SoundEvents.CROSSBOW_LOADING_MIDDLE;
    }

    /** Cópia feita na copiadora (ou restaurada pela administração), não a fita onde a voz foi gravada. */
    public static boolean isCopy(ItemStack s) {
        CompoundTag t = s.getTagElement(TAG);
        return t != null && t.getBoolean("copy");
    }

    public static void setCopy(ItemStack s, boolean copy) {
        if (copy) s.getOrCreateTagElement(TAG).putBoolean("copy", true);
        else if (s.getTagElement(TAG) != null) s.getTagElement(TAG).remove("copy");
    }

    /** Já tocou ou gravou algo: a cabeça não está no começo. */
    public static boolean needsRewind(ItemStack s) {
        return head(s) > 0;
    }

    private Cassette() {
    }

    public static boolean is(ItemStack s) {
        return s.getItem() instanceof CassetteItem;
    }

    @Nullable
    public static CassetteTier tier(ItemStack s) {
        return s.getItem() instanceof CassetteItem c ? c.tier() : null;
    }

    private static CompoundTag data(ItemStack s) {
        return s.getOrCreateTagElement(TAG);
    }

    @Nullable
    private static CompoundTag peek(ItemStack s) {
        return s.getTagElement(TAG);
    }

    @Nullable
    public static UUID recording(ItemStack s) {
        CompoundTag t = peek(s);
        return t != null && t.hasUUID("rec") ? t.getUUID("rec") : null;
    }

    public static void setRecording(ItemStack s, UUID id) {
        data(s).putUUID("rec", id);
    }

    public static int length(ItemStack s) {
        CompoundTag t = peek(s);
        return t == null ? 0 : t.getInt("len");
    }

    public static void setLength(ItemStack s, int ms) {
        data(s).putInt("len", Math.max(0, ms));
    }

    public static int head(ItemStack s) {
        CompoundTag t = peek(s);
        return t == null ? 0 : t.getInt("head");
    }

    public static void setHead(ItemStack s, int ms) {
        data(s).putInt("head", Math.max(0, ms));
    }

    public static String label(ItemStack s) {
        CompoundTag t = peek(s);
        return t == null ? "" : t.getString("label");
    }

    public static void setLabel(ItemStack s, String label) {
        String clean = label == null ? "" : label.replaceAll("[\\p{Cntrl}§]", "").strip();
        if (clean.length() > MAX_LABEL) clean = clean.substring(0, MAX_LABEL);
        if (clean.isEmpty()) {
            CompoundTag t = peek(s);
            if (t != null) t.remove("label");
        } else data(s).putString("label", clean);
    }

    public static boolean blank(ItemStack s) {
        return length(s) <= 0;
    }

    public static boolean full(ItemStack s) {
        CassetteTier t = tier(s);
        return t != null && length(s) >= t.capacityMs;
    }
}
