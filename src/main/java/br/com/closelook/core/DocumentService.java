package br.com.closelook.core;

import br.com.closelook.board.BoardDelta;
import br.com.closelook.board.BoardResult;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.document.DocAccess;
import br.com.closelook.document.DocResult;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentLineage;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentRevision;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.DocumentView;
import br.com.closelook.network.packets.S2CDocumentGone;
import br.com.closelook.network.packets.S2CDocumentView;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lado servidor/rede do Document Engine: envia documentos a quem tem acesso, acompanha quem está
 * com cada documento aberto e propaga alterações (telas abertas, miniaturas no quadro e o cache
 * de título dos itens no inventário).
 */
public final class DocumentService {
    private record Viewing(UUID documentId, DocContext context) {
    }

    private static final Map<UUID, Viewing> VIEWERS = new ConcurrentHashMap<>();
    private static final int MAX_LISTED_COPIES = 8;

    private DocumentService() {
    }

    public static void untrack(UUID player) {
        VIEWERS.remove(player);
    }

    public static void clear() {
        VIEWERS.clear();
    }

    /** Abre (ou só prepara a miniatura de) um documento, se o jogador tiver acesso. */
    public static boolean open(ServerPlayer player, DocContext ctx, DocumentView.Mode mode) {
        DocAccess acc = DocumentAccess.resolve(player, ctx);
        if (!acc.read()) {
            if (mode != DocumentView.Mode.PREVIEW) InvestigationAccess.deny(player);
            return false;
        }
        Document d = acc.document();
        if (ctx.kind() == DocContext.Kind.ITEM) DocumentItem.bind(DocumentAccess.stackAt(player, ctx.slot()), d);
        if (ctx.kind() == DocContext.Kind.WORLD) WorldDocuments.refresh(player, ctx, d);
        if (ctx.kind() == DocContext.Kind.LETTER) br.com.closelook.item.LetterItem.bindContent(DocumentAccess.stackAt(player, ctx.slot()), d);
        if (ctx.kind() == DocContext.Kind.TYPEWRITER) {
            var be = DocumentAccess.typewriter(player, ctx);
            if (be != null) {
                ItemStack s = be.sheet().copy();
                DocumentItem.bind(s, d);
                be.setSheet(s);
            }
        }
        if (mode != DocumentView.Mode.PREVIEW) VIEWERS.put(player.getUUID(), new Viewing(d.id(), ctx));
        NetworkHandler.sendTo(player, new S2CDocumentView(view(player, acc, ctx, 0, mode)));
        return true;
    }

    /** Mostra uma revisão anterior (somente leitura). */
    public static void openRevision(ServerPlayer player, DocContext ctx, int number) {
        DocAccess acc = DocumentAccess.resolve(player, ctx);
        if (!acc.read()) {
            InvestigationAccess.deny(player);
            return;
        }
        if (acc.document().revision(number) == null) {
            player.displayClientMessage(Component.translatable(BoardStatus.NOT_FOUND.translationKey()), true);
            return;
        }
        NetworkHandler.sendTo(player, new S2CDocumentView(view(player, acc, ctx, number, DocumentView.Mode.OPEN)));
    }

    public static DocumentView view(ServerPlayer player, DocAccess acc, DocContext ctx, int shownRevision, DocumentView.Mode mode) {
        SharingManager.Actor viewer = SharingManager.Actor.of(InvestigationStorage.get(player.server), player);
        return view(player.server, acc, ctx, shownRevision, mode, viewer, ExternalService.canManageBoard(player, ctx));
    }

