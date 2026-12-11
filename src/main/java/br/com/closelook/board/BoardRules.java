package br.com.closelook.board;

import br.com.closelook.investigation.InvestigationElement;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.util.Mth;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.UUID;

/**
 * Limites e chaves de dados dos elementos do quadro, compartilhados por servidor e cliente.
 * Toda entrada vinda do cliente passa por estes limites no servidor.
 */
public final class BoardRules {
    public static final float COORD_LIMIT = 20000f;
    public static final float MIN_SIZE = 24f;
    public static final float MAX_SIZE = 640f;
    public static final float MIN_SCALE = 0.25f;
    public static final float MAX_SCALE = 4f;
    public static final int MAX_TITLE = 64;
    public static final int MAX_NOTE_TEXT = 1000;
    public static final int MAX_CATEGORY = 32;
    public static final int MAX_RELATION_TYPE = 32;
    public static final int MAX_RELATION_LABEL = 48;
    public static final int MAX_RELATION_DESCRIPTION = 256;
    public static final int MAX_GROUP_NAME = 32;
    public static final int MAX_GROUPS = 64;
    /** Relações por elemento permitido no quadro (o total máximo é este fator × limite de elementos). */
    public static final int RELATIONS_PER_ELEMENT = 4;
    /** Tamanho máximo do NBT de um item guardado no quadro; acima disso só id, quantidade e nome são mantidos. */
    public static final int MAX_ITEM_TAG_BYTES = 2048;

    public static final float NOTE_W = 120f, NOTE_H = 80f;
    public static final float ITEM_W = 72f, ITEM_H = 72f;

    // Chaves em InvestigationElement.data
    public static final String NOTE_TEXT = "text";
    public static final String NOTE_COLOR = "color";
    public static final String LINKED = "linked";
    public static final String ITEM = "item";
    public static final String ITEM_TRIMMED = "trimmed";
    /** Elementos de documento guardam só a referência: UUID, tipo, revisão e estado (cache do título). */
    public static final String DOC = "doc";
    public static final String DOC_TYPE = "docType";
    public static final String DOC_REV = "rev";
    public static final String DOC_STATE = "state";
    public static final float DOC_COMPACT_W = 60f, DOC_COMPACT_H = 80f;
    public static final float DOC_FIXED_W = 150f, DOC_FIXED_H = 200f;
    public static final float PHOTO_COMPACT_W = 70f, PHOTO_COMPACT_H = 80f;
    public static final float PHOTO_FIXED_W = 176f, PHOTO_FIXED_H = 200f;
    public static final float BOOK_W = 72f, BOOK_H = 72f;

    /** Paleta usada para notas, linhas e grupos (o servidor aceita qualquer RGB). */
    public static final int[] PALETTE = {0xB0322A, 0xD9A400, 0x3F7F3A, 0x2F5F9E, 0x7A3F8F, 0x1F1F1F, 0xE8E2D0, 0xC46A1C};
    public static final int DEFAULT_NOTE_COLOR = 0xD9A400;
    public static final int DEFAULT_RELATION_COLOR = 0xB0322A;

    private BoardRules() {
    }

    public static float clampCoord(float v) {
        return Float.isFinite(v) ? Mth.clamp(v, -COORD_LIMIT, COORD_LIMIT) : 0f;
    }

    public static float clampSize(float v) {
        return Float.isFinite(v) ? Mth.clamp(v, MIN_SIZE, MAX_SIZE) : MIN_SIZE;
    }

    public static float clampScale(float v) {
        return Float.isFinite(v) ? Mth.clamp(v, MIN_SCALE, MAX_SCALE) : 1f;
    }

    /** Normaliza a rotação para (-180, 180]. */
    public static float wrapRotation(float v) {
        return Float.isFinite(v) ? Mth.wrapDegrees(v) : 0f;
    }

    public static int rgb(int color) {
        return color & 0xFFFFFF;
    }

    /** Remove caracteres de controle (exceto quebra de linha quando permitida) e corta no limite. */
    public static String clean(String raw, int max, boolean multiline) {
        if (raw == null) return "";
        String s = multiline ? raw.replaceAll("[\\p{Cntrl}&&[^\n]]", "") : raw.replaceAll("\\p{Cntrl}", "");
        s = s.strip();
        return s.length() > max ? s.substring(0, max) : s;
    }

    public static int tagBytes(CompoundTag tag) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            NbtIo.write(tag, new DataOutputStream(out));
            return out.size();
        } catch (IOException e) {
            return Integer.MAX_VALUE;
        }
    }

    public static String noteText(InvestigationElement e) {
        return e.data().getString(NOTE_TEXT);
    }

    public static int noteColor(InvestigationElement e) {
        return e.data().contains(NOTE_COLOR) ? e.data().getInt(NOTE_COLOR) : DEFAULT_NOTE_COLOR;
    }

    /** Fichas no quadro: referência à ficha e cache de tipo, status e foto. */
    public static final String CHAR = "char";
    public static final String CHAR_KIND = "charKind";
    public static final String CHAR_STATUS = "charStatus";
    public static final String CHAR_PHOTO = "charPhoto";
    public static final float CHAR_COMPACT_W = 72f, CHAR_COMPACT_H = 96f;
    public static final float CHAR_FIXED_W = 140f, CHAR_FIXED_H = 180f;

    public static UUID characterId(InvestigationElement e) {
        return e.data().hasUUID(CHAR) ? e.data().getUUID(CHAR) : null;
    }

    public static float[] characterSize(InvestigationElement.DisplayMode mode) {
        return mode == InvestigationElement.DisplayMode.FIXED ? new float[]{CHAR_FIXED_W, CHAR_FIXED_H}
                : new float[]{CHAR_COMPACT_W, CHAR_COMPACT_H};
    }

    public static UUID documentId(InvestigationElement e) {
        return e.data().hasUUID(DOC) ? e.data().getUUID(DOC) : null;
    }

    public static int documentRevision(InvestigationElement e) {
        return e.data().getInt(DOC_REV);
    }

    /** Tamanho do elemento de documento no modo compacto ou fixo. */
    public static float[] documentSize(br.com.closelook.investigation.ElementType type, InvestigationElement.DisplayMode mode) {
        boolean fixed = mode == InvestigationElement.DisplayMode.FIXED;
        return switch (type) {
            case PHOTO -> fixed ? new float[]{PHOTO_FIXED_W, PHOTO_FIXED_H} : new float[]{PHOTO_COMPACT_W, PHOTO_COMPACT_H};
            case BOOK -> new float[]{BOOK_W, BOOK_H};
            default -> fixed ? new float[]{DOC_FIXED_W, DOC_FIXED_H} : new float[]{DOC_COMPACT_W, DOC_COMPACT_H};
        };
    }

    public static UUID linked(InvestigationElement e) {
        return e.data().hasUUID(LINKED) ? e.data().getUUID(LINKED) : null;
    }
}
