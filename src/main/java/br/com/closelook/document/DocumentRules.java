package br.com.closelook.document;

import br.com.closelook.board.BoardRules;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Limites e saneamento do Document Engine, aplicados no servidor a todo conteúdo vindo do cliente. */
public final class DocumentRules {
    public static final int MAX_PAGES = 16;
    /** Livros (inclusive importados de outros mods) podem ter mais páginas. */
    public static final int MAX_BOOK_PAGES = 64;
    public static final int MAX_LAYERS = 48;
    public static final int MAX_TEXT = 1000;
    public static final int MAX_TITLE = 64;
    public static final int MAX_NOTES = 4;
    public static final int MAX_REVISIONS = 20;
    /** Página serializada; cabe com folga em um pacote cliente→servidor (limite de 32 KiB). */
    public static final int MAX_PAGE_BYTES = 28_000;
    public static final float MIN_SCALE = 0.1f, MAX_SCALE = 6f;
    public static final float MIN_OPACITY = 0.05f;
    public static final int MIN_TEXT_WIDTH = 16, MAX_TEXT_WIDTH = 400;
    public static final float MIN_IMAGE = 8, MAX_IMAGE = 400;
    /** Nota pequena dentro de um grupo de notas (menor que uma página). */
    public static final int NOTE_W = 84, NOTE_H = 96;
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{40}");

    private DocumentRules() {
    }

    /** Espaço entre notas vizinhas. */
    public static final int NOTE_GAP = 8;

    /**
     * Canto superior esquerdo da nota {@code slot} num grupo de {@code count} notas (página 192x256):
     * 1 = centralizada; 2 = lado a lado; 3 = duas em cima e uma embaixo, entre as duas; 4 = duas linhas de duas.
     */
    public static int noteX(int slot, int count) {
        int pageW = 192;
        int pairX = (pageW - (NOTE_W * 2 + NOTE_GAP)) / 2;
        int centerX = (pageW - NOTE_W) / 2;
        if (count <= 1) return centerX;
        if (count == 3 && slot == 2) return centerX;
        return pairX + (slot % 2) * (NOTE_W + NOTE_GAP);
    }

    public static int noteY(int slot, int count) {
        int pageH = 256;
        int singleY = (pageH - NOTE_H) / 2;
        int topY = (pageH - (NOTE_H * 2 + NOTE_GAP * 2)) / 2;
        if (count <= 2) return singleY;
        return topY + (slot / 2) * (NOTE_H + NOTE_GAP * 2);
    }

    public static boolean validHash(String hash) {
        return hash != null && HASH.matcher(hash).matches();
    }

    public static String title(String raw) {
        return BoardRules.clean(raw, MAX_TITLE, false);
    }

    public static int bytes(CompoundTag tag) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            NbtIo.write(tag, new DataOutputStream(out));
            return out.size();
        } catch (IOException e) {
            return Integer.MAX_VALUE;
        }
    }

    private static float clamp(float v, float min, float max) {
        if (Float.isNaN(v)) return min;
        return Math.max(min, Math.min(max, v));
    }

    private static float angle(float r) {
        if (Float.isNaN(r) || Float.isInfinite(r)) return 0;
        r %= 360f;
        if (r > 180f) r -= 360f;
        if (r < -180f) r += 360f;
        return r;
    }

    /**
     * Valida e normaliza uma página enviada pelo cliente. Retorna null se a página for inválida
     * (grande demais, camadas demais, imagem não autorizada, sprite desconhecido).
     *
     * @param imageAllowed diz se o hash de imagem pode ser usado por quem está salvando
     */
    public static DocumentPage sanitize(CompoundTag raw, DocumentType type, Predicate<String> imageAllowed) {
        if (raw == null || bytes(raw) > MAX_PAGE_BYTES) return null;
        DocumentPage in = DocumentPage.load(raw);
        if (in.layers.size() > MAX_LAYERS) return null;
        DocumentPage out = new DocumentPage();
        out.crumpled = in.crumpled;
        out.notes = type.isNotes() ? Math.max(1, Math.min(MAX_NOTES, in.notes)) : Math.max(0, Math.min(MAX_NOTES, in.notes));
        int w = out.notes > 0 ? NOTE_W : type.pageWidth();
        int h = out.notes > 0 ? NOTE_H : type.pageHeight();
        Set<java.util.UUID> ids = new HashSet<>();
        for (DocumentLayer l : in.layers) {
            if (!ids.add(l.id)) l.id = java.util.UUID.randomUUID();
            l.slot = out.notes > 0 ? Math.max(0, Math.min(out.notes - 1, l.slot)) : 0;
            l.x = clamp(l.x, -w, w * 2f);
            l.y = clamp(l.y, -h, h * 2f);
            l.rotation = angle(l.rotation);
            l.scale = clamp(l.scale, MIN_SCALE, MAX_SCALE);
            l.opacity = clamp(l.opacity, MIN_OPACITY, 1f);
            l.color = l.color & 0xFFFFFF;
            switch (l.kind) {
                case TEXT -> {
                    l.text = BoardRules.clean(l.text, MAX_TEXT, true);
                    l.width = Math.max(MIN_TEXT_WIDTH, Math.min(MAX_TEXT_WIDTH, l.width));
                    l.align = Math.max(0, Math.min(2, l.align));
                }
                case IMAGE -> {
                    if (!validHash(l.image) || !imageAllowed.test(l.image)) return null;
                    l.imageWidth = clamp(l.imageWidth, MIN_IMAGE, MAX_IMAGE);
                    l.imageHeight = clamp(l.imageHeight, MIN_IMAGE, MAX_IMAGE);
                }
                case SPRITE -> {
                    if (l.sprite == null) return null;
                    l.printName = l.sprite == DocumentSprite.FINGERPRINT ? BoardRules.clean(l.printName, 32, false) : "";
                    // Só a administração torna uma digital "verdadeira"; quem salva decide em DocumentManager.
                    l.printReal = false;
                }
                case STAMP -> {
                    if (l.stampId == null || !StampDesign.validPixels(l.stampPixels) || !StampDesign.validColor(l.color)) return null;
                }
            }
            out.layers.add(l);
        }
        return out;
    }

    /** Página inicial de cada tipo. Fotografias recebem a imagem e uma legenda. */
    public static DocumentPage initialPage(DocumentType type, String title, String imageHash) {
        if (type.isNotes()) return DocumentPage.noteGroup();
        DocumentPage p = DocumentPage.blank();
        if (type == DocumentType.PHOTO && imageHash != null) {
            p.layers.add(DocumentLayer.image(imageHash, 12, 12, 152, 152));
            DocumentLayer caption = DocumentLayer.text(title, 12, 172, 152, true);
            caption.align = 1;
            p.layers.add(caption);
        }
        return p;
    }
}