    public static DocumentView view(MinecraftServer server, DocAccess acc, DocContext ctx, int shownRevision, DocumentView.Mode mode,
                                    SharingManager.Actor viewer, boolean boardManage) {
        Document d = acc.document();
        DocumentStorage docs = DocumentStorage.get(server);
        List<DocumentPage> pages = d.pages();
        if (shownRevision > 0) {
            DocumentRevision r = d.revision(shownRevision);
            if (r != null) pages = r.pages();
            else shownRevision = 0;
        }
        List<DocumentView.RevisionLine> revs = new ArrayList<>();
        if (mode != DocumentView.Mode.PREVIEW)
            for (DocumentRevision r : d.revisions())
                revs.add(new DocumentView.RevisionLine(r.number(), r.authorName(), r.time(), r.action()));
        List<String> copies = new ArrayList<>();
        List<DocumentStorage.Entry> children = mode == DocumentView.Mode.PREVIEW ? List.of() : docs.childrenOf(d.id());
        for (DocumentStorage.Entry e : children) {
            if (copies.size() >= MAX_LISTED_COPIES) break;
            String owner = e.owner() == null ? "" : InvestigationStorage.get(server).player(e.owner()).lastKnownName();
            copies.add(e.title() + (owner.isEmpty() ? "" : " — " + owner));
        }
        DocumentLineage l = d.lineage();
        DocumentView.Lineage lineage;
        if (l == null) {
            lineage = new DocumentView.Lineage("", false, "", 0, 0, "", 0L, copies, children.size());
        } else {
            DocumentStorage.Entry parent = docs.entry(l.parent()), root = docs.entry(l.root());
            lineage = new DocumentView.Lineage(parent != null ? parent.title() : l.parentTitle(), parent != null,
                    root != null ? root.title() : "", l.generation(), l.sourceRevision(), l.copiedByName(), l.copiedAt(),
                    copies, children.size());
        }
        DocumentView.Source source = null;
        if (d.source() != null) {
            var src = d.source();
            boolean stored = src.storedItem() != null;
            boolean retrieve = stored && viewer != null && !viewer.editLocked()
                    && (viewer.serverAdmin() || d.isOwner(viewer.id()) || boardManage);
            source = new DocumentView.Source(src.kind().name(), src.adapter(), src.level().name(), src.itemId(), src.author(),
                    mode == DocumentView.Mode.PREVIEW ? List.of() : src.rawPages(), stored, retrieve);
        }
        return new DocumentView(d.id(), d.type(), d.title(), d.state(), d.ownerName(), d.revision(), d.modifiedAt(),
                pages, acc.edit(), ctx, revs, lineage, shownRevision, mode, source,
                ctx.kind() == DocContext.Kind.WORLD && viewer != null && WorldDocuments.canTake(server, ctx, viewer, d),
                (d.isOfficial() ? DocumentView.OFFICIAL : 0) | (d.isEditLocked() ? DocumentView.EDIT_LOCKED : 0)
                        | (d.isArchived() ? DocumentView.ARCHIVED : 0), shownRevision > 0 ? List.of() : List.copyOf(d.attachments()));
    }

    /** Cópia pendente (vinda da mesa de trabalho) ganha identidade própria. */
    public static void materialize(ServerPlayer player, ItemStack stack) {
        DocumentStorage docs = DocumentStorage.get(player.server);
        SharingManager.Actor actor = SharingManager.Actor.of(InvestigationStorage.get(player.server), player);
        // Por segurança, cada exemplar da pilha recebe um documento próprio.
        while (stack.getCount() > 1) {
            ItemStack extra = stack.split(1);
            DocResult r = DocumentManager.materializeCopy(docs, DocumentManager.maxDocuments(), extra, actor);
            if (!player.getInventory().add(extra)) player.drop(extra, false);
            if (!r.ok()) break;
        }
        DocResult r = DocumentManager.materializeCopy(docs, DocumentManager.maxDocuments(), stack, actor);
        if (r.ok()) {
            player.displayClientMessage(Component.translatable("closelook.document.copied", r.document().title()), true);
        } else {
            player.displayClientMessage(Component.translatable("closelook.document.copy_failed",
                    Component.translatable(r.status().translationKey())), false);
        }
    }

