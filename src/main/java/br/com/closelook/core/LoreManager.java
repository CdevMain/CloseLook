package br.com.closelook.core;

import br.com.closelook.board.BoardStatus;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.lore.LoreEvent;
import br.com.closelook.lore.LoreObject;
import br.com.closelook.lore.LoreStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.UUID;

/**
 * Regras do rastreamento de objetos de lore: marcação (UUID individual no item), registro do que foi
 * observado e configuração feita pela DM. Sem posição "em tempo real": só o que o servidor viu.
 */
public final class LoreManager {
    public static final String TAG = "closelook_lore";
    public static final int MAX_NAME = 64, MAX_DESCRIPTION = 1000, MAX_CATEGORY = 32;
    /** Avistamentos periódicos só viram evento quando muda o portador/dimensão, há grande deslocamento ou passou tempo. */
    public static final int SIGHTING_DISTANCE = 64;
    public static final long SIGHTING_INTERVAL = 10 * 60 * 1000L;
    public static final long DUPLICATE_REPEAT = 5 * 60 * 1000L;

    private LoreManager() {
    }

    public record MarkResult(BoardStatus status, @Nullable LoreObject object) {
        public boolean ok() {
            return status == BoardStatus.OK;
        }
    }

    @Nullable
    public static UUID idOf(ItemStack stack) {
        CompoundTag t = stack.getTag();
        if (t == null || !t.contains(TAG, Tag.TAG_COMPOUND)) return null;
        CompoundTag l = t.getCompound(TAG);
        return l.hasUUID("id") ? l.getUUID("id") : null;
    }

    /** O item carrega a configuração de contorno atual (o cliente desenha o contorno a partir dela). */
    public static boolean tagMatches(ItemStack stack, LoreObject o) {
        CompoundTag t = stack.getTag();
        if (t == null || !t.contains(TAG, Tag.TAG_COMPOUND)) return false;
        CompoundTag l = t.getCompound(TAG);
        return l.hasUUID("id") && l.getUUID("id").equals(o.id) && l.getBoolean("outline") == o.outline && l.getInt("color") == o.color;
    }

    public static void applyTag(ItemStack stack, LoreObject o) {
        CompoundTag l = stack.getOrCreateTagElement(TAG);
        l.putUUID("id", o.id);
        l.putBoolean("outline", o.outline);
        l.putInt("color", o.color);
    }

    public static boolean outlineOf(ItemStack stack) {
        CompoundTag t = stack.getTag();
        return t != null && t.contains(TAG, Tag.TAG_COMPOUND) && t.getCompound(TAG).getBoolean("outline");
    }

    public static int colorOf(ItemStack stack) {
        CompoundTag t = stack.getTag();
        return t != null && t.contains(TAG, Tag.TAG_COMPOUND) ? t.getCompound(TAG).getInt("color") : LoreObject.DEFAULT_COLOR;
    }

    /** Marca um exemplar (um item só, para que o UUID seja individual). */
    public static MarkResult mark(LoreStorage s, ItemStack stack, UUID actor, String actorName, BlockPos pos, String dim, long now) {
        if (stack.isEmpty()) return new MarkResult(BoardStatus.INVALID, null);
        UUID existing = idOf(stack);
        if (existing != null && s.get(existing) != null) return new MarkResult(BoardStatus.ALREADY_DONE, s.get(existing));
        if (stack.getCount() != 1) return new MarkResult(BoardStatus.LIMIT_REACHED, null);
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        String name = stack.getHoverName().getString();
        if (name.length() > MAX_NAME) name = name.substring(0, MAX_NAME);
        LoreObject o = new LoreObject(UUID.randomUUID(), name, key == null ? "" : key.toString(), now, actorName);
        if (DocumentItem.isDocument(stack)) o.document = DocumentItem.documentId(stack);
        o.record(new LoreEvent(now, LoreEvent.Kind.MARKED, actor, actorName, pos.getX(), pos.getY(), pos.getZ(), dim, ""));
        applyTag(stack, o);
        s.put(o);
        return new MarkResult(BoardStatus.OK, o);
    }

