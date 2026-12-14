package br.com.closelook.core;

import br.com.closelook.board.BoardStatus;
import br.com.closelook.config.CloseLookConfig;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.document.DocAccess;
import br.com.closelook.document.DocResult;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentRevision;
import br.com.closelook.document.DocumentRules;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.document.ImageInfo;
import br.com.closelook.item.DocumentItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

/**
 * Regras do Document Engine executadas no servidor. Toda alteração confere o acesso de edição,
 * a revisão esperada (para não sobrescrever em silêncio a edição de outra pessoa), sanea o
 * conteúdo e registra uma nova revisão. Cópias recebem UUID, histórico e revisões próprios.
 */
public final class DocumentManager {
    private DocumentManager() {
    }

    public static int maxDocuments() {
        return CloseLookConfig.SERVER.maxDocumentsPerPlayer.get();
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    /**
     * Quem edita: o dono do documento, a administração do servidor ou, quando aberto pelo quadro,
     * quem tem MANAGE_DOCUMENTS na investigação. Bloqueio de edição do jogador impede tudo.
     */
    public static boolean canEdit(Document d, Actor a, boolean boardManage) {
        if (d == null || a.editLocked() || d.isReadOnlyImport()) return false;
        if ((d.isEditLocked() || d.isArchived()) && !a.serverAdmin()) return false;
        return a.serverAdmin() || d.isOwner(a.id()) || boardManage;
    }

    private static DocResult commit(DocumentStorage s, Document d, Actor a, String action) {
        d.commit(a.id(), a.name(), now(), action);
        s.put(d);
        return DocResult.ok(d);
    }

    private static DocResult guard(DocAccess acc, int expectedRevision) {
        if (acc == null || acc.document() == null) return DocResult.fail(BoardStatus.NOT_FOUND);
        if (!acc.edit()) return DocResult.fail(BoardStatus.NO_PERMISSION);
        if (expectedRevision >= 0 && acc.document().revision() != expectedRevision) return DocResult.fail(BoardStatus.CONFLICT);
        return null;
    }

    /** Imagem usável: existe e foi enviada por quem salva ou já faz parte do documento. */
    public static boolean imageAllowed(DocumentStorage s, Document d, Actor a, String hash) {
        ImageInfo info = s.image(hash);
        if (info == null) return false;
        if (a.id().equals(info.uploader()) || a.serverAdmin()) return true;
        return d != null && references(d, hash);
    }

    public static boolean references(Document d, String hash) {
        if (pagesReference(d.pages(), hash)) return true;
        for (DocumentRevision r : d.revisions()) if (pagesReference(r.pages(), hash)) return true;
        return false;
    }

    private static boolean pagesReference(List<DocumentPage> pages, String hash) {
        for (DocumentPage p : pages)
            for (DocumentLayer l : p.layers)
                if (l.kind == DocumentLayer.Kind.IMAGE && hash.equals(l.image)) return true;
        return false;
    }

    // ------------------------------------------------------------------ criação

    public static DocResult create(DocumentStorage s, int maxDocs, Actor a, DocumentType type, String title, String imageHash) {
        if (type == null) return DocResult.fail(BoardStatus.INVALID);
        if (!type.creatable() && !a.serverAdmin()) return DocResult.fail(BoardStatus.NO_PERMISSION);
        if (a.editLocked()) return DocResult.fail(BoardStatus.NO_PERMISSION);
        if (!a.serverAdmin() && s.countOwnedBy(a.id()) >= maxDocs) return DocResult.fail(BoardStatus.LIMIT_REACHED);
        if (type == DocumentType.PHOTO && (imageHash == null || !imageAllowed(s, null, a, imageHash)))
            return DocResult.fail(BoardStatus.INVALID);
        String clean = DocumentRules.title(title);
        Document d = new Document(UUID.randomUUID(), type, clean, a.id(), a.name(), now());
        d.pages().add(DocumentRules.initialPage(type, clean, type == DocumentType.PHOTO ? imageHash : null));
        return commit(s, d, a, "created");
    }

    // ------------------------------------------------------------------ edição

    public static DocResult savePage(DocumentStorage s, DocAccess acc, Actor a, int page, int expectedRevision, CompoundTag raw) {
        return savePage(s, acc, a, page, expectedRevision, raw, id -> null, hash -> false);
    }

    public static DocResult savePage(DocumentStorage s, DocAccess acc, Actor a, int page, int expectedRevision, CompoundTag raw,
                                     java.util.function.Function<UUID, br.com.closelook.document.StampDesign> stamps) {
        return savePage(s, acc, a, page, expectedRevision, raw, stamps, hash -> false);
    }

    /**
     * Salva a página. Carimbos: uma impressão que já estava na página mantém exatamente o desenho e a
     * identidade de antes; uma impressão nova só é aceita se o carimbo (pelo UUID) estiver com quem salva, e o
     * desenho gravado é sempre o do item. Assim ninguém forja a impressão de um carimbo que não tem. Ícones
     * (imagem feita por outra pessoa): vale quem está com o papelzinho.
     */
    public static DocResult savePage(DocumentStorage s, DocAccess acc, Actor a, int page, int expectedRevision, CompoundTag raw,
                                     java.util.function.Function<UUID, br.com.closelook.document.StampDesign> stamps,
                                     java.util.function.Predicate<String> icons) {
        DocResult g = guard(acc, expectedRevision);
        if (g != null) return g;
        Document d = acc.document();
        if (page < 0 || page >= d.pages().size()) return DocResult.fail(BoardStatus.INVALID);
        DocumentPage clean = DocumentRules.sanitize(raw, d.type(), hash -> imageAllowed(s, d, a, hash) || s.image(hash) != null && icons.test(hash));
        if (clean == null) return DocResult.fail(BoardStatus.INVALID);
        java.util.Map<UUID, DocumentLayer> before = new java.util.HashMap<>();
        for (DocumentLayer l : d.pages().get(page).layers) if (l.kind == DocumentLayer.Kind.STAMP) before.put(l.id, l);
        for (DocumentLayer l : clean.layers) {
            if (l.kind != DocumentLayer.Kind.STAMP) continue;
            DocumentLayer old = before.get(l.id);
            if (old != null && old.stampId != null && old.stampId.equals(l.stampId)) {
                l.applyStamp(old.stampDesign());
                continue;
            }
            br.com.closelook.document.StampDesign held = stamps.apply(l.stampId);
            if (held == null) return DocResult.fail(BoardStatus.NO_PERMISSION);
            l.applyStamp(held);
        }
        // Digitais: o nome vinculado só vale como prova se a administração o gravou. Uma digital verdadeira que já
        // estava na página continua verdadeira enquanto o nome não muda; a de um jogador é só ilustrativa.
        java.util.Map<UUID, DocumentLayer> prints = new java.util.HashMap<>();
        for (DocumentLayer l : d.pages().get(page).layers)
            if (l.kind == DocumentLayer.Kind.SPRITE && l.sprite != null && l.sprite.evidence()) prints.put(l.id, l);
        for (DocumentLayer l : clean.layers) {
            if (l.kind != DocumentLayer.Kind.SPRITE || l.sprite == null || !l.sprite.evidence()) continue;
            DocumentLayer old = prints.get(l.id);
            l.printReal = !l.printName.isEmpty() && (a.serverAdmin() || (old != null && old.printReal && old.printName.equals(l.printName)));
        }
        clean.keepOrigin(d.pages().get(page));
        // O número de notas do grupo só muda pela operação própria.
        clean.notes = d.pages().get(page).notes;
        for (DocumentLayer l : clean.layers) l.slot = clean.notes > 0 ? Math.min(l.slot, clean.notes - 1) : 0;
        d.pages().set(page, clean);
        return commit(s, d, a, "page_edited");
    }

    public static DocResult addPage(DocumentStorage s, DocAccess acc, Actor a, int after, int expectedRevision) {
        DocResult g = guard(acc, expectedRevision);
        if (g != null) return g;
        Document d = acc.document();
        if (d.pages().size() >= d.type().maxPages()) return DocResult.fail(BoardStatus.LIMIT_REACHED);
        int at = Math.max(0, Math.min(d.pages().size(), after + 1));
        d.pages().add(at, DocumentPage.blank());
        return commit(s, d, a, "page_added");
    }

    public static DocResult removePage(DocumentStorage s, DocAccess acc, Actor a, int index, int expectedRevision) {
        DocResult g = guard(acc, expectedRevision);
        if (g != null) return g;
        Document d = acc.document();
        if (index < 0 || index >= d.pages().size() || d.pages().size() <= 1) return DocResult.fail(BoardStatus.INVALID);
        d.pages().remove(index);
        return commit(s, d, a, "page_removed");
    }

    public static DocResult movePage(DocumentStorage s, DocAccess acc, Actor a, int index, int delta, int expectedRevision) {
        DocResult g = guard(acc, expectedRevision);
        if (g != null) return g;
        Document d = acc.document();
        int to = index + Integer.signum(delta);
        if (index < 0 || index >= d.pages().size() || to < 0 || to >= d.pages().size()) return DocResult.fail(BoardStatus.INVALID);
        d.pages().add(to, d.pages().remove(index));
        return commit(s, d, a, "page_moved");
    }

    public static DocResult setTitle(DocumentStorage s, DocAccess acc, Actor a, String title) {
        DocResult g = guard(acc, -1);
        if (g != null) return g;
        Document d = acc.document();
        String clean = DocumentRules.title(title);
        if (clean.equals(d.title())) return DocResult.ok(d);
        d.setTitle(clean);
        return commit(s, d, a, "renamed");
    }

    /** Acrescenta uma nota a um grupo de notas (até quatro por página). */
    public static DocResult addNote(DocumentStorage s, DocAccess acc, Actor a, int page, int expectedRevision) {
        DocResult g = guard(acc, expectedRevision);
        if (g != null) return g;
        Document d = acc.document();
        if (page < 0 || page >= d.pages().size()) return DocResult.fail(BoardStatus.INVALID);
        DocumentPage p = d.pages().get(page);
        if (!p.isNoteGroup()) return DocResult.fail(BoardStatus.INVALID);
        if (p.notes >= DocumentRules.MAX_NOTES) return DocResult.fail(BoardStatus.LIMIT_REACHED);
        p.notes++;
        return commit(s, d, a, "note_added");
    }

    /** Resultado de retirar uma nota: o grupo alterado e a nota nova, independente. */
    public record NoteResult(DocResult source, Document note) {
        public boolean ok() {
            return source.ok() && note != null;
        }
    }

    /**
     * Retira a nota {@code slot} de um grupo: o conteúdo vira uma nota pequena própria (documento novo do
     * jogador) e as notas restantes se reorganizam. O grupo precisa manter ao menos uma nota.
     */
    public static NoteResult takeNote(DocumentStorage s, int maxDocs, DocAccess acc, Actor a, int page, int slot, int expectedRevision) {
        DocResult g = guard(acc, expectedRevision);
        if (g != null) return new NoteResult(g, null);
        Document d = acc.document();
        if (page < 0 || page >= d.pages().size()) return new NoteResult(DocResult.fail(BoardStatus.INVALID), null);
        DocumentPage p = d.pages().get(page);
        if (!p.isNoteGroup() || slot < 0 || slot >= p.notes || p.notes <= 1)
            return new NoteResult(DocResult.fail(BoardStatus.INVALID), null);
        if (!a.serverAdmin() && s.countOwnedBy(a.id()) >= maxDocs) return new NoteResult(DocResult.fail(BoardStatus.LIMIT_REACHED), null);
        DocumentPage notePage = DocumentPage.noteGroup();
        for (java.util.Iterator<DocumentLayer> it = p.layers.iterator(); it.hasNext(); ) {
            DocumentLayer l = it.next();
            if (l.slot == slot) {
                DocumentLayer c = l.copy();
                c.slot = 0;
                notePage.layers.add(c);
                it.remove();
            } else if (l.slot > slot) {
                l.slot--;
            }
        }
        p.notes--;
        Document note = new Document(UUID.randomUUID(), DocumentType.SMALL_NOTE, d.title(), a.id(), a.name(), now());
        note.pages().add(notePage);
        commit(s, note, a, "note_taken_from");
        return new NoteResult(commit(s, d, a, "note_taken"), note);
    }

    /** Coloca as notas de uma nota pequena nas vagas livres do grupo (até quatro). */
    public static DocResult placeNote(DocumentStorage s, DocAccess acc, Actor a, int page, int expectedRevision, Document note) {
        DocResult g = guard(acc, expectedRevision);
        if (g != null) return g;
        Document d = acc.document();
        if (note == null || note.id().equals(d.id()) || !note.type().isNotes() || note.pages().isEmpty())
            return DocResult.fail(BoardStatus.INVALID);
        if (page < 0 || page >= d.pages().size()) return DocResult.fail(BoardStatus.INVALID);
        DocumentPage p = d.pages().get(page);
        DocumentPage src = note.pages().get(0);
        int count = Math.max(1, src.notes);
        if (!p.isNoteGroup()) return DocResult.fail(BoardStatus.INVALID);
        if (p.notes + count > DocumentRules.MAX_NOTES || p.layers.size() + src.layers.size() > DocumentRules.MAX_LAYERS)
            return DocResult.fail(BoardStatus.LIMIT_REACHED);
        DocumentPage result = p.copy();
        for (DocumentLayer l : src.layers) {
            DocumentLayer c = l.copy();
            c.id = UUID.randomUUID();
            c.slot = result.notes + Math.max(0, Math.min(count - 1, l.slot));
            result.layers.add(c);
        }
        result.notes += count;
        if (DocumentRules.bytes(result.save()) > DocumentRules.MAX_PAGE_BYTES) return DocResult.fail(BoardStatus.LIMIT_REACHED);
        d.pages().set(page, result);
        return commit(s, d, a, "note_placed");
    }

    /** Volta ao conteúdo de uma revisão anterior, registrando isso como uma revisão nova. */
    public static DocResult restore(DocumentStorage s, DocAccess acc, Actor a, int revision) {
        DocResult g = guard(acc, -1);
        if (g != null) return g;
        Document d = acc.document();
        DocumentRevision r = d.revision(revision);
        if (r == null) return DocResult.fail(BoardStatus.NOT_FOUND);
        if (r.number() == d.revision()) return DocResult.ok(d);
        d.pages().clear();
        d.pages().addAll(DocumentPage.copyAll(r.pages()));
        d.setTitle(r.title());
        return commit(s, d, a, "restored");
    }

    /**
     * Insere uma cópia de uma página (por exemplo, um grupo de notas) no fim de outro documento.
     * Exige leitura da origem e edição do destino.
     */
    /** Documento com algo escrito, desenhado ou colado em alguma página. */
    public static boolean hasContent(Document d) {
        for (var p : d.pages()) if (!p.layers.isEmpty() || p.book != null) return true;
        return false;
    }

    public static DocResult insertPage(DocumentStorage s, DocAccess source, DocAccess target, Actor a, int page) {
        if (source == null || source.document() == null || target == null || target.document() == null)
            return DocResult.fail(BoardStatus.NOT_FOUND);
        if (!source.read() || !target.edit()) return DocResult.fail(BoardStatus.NO_PERMISSION);
        Document src = source.document(), dst = target.document();
        if (src.id().equals(dst.id()) || page < 0 || page >= src.pages().size()) return DocResult.fail(BoardStatus.INVALID);
        if (dst.type() == DocumentType.PHOTO || dst.type().isNotes()) return DocResult.fail(BoardStatus.INVALID);
        if (dst.pages().size() >= dst.type().maxPages()) return DocResult.fail(BoardStatus.LIMIT_REACHED);
        dst.pages().add(src.pages().get(page).copy());
        return commit(s, dst, a, "page_inserted");
    }

    // ------------------------------------------------------------------ folhas arrancadas

    /** Folha que saiu de um livro importado: documento novo do jogador, com a página e os riscos como estavam. */
    public static DocResult bookPage(DocumentStorage s, int maxDocs, Actor a, String title, br.com.closelook.book.BookPage book,
                                     List<br.com.closelook.book.BookMark> marks, boolean cut) {
        if (a.editLocked()) return DocResult.fail(BoardStatus.NO_PERMISSION);
        if (!a.serverAdmin() && s.countOwnedBy(a.id()) >= maxDocs) return DocResult.fail(BoardStatus.LIMIT_REACHED);
        Document d = new Document(UUID.randomUUID(), DocumentType.BOOK_PAGE, DocumentRules.title(title), a.id(), a.name(), now());
        DocumentPage p = DocumentPage.blank();
        p.book = book;
        p.bookMarks = List.copyOf(marks);
        p.edge = cut ? DocumentPage.CUT : DocumentPage.TORN;
        d.pages().add(p);
        return commit(s, d, a, cut ? "page_cut" : "page_torn");
    }

    /**
     * Arranca (ou corta) a página {@code index}: ela sai do documento e vira uma folha solta igual. Pode quem edita ou
     * quem está com o papel na mão ({@code holding}); a última página e os papéis travados pela administração não saem.
     */
    public static NoteResult tearPage(DocumentStorage s, int maxDocs, DocAccess acc, Actor a, int index, int expectedRevision, boolean holding,
                                      boolean cut) {
        if (acc == null || acc.document() == null || !acc.read()) return new NoteResult(DocResult.fail(BoardStatus.NOT_FOUND), null);
        Document d = acc.document();
        if (a.editLocked() || !holding && !acc.edit() || (d.isEditLocked() || d.isArchived()) && !a.serverAdmin())
            return new NoteResult(DocResult.fail(BoardStatus.NO_PERMISSION), null);
        if (expectedRevision >= 0 && d.revision() != expectedRevision) return new NoteResult(DocResult.fail(BoardStatus.CONFLICT), null);
        if (index < 0 || index >= d.pages().size() || d.pages().size() <= 1) return new NoteResult(DocResult.fail(BoardStatus.INVALID), null);
        if (!a.serverAdmin() && s.countOwnedBy(a.id()) >= maxDocs) return new NoteResult(DocResult.fail(BoardStatus.LIMIT_REACHED), null);
        DocumentPage page = d.pages().remove(index);
        page.edge = cut ? DocumentPage.CUT : DocumentPage.TORN;
        // Uma folha de livro não é um livro: vira página solta, com o papel de antes.
        DocumentType type = d.type() == DocumentType.BOOK ? DocumentType.PRINTED_PAGE : d.type();
        if (type != d.type()) page.paper = d.type().name();
        Document out = new Document(UUID.randomUUID(), type, d.title(), a.id(), a.name(), now());
        out.pages().add(page);
        commit(s, out, a, cut ? "page_cut" : "page_torn");
        return new NoteResult(commit(s, d, a, cut ? "page_cut" : "page_torn"), out);
    }

    // ------------------------------------------------------------------ cópias

    /** Cópia independente: novo UUID, conteúdo atual da origem, linhagem registrada, histórico próprio. */
    public static DocResult copy(DocumentStorage s, int maxDocs, Document source, Actor a) {
        if (source == null) return DocResult.fail(BoardStatus.NOT_FOUND);
        if (!a.serverAdmin() && s.countOwnedBy(a.id()) >= maxDocs) return DocResult.fail(BoardStatus.LIMIT_REACHED);
        Document c = source.copyAs(UUID.randomUUID(), a.id(), a.name(), now());
        s.put(c);
        return DocResult.ok(c);
    }

    /**
     * Dá identidade à cópia fabricada na mesa de trabalho. Se a origem não existir mais ou o limite
     * for atingido, o item volta a ser papel em branco.
     */
    public static DocResult materializeCopy(DocumentStorage s, int maxDocs, ItemStack stack, Actor a) {
        UUID sourceId = DocumentItem.pendingCopyOf(stack);
        if (sourceId == null) return DocResult.fail(BoardStatus.INVALID);
        DocResult r = copy(s, maxDocs, s.get(sourceId), a);
        if (r.ok()) DocumentItem.bind(stack, r.document());
        else DocumentItem.clear(stack);
        return r;
    }
}