    /**
     * Propaga a alteração de um documento: reenvia às telas abertas (fechando a de quem perdeu o
     * acesso), atualiza os elementos do quadro que o referenciam e o cache dos itens online.
     */
    public static void changed(MinecraftServer server, Document d, UUID actor) {
        for (Map.Entry<UUID, BoardDelta> e : BoardManager.syncDocument(InvestigationStorage.get(server), d).entrySet())
            InvestigationSync.boardChanged(server, e.getKey(), e.getValue(), actor);
        for (Map.Entry<UUID, Viewing> e : new ArrayList<>(VIEWERS.entrySet())) {
            if (!e.getValue().documentId().equals(d.id())) continue;
            ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
            if (player == null) {
                VIEWERS.remove(e.getKey());
                continue;
            }
            DocAccess acc = DocumentAccess.resolve(player, e.getValue().context());
            if (!acc.read() || !acc.document().id().equals(d.id())) {
                VIEWERS.remove(e.getKey());
                NetworkHandler.sendTo(player, new S2CDocumentGone(d.id()));
                continue;
            }
            NetworkHandler.sendTo(player, new S2CDocumentView(view(player, acc, e.getValue().context(), 0, DocumentView.Mode.REFRESH)));
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                if (DocumentItem.isDocument(s) && d.id().equals(DocumentItem.documentId(s))) DocumentItem.bind(s, d);
                else if (s.getItem() instanceof br.com.closelook.item.LetterItem) br.com.closelook.item.LetterItem.bindContent(s, d);
            }
        }
    }

    /** Resultado de uma operação: sucesso propaga; falha avisa e reenvia o estado autoritativo. */
    public static void reply(ServerPlayer player, DocContext ctx, DocResult r) {
        if (r.ok()) {
            changed(player.server, r.document(), player.getUUID());
            return;
        }
        player.displayClientMessage(Component.translatable(r.status().translationKey()), true);
        DocAccess acc = DocumentAccess.resolve(player, ctx);
        if (acc.read())
            NetworkHandler.sendTo(player, new S2CDocumentView(view(player, acc, ctx, 0, DocumentView.Mode.REFRESH)));
    }

    /** Retira uma nota do grupo e entrega a nota nova ao jogador como item. */
    public static void takeNote(ServerPlayer player, DocContext ctx, int page, int slot, int revision) {
        DocumentStorage docs = DocumentStorage.get(player.server);
        SharingManager.Actor actor = SharingManager.Actor.of(InvestigationStorage.get(player.server), player);
        DocumentManager.NoteResult r = DocumentManager.takeNote(docs, DocumentManager.maxDocuments(), DocumentAccess.resolve(player, ctx),
                actor, page, slot, revision);
        if (!r.ok()) {
            reply(player, ctx, r.source());
            return;
        }
        ItemStack item = new ItemStack(br.com.closelook.registry.ModItems.DOCUMENT.get());
        DocumentItem.bind(item, r.note());
        if (!player.getInventory().add(item)) player.drop(item, false);
        player.displayClientMessage(Component.translatable("closelook.document.note_taken"), true);
        reply(player, ctx, r.source());
    }

    /** O papel está com o jogador (na mão ou no inventário), não só à vista. */
    private static boolean holding(DocContext ctx) {
        return ctx.kind() == DocContext.Kind.ITEM || ctx.kind() == DocContext.Kind.LETTER;
    }

    /** Arranca a página (ou corta, com tesoura ao alcance) e entrega a folha solta. */
    public static void tearPage(ServerPlayer player, DocContext ctx, int page, int revision) {
        DocumentStorage docs = DocumentStorage.get(player.server);
        SharingManager.Actor actor = SharingManager.Actor.of(InvestigationStorage.get(player.server), player);
        boolean cut = DeskTools.hasScissors(player);
        DocumentManager.NoteResult r = DocumentManager.tearPage(docs, DocumentManager.maxDocuments(), DocumentAccess.resolve(player, ctx), actor,
                page, revision, holding(ctx), cut);
        if (r.ok()) BookService.give(player, r.note(), cut);
        reply(player, ctx, r.source());
    }

    /** Prende ao papel a amostra (ou lâmina) do slot; até {@link Document#MAX_ATTACHMENTS} por papel. */
    public static void attachSample(ServerPlayer player, DocContext ctx, int slot) {
        DocAccess acc = DocumentAccess.resolve(player, ctx);
        ItemStack s = DocumentAccess.stackAt(player, slot);
        if (!canAttach(player, ctx, acc) || acc.document().attachments().size() >= Document.MAX_ATTACHMENTS || !br.com.closelook.lab.Lab.attachable(s)) {
            reply(player, ctx, DocResult.fail(BoardStatus.INVALID));
            return;
        }
        acc.document().attachments().add(s.split(1).save(new net.minecraft.nbt.CompoundTag()));
        DocumentStorage.get(player.server).put(acc.document());
        changed(player.server, acc.document(), player.getUUID());
    }

    /** Solta a amostra presa e devolve ao jogador. */
    public static void detachSample(ServerPlayer player, DocContext ctx, int index) {
        DocAccess acc = DocumentAccess.resolve(player, ctx);
        if (!canAttach(player, ctx, acc) || index < 0 || index >= acc.document().attachments().size()) {
            reply(player, ctx, DocResult.fail(BoardStatus.NO_PERMISSION));
            return;
        }
        ItemStack s = ItemStack.of(acc.document().attachments().remove(index));
        DocumentStorage.get(player.server).put(acc.document());
        if (!s.isEmpty() && !player.getInventory().add(s)) player.drop(s, false);
        changed(player.server, acc.document(), player.getUUID());
    }

    /**
     * Risca a página. Vale para qualquer papel, nota, laudo ou fichário (fotografias não) de quem está com ele na mão ou
     * pode editar, com a ferramenta no inventário ou na mesa. Não cria revisão: o risco é de quem lê, não do texto.
     */
    public static void stroke(ServerPlayer player, DocContext ctx, int page, br.com.closelook.document.PageStroke s) {
        DocAccess acc = DocumentAccess.resolve(player, ctx);
        if (!canAttach(player, ctx, acc) || acc.document().type() == br.com.closelook.document.DocumentType.PHOTO
                || page < 0 || page >= acc.document().pages().size()) return;
        if (!DeskTools.hasTool(player, s.tool())) {
            player.displayClientMessage(Component.translatable("closelook.book.no_tool"), true);
            return;
        }
        var type = acc.document().type();
        var p = acc.document().pages().get(page);
        s = s.clean(type.pageWidth(), type.pageHeight());
        if (s == null || p.strokes.size() >= br.com.closelook.document.PageStroke.MAX_PER_PAGE) return;
        List<br.com.closelook.document.PageStroke> all = new ArrayList<>(p.strokes);
        all.add(s);
        strokes(player, acc, p, all);
    }

    public static void eraseStroke(ServerPlayer player, DocContext ctx, int page, int index) {
        DocAccess acc = DocumentAccess.resolve(player, ctx);
        if (!canAttach(player, ctx, acc) || page < 0 || page >= acc.document().pages().size()) return;
        var p = acc.document().pages().get(page);
        if (index < 0 || index >= p.strokes.size()) return;
        List<br.com.closelook.document.PageStroke> all = new ArrayList<>(p.strokes);
        all.remove(index);
        strokes(player, acc, p, all);
    }

    private static void strokes(ServerPlayer player, DocAccess acc, br.com.closelook.document.DocumentPage p, List<br.com.closelook.document.PageStroke> all) {
        p.strokes = List.copyOf(all);
        DocumentStorage.get(player.server).put(acc.document());
        changed(player.server, acc.document(), player.getUUID());
    }

    private static boolean canAttach(ServerPlayer player, DocContext ctx, DocAccess acc) {
        SharingManager.Actor actor = SharingManager.Actor.of(InvestigationStorage.get(player.server), player);
        return acc.read() && acc.document() != null && !actor.editLocked() && (holding(ctx) || acc.edit());
    }

    /** Coloca no grupo a nota pequena do slot {@code invSlot}; o item é consumido. */
    public static void placeNote(ServerPlayer player, DocContext ctx, int page, int invSlot, int revision) {
        DocumentStorage docs = DocumentStorage.get(player.server);
        SharingManager.Actor actor = SharingManager.Actor.of(InvestigationStorage.get(player.server), player);
        ItemStack stack = DocumentAccess.stackAt(player, invSlot);
        UUID noteId = stack == null ? null : DocumentItem.documentId(stack);
        Document note = noteId == null ? null : docs.get(noteId);
        // Quem coloca precisa poder ler a nota que está entregando (é dele ou a recebeu).
        DocResult r = note == null ? DocResult.fail(BoardStatus.NOT_FOUND)
                : DocumentManager.placeNote(docs, DocumentAccess.resolve(player, ctx), actor, page, revision, note);
        if (r.ok()) {
            stack.shrink(1);
            player.displayClientMessage(Component.translatable("closelook.document.note_placed"), true);
        }
        reply(player, ctx, r);
    }

    /** Anexa ao quadro, depois de validado, e avisa quem estiver vendo. */
    public static void boardResult(ServerPlayer player, UUID investigationId, BoardResult r) {
        if (r.status().ok()) InvestigationSync.boardChanged(player.server, investigationId, r.delta(), player.getUUID());
        else player.displayClientMessage(Component.translatable(r.status().translationKey()), true);
    }
}