    public static void record(LoreStorage s, LoreObject o, LoreEvent e) {
        o.record(e);
        s.setDirty();
    }

    /** Pegar do chão o que outro jogador largou é uma transferência. */
    public static LoreEvent.Kind pickupKind(LoreObject o, UUID player) {
        LoreEvent last = o.lastEvent();
        return last != null && last.kind() == LoreEvent.Kind.DROP && last.player() != null && !last.player().equals(player)
                ? LoreEvent.Kind.TRANSFER : LoreEvent.Kind.PICKUP;
    }

    /**
     * Avistamento periódico em um inventário de jogador. Retorna true quando virou evento no histórico;
     * caso contrário só atualiza a última localização observada.
     */
    public static boolean sighting(LoreStorage s, LoreObject o, UUID player, String name, BlockPos pos, String dim, long now) {
        LoreEvent e = new LoreEvent(now, LoreEvent.Kind.OBSERVED, player, name, pos.getX(), pos.getY(), pos.getZ(), dim, "");
        LoreEvent last = o.lastEvent();
        boolean notable = last == null || o.lastHolder == null || !o.lastHolder.equals(player) || !last.dimension().equals(dim)
                || far(last, pos) || now - last.time() >= SIGHTING_INTERVAL
                || last.kind() == LoreEvent.Kind.STORE || last.kind() == LoreEvent.Kind.DROP;
        if (notable) {
            o.record(e);
        } else {
            o.lastSeen = e;
            o.involved.put(player, name);
        }
        s.setDirty();
        return notable;
    }

    private static boolean far(LoreEvent last, BlockPos pos) {
        long dx = last.x() - pos.getX(), dy = last.y() - pos.getY(), dz = last.z() - pos.getZ();
        return dx * dx + dy * dy + dz * dz > (long) SIGHTING_DISTANCE * SIGHTING_DISTANCE;
    }

    /** Mesmo UUID visto em mais de um lugar ao mesmo tempo (item duplicado). Não repete o aviso a cada varredura. */
    public static boolean duplicate(LoreStorage s, LoreObject o, @Nullable UUID player, String name, BlockPos pos, String dim,
                                    String places, long now) {
        for (int i = o.events.size() - 1; i >= 0; i--) {
            LoreEvent e = o.events.get(i);
            if (now - e.time() > DUPLICATE_REPEAT) break;
            if (e.kind() == LoreEvent.Kind.DUPLICATE) return false;
        }
        o.record(new LoreEvent(now, LoreEvent.Kind.DUPLICATE, player, name, pos.getX(), pos.getY(), pos.getZ(), dim, places));
        s.setDirty();
        return true;
    }

    public static String cleanName(String raw) {
        String s = raw == null ? "" : raw.replaceAll("\\p{Cntrl}", "").trim();
        return s.length() > MAX_NAME ? s.substring(0, MAX_NAME) : s;
    }

    public static String cleanCategory(String raw) {
        String s = raw == null ? "" : raw.replaceAll("\\p{Cntrl}", "").trim();
        return s.length() > MAX_CATEGORY ? s.substring(0, MAX_CATEGORY) : s;
    }

    public static String cleanDescription(String raw) {
        String s = raw == null ? "" : raw.replace("\r", "").replaceAll("[\\p{Cntrl}&&[^\n]]", "").strip();
        return s.length() > MAX_DESCRIPTION ? s.substring(0, MAX_DESCRIPTION) : s;
    }

    /** Cor RGB em hexadecimal ("#FFAA00" ou "FFAA00"), ou -1 se inválida. */
    public static int parseColor(String raw) {
        if (raw == null) return -1;
        String s = raw.trim().toUpperCase(Locale.ROOT);
        if (s.startsWith("#")) s = s.substring(1);
        if (!s.matches("[0-9A-F]{6}")) return -1;
        return Integer.parseInt(s, 16);
    }

    public static String colorHex(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
    }
}
