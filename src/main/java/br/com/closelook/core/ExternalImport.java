package br.com.closelook.core;

import br.com.closelook.board.BoardStatus;
import br.com.closelook.compat.BookContent;
import br.com.closelook.compat.CompatLevel;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.document.DocResult;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentRules;
import br.com.closelook.document.DocumentSource;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.document.ImageStore;
import net.minecraft.nbt.CompoundTag;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Converte livros e fotografias de outros mods em documentos do Close Look.
 * <ul>
 *     <li>Anexar/transferir: o documento guarda a origem ({@link DocumentSource}); livros ficam só leitura.</li>
 *     <li>Copiar: gera um documento comum, editável, sem vínculo com o item original.</li>
 * </ul>
 */
public final class ExternalImport {
    /** Limite do texto original guardado por página (o Minecraft aceita até 32767). */
    public static final int MAX_RAW_PAGE = 8192;

    private ExternalImport() {
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    private static DocResult guard(DocumentStorage s, int maxDocs, Actor a) {
        if (a.editLocked()) return DocResult.fail(BoardStatus.NO_PERMISSION);
        if (!a.serverAdmin() && s.countOwnedBy(a.id()) >= maxDocs) return DocResult.fail(BoardStatus.LIMIT_REACHED);
        return null;
    }

    /** Páginas do documento a partir do texto do livro (páginas longas são divididas). */
    public static List<DocumentPage> bookPages(List<String> text) {
        List<DocumentPage> out = new ArrayList<>();
        for (String page : text) {
            String rest = page == null ? "" : page.replace("\r", "");
            do {
                if (out.size() >= DocumentRules.MAX_BOOK_PAGES) return out;
                String chunk = rest.length() > DocumentRules.MAX_TEXT ? rest.substring(0, DocumentRules.MAX_TEXT) : rest;
                rest = rest.substring(chunk.length());
                DocumentPage p = DocumentPage.blank();
                if (!chunk.isBlank()) p.layers.add(DocumentLayer.text(chunk, 12, 12, 168, false));
                out.add(p);
            } while (!rest.isEmpty());
        }
        if (out.isEmpty()) out.add(DocumentPage.blank());
        return out;
    }

    public static DocResult importBook(DocumentStorage s, int maxDocs, Actor a, BookContent c, String adapter,
                                       CompatLevel level, String itemId, @Nullable CompoundTag storedItem, boolean editable) {
        if (c == null) return DocResult.fail(BoardStatus.INVALID);
        DocResult g = guard(s, maxDocs, a);
        if (g != null) return g;
        String title = DocumentRules.title(c.title().isBlank() ? itemId : c.title());
        Document d = new Document(UUID.randomUUID(), DocumentType.BOOK, title, a.id(), a.name(), now());
        d.pages().addAll(bookPages(c.pages()));
        if (!editable) {
            List<String> raw = new ArrayList<>();
            for (String r : c.rawPages()) {
                if (raw.size() >= DocumentRules.MAX_BOOK_PAGES) break;
                raw.add(r.length() > MAX_RAW_PAGE ? r.substring(0, MAX_RAW_PAGE) : r);
            }
            d.setSource(new DocumentSource(DocumentSource.Kind.BOOK, adapter, level, itemId,
                    DocumentRules.title(c.author()), raw, storedItem));
        }
        d.commit(a.id(), a.name(), now(), editable ? "book_copied" : "book_imported");
        s.put(d);
        return DocResult.ok(d);
    }

    /**
     * Valida a imagem (mesmas regras do envio pelo cliente), guarda e cria a fotografia. A imagem
     * conta no limite de quem importou, a menos que já exista no servidor.
     */
    public static DocResult importPhoto(DocumentStorage s, int maxDocs, Actor a, byte[] png, String title, String adapter,
                                        CompatLevel level, String itemId, @Nullable CompoundTag storedItem, boolean editable) {
        if (png == null) return DocResult.fail(BoardStatus.INVALID);
        DocResult g = guard(s, maxDocs, a);
        if (g != null) return g;
        ImageStore.Prepared img;
        try {
            img = ImageStore.prepare(png);
        } catch (ImageStore.ImageException e) {
            return DocResult.fail(BoardStatus.INVALID);
        }
        if (s.image(img.hash()) == null && !a.serverAdmin() && s.imagesUploadedBy(a.id()) >= ImageStore.MAX_IMAGES_PER_PLAYER)
            return DocResult.fail(BoardStatus.LIMIT_REACHED);
        try {
            s.storeImage(img, a.id(), now());
        } catch (IOException e) {
            return DocResult.fail(BoardStatus.INVALID);
        }
        String clean = DocumentRules.title(title);
        Document d = new Document(UUID.randomUUID(), DocumentType.PHOTO, clean, a.id(), a.name(), now());
        d.pages().add(DocumentRules.initialPage(DocumentType.PHOTO, clean, img.hash()));
        if (!editable)
            d.setSource(new DocumentSource(DocumentSource.Kind.PHOTO, adapter, level, itemId, "", List.of(), storedItem));
        d.commit(a.id(), a.name(), now(), editable ? "photo_copied" : "photo_imported");
        s.put(d);
        return DocResult.ok(d);
    }

    /**
     * Devolve o item físico transferido para a investigação. Quem retira precisa poder gerenciar o
     * documento (dono, administração ou MANAGE_DOCUMENTS no quadro); o registro continua anexado.
     */
    @Nullable
    public static CompoundTag retrieveItem(DocumentStorage s, Document d, Actor a, boolean boardManage) {
        if (d == null || d.source() == null || d.source().storedItem() == null || a.editLocked()) return null;
        if (!a.serverAdmin() && !d.isOwner(a.id()) && !boardManage) return null;
        CompoundTag item = d.source().storedItem();
        d.source().setStoredItem(null);
        s.put(d);
        return item;
    }
}
