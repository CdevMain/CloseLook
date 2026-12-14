package br.com.closelook.client.document;

import br.com.closelook.client.board.ContextMenu;

import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.screen.BoardScreen;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentRules;
import br.com.closelook.document.DocumentState;
import br.com.closelook.document.DocumentType;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.DocumentView;
import br.com.closelook.network.packets.C2SCloseDocument;
import br.com.closelook.network.packets.C2SDocumentOp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Leitor de documentos: páginas, informações (tipo, estado, dono, revisão), linhagem das cópias e
 * revisões anteriores (somente leitura, com opção de restaurar). Com permissão de edição: título,
 * páginas, notas, editor visual e inserção da página em outro documento.
 * Clicar na página amplia (fotografias inclusive). Aberto pelo quadro, volta ao quadro preservado.
 */
public class DocumentScreen extends Screen implements BoardChild {
    private static final int LEFT_W = 132, RIGHT_W = 112, ROW = 11;
    private final Screen parent;
    private DocumentView current;
    /** Revisão anterior sendo vista (null = conteúdo atual). */
    private DocumentView revision;
    private int page;
    private br.com.closelook.client.board.ContextMenu noteMenu;
    private boolean zoomed;
    private int revScroll;
    private String titleDraft;
    private int revListY, revListH;
    /**
     * Modo leitor: documentos do próprio jogador abrem só com o papel na tela e um botão de editar; o botão
     * mostra o painel completo (título, revisões, ações).
     */
    private boolean reading;

    /** Documento aberto no momento (continua ativo enquanto telas filhas, como o editor, estão na frente). */
    private static DocumentScreen active;

    public static DocumentScreen active(UUID id) {
        return active != null && active.current.id().equals(id) ? active : null;
    }

    public static void forget() {
        active = null;
    }

    private static UUID pendingDoc;
    private static int pendingPage;

    /** A próxima abertura deste documento começa na página {@code page} (leitura da pasta como livro). */
    public static void openAtPage(UUID document, int page) {
        pendingDoc = document;
        pendingPage = page;
    }

    public DocumentScreen(DocumentView view, Screen parent) {
        super(Component.translatable("closelook.screen.document.title"));
        this.parent = parent;
        this.current = view;
        if (view.id().equals(pendingDoc)) page = Math.max(0, Math.min(pendingPage, view.pages().size() - 1));
        pendingDoc = null;
        this.titleDraft = view.title();
        this.reading = mine(view);
        active = this;
    }

    private static boolean mine(DocumentView view) {
        var p = Minecraft.getInstance().player;
        return p != null && view.canEdit() && p.getGameProfile().getName().equals(view.ownerName());
    }

    /** O servidor avisou que o destino de "copiar para…" já tem conteúdo: pergunta antes de adicionar. */
    public static void confirmInsert(int page, int targetSlot, String targetTitle) {
        DocumentScreen screen = active;
        Minecraft mc = Minecraft.getInstance();
        if (screen == null) return;
        mc.setScreen(new ConfirmScreen(ok -> {
            mc.setScreen(screen);
            if (ok) screen.send(C2SDocumentOp.insertInto(screen.ctx(), page, targetSlot, true));
        }, Component.translatable("closelook.document.confirm.insert"),
                Component.translatable("closelook.document.confirm.insert_detail", displayTitle(targetTitle, DocumentType.CUSTOM))));
    }

    public UUID documentId() {
        return current.id();
    }

    public DocumentView view() {
        return current;
    }

    @Override
    public BoardScreen board() {
        return SlotPickScreen.boardOf(parent);
    }

    private DocumentView shown() {
        return revision != null ? revision : current;
    }

    private boolean editable() {
        return revision == null && current.canEdit();
    }

    public static String displayTitle(String title, DocumentType type) {
        return title == null || title.isBlank() ? Component.translatable(type.translationKey()).getString() : title;
    }

    /** Nova versão do servidor: revisão anterior vai para o modo revisão; o resto atualiza o atual. */
    public void update(DocumentView view) {
        if (view.isRevision()) {
            revision = view;
            page = 0;
        } else {
            boolean renamed = !view.title().equals(current.title());
            current = view;
            if (renamed || !current.canEdit()) titleDraft = view.title();
        }
        page = Math.max(0, Math.min(page, shown().pages().size() - 1));
        rebuildWidgets();
    }

    /** Lente da lupa ligada (só com uma lupa no inventário). */
    private boolean lens;

    /** Botões da lupa: lente e comparar (escolhe outro documento do inventário para ver lado a lado). */
    private void addMagnifierButtons(int x, int y, int w) {
        if (!Magnifier.available()) {
            lens = false;
            return;
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(lens ? "closelook.magnifier.off" : "closelook.magnifier.on"), b -> {
            lens = !lens;
            rebuildWidgets();
        }).bounds(x, y, w, 18).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.magnifier.compare"), b -> {
            DocumentView v = shown();
            int leftPage = page;
            DocContext leftCtx = ctx();
            minecraft.setScreen(new SlotPickScreen(this, Component.translatable("closelook.magnifier.compare"),
                    Component.translatable("closelook.compare.hint"), st -> DocumentItem.documentId(st) != null, slot -> {
                ItemStack st = minecraft.player.getInventory().getItem(slot);
                UUID other = DocumentItem.documentId(st);
                if (other != null) minecraft.setScreen(new CompareScreen(this, v, leftPage, leftCtx, other, DocContext.item(slot)));
            }));
        }).bounds(x, y + 21, w, 18).build());
    }

    private void send(C2SDocumentOp op) {
        NetworkHandler.sendToServer(op);
    }

    private DocContext ctx() {
        return current.context();
    }

    @Override
    protected void init() {
        if (reading) {
            initReader();
            return;
        }
        int rx = width - RIGHT_W + 4, bw = RIGHT_W - 12, y = 30;
        List<Button> buttons = new ArrayList<>();
        DocumentPage p = shown().pages().isEmpty() ? null : shown().pages().get(page);
        if (revision != null) {
            if (current.canEdit()) buttons.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.restore_revision"), b ->
                    minecraft.setScreen(new ConfirmScreen(ok -> {
                        if (ok) {
                            send(C2SDocumentOp.revision(ctx(), C2SDocumentOp.Op.RESTORE, revision.shownRevision()));
                            revision = null;
                        }
                        minecraft.setScreen(this);
                    }, Component.translatable("closelook.document.confirm.restore", revision.shownRevision()),
                            Component.translatable("closelook.document.confirm.restore_detail")))).build());
            buttons.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.back_to_current"), b -> {
                revision = null;
                page = Math.min(page, current.pages().size() - 1);
                rebuildWidgets();
            }).build());
        } else if (current.canEdit()) {
            buttons.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.edit_page"),
                    b -> minecraft.setScreen(new DocumentEditorScreen(this, current, page))).build());
            DocumentType t = current.type();
            if (current.pages().size() < t.maxPages())
                buttons.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.add_page"), b ->
                        send(C2SDocumentOp.pageOp(ctx(), C2SDocumentOp.Op.ADD_PAGE, page, current.revision(), 0))).build());
            if (current.pages().size() > 1) {
                buttons.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.remove_page"), b ->
                        minecraft.setScreen(new ConfirmScreen(ok -> {
                            if (ok) send(C2SDocumentOp.pageOp(ctx(), C2SDocumentOp.Op.REMOVE_PAGE, page, current.revision(), 0));
                            minecraft.setScreen(this);
                        }, Component.translatable("closelook.document.confirm.remove_page", page + 1),
                                Component.translatable("closelook.document.confirm.remove_page_detail")))).build());
                if (page > 0) buttons.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.page_earlier"), b -> {
                    send(C2SDocumentOp.pageOp(ctx(), C2SDocumentOp.Op.MOVE_PAGE, page, current.revision(), -1));
                    page--;
                }).build());
                if (page < current.pages().size() - 1)
                    buttons.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.page_later"), b -> {
                        send(C2SDocumentOp.pageOp(ctx(), C2SDocumentOp.Op.MOVE_PAGE, page, current.revision(), 1));
                        page++;
                    }).build());
            }
            if (p != null && p.isNoteGroup() && p.notes < DocumentRules.MAX_NOTES) {
                buttons.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.add_note_to_group"), b ->
                        send(C2SDocumentOp.pageOp(ctx(), C2SDocumentOp.Op.ADD_NOTE, page, current.revision(), 0))).build());
                // Coloca uma nota pequena do inventário numa vaga livre do grupo (o item é consumido).
                buttons.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.place_note"), b -> minecraft.setScreen(new SlotPickScreen(this,
                        Component.translatable("closelook.button.place_note"), Component.translatable("closelook.screen.place_note.hint"),
                        s -> DocumentItem.documentId(s) != null && DocumentItem.cachedType(s) == DocumentType.SMALL_NOTE
                                && !current.id().equals(DocumentItem.documentId(s)),
                        slot -> send(C2SDocumentOp.placeNote(ctx(), page, current.revision(), slot))))).build());
            }
            if (p != null && p.isNoteGroup() && p.notes > 1) {
                int notes = p.notes;
                buttons.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.take_note"), b -> {
                    noteMenu = new ContextMenu();
                    for (int s = 0; s < notes; s++) {
                        int slot = s;
                        noteMenu.add(Component.translatable("closelook.document.note_n", s + 1),
                                () -> send(C2SDocumentOp.takeNote(ctx(), page, current.revision(), slot)));
                    }
                    noteMenu.open(font, b.getX() + b.getWidth(), b.getY(), width, height);
                }).build());
            }
        }
        DocumentView.Source src = current.source();
        if (revision == null && OriginalBookScreen.canOpen(current))
            buttons.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.original_reader"),
                    b -> minecraft.setScreen(new OriginalBookScreen(current, parent))).build());
        if (revision == null && src != null && src.hasStoredItem() && src.canRetrieve())
            buttons.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.retrieve_item"),
                    b -> send(C2SDocumentOp.retrieveItem(ctx()))).build());
        if (revision == null && current.canTake())
            buttons.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.take_from_world"), b -> {
                DocContext c = current.context();
                onClose();
                NetworkHandler.sendToServer(new br.com.closelook.network.packets.C2SWorldDocOp(c.investigationId(), c.elementId(),
                        br.com.closelook.network.packets.C2SWorldDocOp.Op.TAKE));
            }).build());
        if (revision == null && p != null) {
            // Leva uma cópia desta página (ex.: o grupo de notas) para outro documento do inventário.
            buttons.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(p.isNoteGroup() ? "closelook.button.insert_notes"
                    : "closelook.button.insert_page"), b -> minecraft.setScreen(new SlotPickScreen(this,
                    Component.translatable("closelook.screen.insert.title"), Component.translatable("closelook.screen.insert.hint"),
                    this::validTarget, slot -> send(C2SDocumentOp.insertInto(ctx(), page, slot))))).build());
        }
        for (Button b : buttons) {
            b.setX(rx);
            b.setY(y);
            b.setWidth(bw);
            b.setHeight(18);
            addRenderableWidget(b);
            y += 21;
        }
        if (canTear()) {
            addTearButton(rx, y, bw);
            y += 21;
        }
        y = addSampleButton(rx, y, bw);
        y = addStrokeTools(rx, y);
        addMagnifierButtons(rx, Math.max(y + 4, height - 74), bw);
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.back"), b -> onClose())
                .bounds(rx, height - 26, bw, 20).build());

        int pages = shown().pages().size();
        int cx = LEFT_W + (width - LEFT_W - RIGHT_W) / 2;
        if (pages > 1) {
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("◀"), b -> {
                page = Math.max(0, page - 1);
                rebuildWidgets();
            }).bounds(cx - 52, height - 24, 20, 18).build()).active = page > 0;
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("▶"), b -> {
                page = Math.min(pages - 1, page + 1);
                rebuildWidgets();
            }).bounds(cx + 32, height - 24, 20, 18).build()).active = page < pages - 1;
        }

        int ly = 30;
        if (editable()) {
            EditBox box = new EditBox(font, 8, ly + 10, LEFT_W - 16, 16, Component.translatable("closelook.field.title"));
            box.setMaxLength(DocumentRules.MAX_TITLE);
            box.setValue(titleDraft);
            box.setResponder(s -> titleDraft = s);
            addRenderableWidget(box);
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.save_title"), b ->
                    send(C2SDocumentOp.setTitle(ctx(), titleDraft))).bounds(8, ly + 29, LEFT_W - 16, 16).build());
        }
    }

    /** Leitor: só o papel, setas de página e o botão de editar no canto. */
    private void initReader() {
        String label = "✎ " + Component.translatable("closelook.button.edit").getString();
        int bw = font.width(label) + 12;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal(label), b -> {
            reading = false;
            rebuildWidgets();
        }).bounds(width - bw - 6, 6, bw, 18).build());
        addMagnifierButtons(6, 6, 80);
        int ty = 50;
        if (canTear()) {
            addTearButton(6, ty, 80);
            ty += 21;
        }
        ty = addSampleButton(6, ty, 80);
        addStrokeTools(6, ty + 2);
        int pages = shown().pages().size();
        if (pages > 1) {
            int cx = width / 2;
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("◀"), b -> {
                page = Math.max(0, page - 1);
                rebuildWidgets();
            }).bounds(cx - 52, height - 24, 20, 18).build()).active = page > 0;
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("▶"), b -> {
                page = Math.min(pages - 1, page + 1);
                rebuildWidgets();
            }).bounds(cx + 32, height - 24, 20, 18).build()).active = page < pages - 1;
        }
    }

    /** Arrancar folha: em qualquer papel com mais de uma página, para quem está com ele (ou pode editar). */
    private boolean canTear() {
        if (revision != null || current.pages().size() < 2 || (current.flags() & (DocumentView.EDIT_LOCKED | DocumentView.ARCHIVED)) != 0) return false;
        return holding() || current.canEdit();
    }

    private boolean holding() {
        var k = ctx().kind();
        return k == DocContext.Kind.ITEM || k == DocContext.Kind.LETTER;
    }

    private void addTearButton(int x, int y, int w) {
        boolean cut = br.com.closelook.core.DeskTools.hasScissors(minecraft.player);
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(cut ? "closelook.button.cut_page"
                : "closelook.button.tear_page"), b -> minecraft.setScreen(new ConfirmScreen(ok -> {
            minecraft.setScreen(this);
            if (ok) send(C2SDocumentOp.pageOp(ctx(), C2SDocumentOp.Op.TEAR_PAGE, page, current.revision(), 0));
        }, Component.translatable(cut ? "closelook.page.cut_confirm" : "closelook.page.tear_confirm", page + 1),
                Component.translatable("closelook.page.confirm_note")))).bounds(x, y, w, 18).build());
    }

    /** Prender uma amostra do inventário ao papel (para soltar, clica-se na própria amostra). */
    private int addSampleButton(int x, int y, int w) {
        if (revision != null || !holding() && !current.canEdit()) return y;
        if (current.attachments().size() >= br.com.closelook.document.Document.MAX_ATTACHMENTS) return y;
        boolean any = false;
        for (ItemStack s : minecraft.player.getInventory().items) if (br.com.closelook.lab.Lab.attachable(s)) any = true;
        if (!any) return y;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.attach_sample"), b ->
                minecraft.setScreen(new SlotPickScreen(this, Component.translatable("closelook.button.attach_sample"),
                        Component.translatable("closelook.sample.attach_hint"), br.com.closelook.lab.Lab::attachable,
                        slot -> send(C2SDocumentOp.attachSample(ctx(), slot))))).bounds(x, y, w, 18).build());
        return y + 21;
    }

    /** Lápis, caneta e marca-texto. */
    private final StrokeTools strokes = new StrokeTools();
    private String strokeTools = "";

    private boolean canStroke() {
        return revision == null && current.type() != DocumentType.PHOTO && !current.pages().isEmpty() && (holding() || current.canEdit());
    }

    private int addStrokeTools(int x, int y) {
        strokeTools = StrokeTools.available();
        if (canStroke()) return strokes.init(x, y, this::addRenderableWidget, this::rebuildWidgets);
        strokes.none();
        return y;
    }

    /** Ponto da tela na página aberta. */
    private float[] onPage(double mx, double my) {
        int[] r = pageRect(shown().type());
        float s = r[2] / (float) shown().type().pageWidth();
        return new float[]{(float) (mx - r[0]) / s, (float) (my - r[1]) / s};
    }

    private boolean overPage(double mx, double my) {
        int[] r = pageRect(shown().type());
        return CloseLookUi.inside(mx, my, r[0], r[1], r[2], r[3]);
    }

    private boolean pressStroke(double mx, double my, int button) {
        if (!canStroke() || !strokes.active()) return false;
        if (!zoomed && strokes.clickSwatch(mx, my)) return true;
        if (!overPage(mx, my)) return false;
        float[] p = onPage(mx, my);
        return strokes.press(current.pages().get(page), p[0], p[1], button, i -> send(C2SDocumentOp.eraseStroke(ctx(), page, i)));
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        float[] p = onPage(mx, my);
        return button == 0 && strokes.drag(p[0], p[1]) || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        var s = button == 0 ? strokes.release() : null;
        if (s == null) return super.mouseReleased(mx, my, button);
        strokes.sound();
        // aparece na hora; o servidor confirma logo em seguida
        DocumentPage p = current.pages().get(page);
        List<br.com.closelook.document.PageStroke> all = new ArrayList<>(p.strokes);
        all.add(s);
        p.strokes = all;
        send(C2SDocumentOp.stroke(ctx(), page, s));
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (!StrokeTools.available().equals(strokeTools)) rebuildWidgets();
    }

    /** As amostras presas, empilhadas no canto de baixo da folha e saindo um pouco dela. */
    private final PinnedSamples samples = new PinnedSamples();
    private int mouseX, mouseY;

    private boolean canDetach() {
        return revision == null && !zoomed && (holding() || current.canEdit());
    }

    private void renderSample(GuiGraphics g, DocumentView v, int[] r) {
        samples.render(g, font, v.attachments(), r, mouseX, mouseY, canDetach());
    }

    private boolean validTarget(ItemStack stack) {
        UUID id = DocumentItem.documentId(stack);
        DocumentType t = DocumentItem.cachedType(stack);
        return id != null && !id.equals(current.id()) && t != null && t != DocumentType.PHOTO && !t.isNotes();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        mouseX = mx;
        mouseY = my;
        g.fill(0, 0, width, height, 0xE0141210);
        DocumentView v = shown();
        if (reading) {
            renderPage(g, v);
            renderLens(g, v, mx, my);
            if (v.pages().size() > 1) {
                String n = (page + 1) + " / " + v.pages().size();
                g.drawString(font, n, width / 2 - font.width(n) / 2, height - 19, CloseLookUi.LABEL, false);
            }
            super.render(g, mx, my, pt);
            return;
        }
        // Cabeçalho
        g.fill(0, 0, width, 24, CloseLookUi.FOLDER_TAB);
        g.fill(0, 24, width, 25, CloseLookUi.ACCENT);
        String head = displayTitle(v.title(), v.type());
        g.drawString(font, CloseLookUi.ellipsize(font, head, width - 200), 8, 8, CloseLookUi.PAPER, false);
        String saved = Component.translatable("closelook.document.revision_n", current.revision()).getString();
        g.drawString(font, saved, width - 8 - font.width(saved), 8, CloseLookUi.MUTED, false);

        if (!zoomed) renderInfo(g, mx, my);
        renderPage(g, v);
        renderLens(g, v, mx, my);
        if (revision != null) {
            String banner = Component.translatable("closelook.document.viewing_revision", revision.shownRevision()).getString();
            int bw = font.width(banner) + 16, bx = LEFT_W + (width - LEFT_W - RIGHT_W - bw) / 2;
            g.fill(bx, 28, bx + bw, 42, 0xE0B0322A);
            g.drawString(font, banner, bx + 8, 31, 0xFFFFFFFF, false);
        }
        if (v.pages().size() > 1) {
            String n = (page + 1) + " / " + v.pages().size();
            int cx = LEFT_W + (width - LEFT_W - RIGHT_W) / 2;
            g.drawString(font, n, cx - font.width(n) / 2, height - 19, CloseLookUi.LABEL, false);
        }
        if (!zoomed) super.render(g, mx, my, pt);
        if (noteMenu != null && !zoomed) noteMenu.render(g, font, mx, my);
        else g.drawString(font, Component.translatable("closelook.document.zoom_hint"), 8, height - 14, CloseLookUi.MUTED, false);
    }

    private int[] pageRect(DocumentType type) {
        boolean full = zoomed || reading;
        int x0 = full ? 8 : LEFT_W + 8, x1 = full ? width - 8 : width - RIGHT_W - 8;
        int y0 = reading ? 28 : 30, y1 = height - 30;
        float s = Math.min((x1 - x0) / (float) type.pageWidth(), (y1 - y0) / (float) type.pageHeight());
        int w = Math.round(type.pageWidth() * s), h = Math.round(type.pageHeight() * s);
        return new int[]{x0 + (x1 - x0 - w) / 2, y0 + (y1 - y0 - h) / 2, w, h};
    }

    private void renderPage(GuiGraphics g, DocumentView v) {
        if (v.pages().isEmpty()) return;
        int[] r = pageRect(v.type());
        float s = r[2] / (float) v.type().pageWidth();
        g.fill(r[0] + 3, r[1] + 3, r[0] + r[2] + 3, r[1] + r[3] + 3, 0x70000000);
        g.enableScissor(r[0], r[1], r[0] + r[2], r[1] + r[3]);
        g.pose().pushPose();
        g.pose().translate(r[0], r[1], 0);
        g.pose().scale(s, s, 1);
        DocumentRenderer.drawPage(g, v.type(), v.pages().get(page), ctx());
        if (revision == null) {
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            strokes.preview(g);
            g.flush();
        }
        g.pose().popPose();
        g.disableScissor();
        if (revision == null && !zoomed) strokes.swatches(g, mouseX, mouseY);
        renderLetter(g, v, r);
        renderSample(g, v, r);
    }

    /** Papel aberto de uma carta: a cartinha aberta fica ao lado da folha. */
    private void renderLetter(GuiGraphics g, DocumentView v, int[] r) {
        if (minecraft == null || minecraft.player == null) return;
        var letter = net.minecraft.world.item.ItemStack.EMPTY;
        if (v.context().kind() == br.com.closelook.network.DocContext.Kind.LETTER) {
            int slot = v.context().slot();
            var inv = minecraft.player.getInventory();
            if (slot >= 0 && slot < inv.getContainerSize()) letter = inv.getItem(slot);
        } else if (v.context().kind() == br.com.closelook.network.DocContext.Kind.WORLD && minecraft.level != null) {
            // Carta deixada no mundo: a aparência vem do papel desenhado ali.
            for (var e : minecraft.level.entitiesForRendering()) {
                if (!e.getUUID().equals(v.context().investigationId()) || !(e instanceof br.com.closelook.world.PaperHolder)) continue;
                java.util.List<net.minecraft.nbt.CompoundTag> shown = e instanceof br.com.closelook.entity.WallDocumentEntity wd ? wd.displays()
                        : e instanceof br.com.closelook.entity.DocumentPileEntity dp ? dp.display() : java.util.List.of();
                for (var t : shown)
                    if (t.hasUUID("doc") && t.getUUID("doc").equals(v.id()) && t.contains("letter"))
                        letter = br.com.closelook.item.LetterItem.fromLook(t.getCompound("letter"));
            }
        }
        if (!(letter.getItem() instanceof br.com.closelook.item.LetterItem)) return;
        int left = (zoomed || reading) ? 8 : LEFT_W + 8;
        int size = Math.max(40, Math.min(r[3] / 2, 128));
        int x = Math.max(left, r[0] - size - 6);
        LetterArt.draw(g, letter, x, r[1] + r[3] - size, size);
    }

    private void renderLens(GuiGraphics g, DocumentView v, int mx, int my) {
        if (!lens || v.pages().isEmpty()) {
            Magnifier.cursor(false);
            return;
        }
        int[] r = pageRect(v.type());
        boolean over = mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
        Magnifier.cursor(over);
        if (!over) return;
        float s = r[2] / (float) v.type().pageWidth();
        DocumentPage p = v.pages().get(page);
        Magnifier.lens(g, mx, my, r, () -> {
            g.pose().pushPose();
            g.pose().translate(r[0], r[1], 0);
            g.pose().scale(s, s, 1);
            DocumentRenderer.drawPage(g, v.type(), p, ctx());
            g.pose().popPose();
        });
        // Lupa sobre uma digital com o coletor na mão: dá para coletar a amostra.
        DocumentLayer found = printAt(v, mx, my);
        if (found != null) g.renderTooltip(font, Component.translatable(found.sprite.dry() ? "closelook.print.can_sample.dry"
                : found.sprite.blood() ? "closelook.print.can_sample.blood" : "closelook.print.can_sample"), mx + 12, my - 14);
    }

    /** Digital sob o cursor (com a lente ligada e o coletor na mão); nulo se não houver. */
    private DocumentLayer printAt(DocumentView v, double mx, double my) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (!lens || v.pages().isEmpty() || player == null || br.com.closelook.core.LabService.collectorWithMagnifier(player) == null)
            return null;
        int[] r = pageRect(v.type());
        float s = r[2] / (float) v.type().pageWidth();
        double px = (mx - r[0]) / s, py = (my - r[1]) / s;
        DocumentPage p = v.pages().get(page);
        for (int i = p.layers.size() - 1; i >= 0; i--) {
            DocumentLayer l = p.layers.get(i);
            if (l.kind != DocumentLayer.Kind.SPRITE || l.sprite == null || !l.sprite.evidence() || !l.printReal) continue;
            float[] sz = DocumentRenderer.size(font, p, l);
            float x0 = DocumentRenderer.originX(p, l) + l.x, y0 = DocumentRenderer.originY(p, l) + l.y;
            if (px >= x0 && px < x0 + sz[0] * l.scale && py >= y0 && py < y0 + sz[1] * l.scale) return l;
        }
        return null;
    }

    @Override
    public void removed() {
        Magnifier.cursor(false);
        super.removed();
    }

    private void renderInfo(GuiGraphics g, int mx, int my) {
        DocumentView v = shown();
        int x = 8, y = editable() ? 80 : 32, w = LEFT_W - 16;
        g.fill(0, 25, LEFT_W, height, 0xC02B2420);
        if (editable()) g.drawString(font, Component.translatable("closelook.field.title"), x, 31, CloseLookUi.LABEL, false);
        y = line(g, Component.translatable(v.type().translationKey()).getString(), x, y, w, CloseLookUi.PAPER);
        int stateColor = current.state() == DocumentState.ORIGINAL ? 0xFF8FBF7F : 0xFFD9A45A;
        y = line(g, Component.translatable(current.state().translationKey()).getString(), x, y, w, stateColor);
        y = line(g, Component.translatable("closelook.document.owner", current.ownerName()).getString(), x, y, w, CloseLookUi.LABEL);
        y = line(g, CloseLookUi.date(current.modifiedAt()), x, y, w, CloseLookUi.MUTED);
        if (!current.canEdit()) y = line(g, Component.translatable("closelook.label.read_only").getString(), x, y, w, CloseLookUi.MUTED);
        DocumentView.Source src = current.source();
        if (src != null) {
            y += 4;
            CloseLookUi.section(g, font, Component.translatable("closelook.compat.origin"), x, y, w);
            y += 14;
            y = line(g, src.itemId(), x, y, w, CloseLookUi.LABEL);
            if (!src.author().isEmpty())
                y = line(g, Component.translatable("closelook.compat.author", src.author()).getString(), x, y, w, CloseLookUi.MUTED);
            y = line(g, Component.translatable(br.com.closelook.compat.CompatLevel.byName(src.level()).translationKey()).getString(),
                    x, y, w, CloseLookUi.MUTED);
            y = line(g, Component.translatable(src.hasStoredItem() ? "closelook.compat.item_stored" : "closelook.compat.item_kept").getString(),
                    x, y, w, CloseLookUi.MUTED);
        }

        DocumentView.Lineage l = current.lineage();
        y += 4;
        CloseLookUi.section(g, font, Component.translatable("closelook.document.lineage"), x, y, w);
        y += 14;
        if (l.generation() > 0) {
            y = line(g, Component.translatable("closelook.document.copied_from", l.parentTitle()
                    + (l.parentExists() ? "" : " ✕")).getString(), x, y, w, CloseLookUi.LABEL);
            if (l.generation() > 1 && !l.rootTitle().isEmpty())
                y = line(g, Component.translatable("closelook.document.original", l.rootTitle()).getString(), x, y, w, CloseLookUi.MUTED);
            y = line(g, Component.translatable("closelook.document.generation", l.generation(), l.sourceRevision()).getString(), x, y, w, CloseLookUi.MUTED);
            y = line(g, Component.translatable("closelook.document.copied_by", l.copiedBy(), CloseLookUi.date(l.copiedAt())).getString(), x, y, w, CloseLookUi.MUTED);
        } else {
            y = line(g, Component.translatable("closelook.document.is_original").getString(), x, y, w, CloseLookUi.MUTED);
        }
        y = line(g, Component.translatable("closelook.document.copies", l.copyCount()).getString(), x, y, w, CloseLookUi.LABEL);
        for (String c : l.copies()) y = line(g, "• " + c, x, y, w, CloseLookUi.MUTED);

        y += 4;
        CloseLookUi.section(g, font, Component.translatable("closelook.document.revisions"), x, y, w);
        y += 14;
        revListY = y;
        revListH = height - y - 6;
        g.enableScissor(0, revListY, LEFT_W, revListY + revListH);
        List<DocumentView.RevisionLine> revs = current.revisions();
        for (int i = 0; i < revs.size(); i++) {
            DocumentView.RevisionLine r = revs.get(revs.size() - 1 - i);
            int ry = revListY + i * ROW * 2 - revScroll;
            boolean shownNow = revision != null ? revision.shownRevision() == r.number() : r.number() == current.revision();
            boolean hover = CloseLookUi.inside(mx, my, x, ry, w, ROW * 2 - 1) && my >= revListY;
            if (shownNow || hover) g.fill(x - 2, ry - 1, x + w + 2, ry + ROW * 2 - 2, shownNow ? 0x60B0322A : 0x30FFFFFF);
            String head = "#" + r.number() + " " + Component.translatable("closelook.document.action." + r.action()).getString();
            g.drawString(font, CloseLookUi.ellipsize(font, head, w), x, ry, CloseLookUi.PAPER, false);
            g.drawString(font, CloseLookUi.ellipsize(font, r.author() + " · " + CloseLookUi.date(r.time()), w), x, ry + ROW - 1,
                    CloseLookUi.MUTED, false);
        }
        g.disableScissor();
    }

    private int line(GuiGraphics g, String text, int x, int y, int w, int color) {
        for (var seq : font.split(Component.literal(text), w)) {
            g.drawString(font, seq, x, y, color, false);
            y += 10;
        }
        return y;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (noteMenu != null) {
            boolean hit = noteMenu.click(mx, my);
            noteMenu = null;
            if (hit) return true;
        }
        if (zoomed) {
            if (pressStroke(mx, my, button)) return true;
            zoomed = false;
            return true;
        }
        if (super.mouseClicked(mx, my, button)) return true;
        if (button == 0 && samples.click(mx, my, shown().attachments().size(), canDetach(), i -> send(C2SDocumentOp.pageOp(ctx(), C2SDocumentOp.Op.DETACH_SAMPLE, i, -1, 0))))
            return true;
        if (pressStroke(mx, my, button)) return true;
        DocumentLayer print = button == 0 ? printAt(shown(), mx, my) : null;
        if (print != null) {
            br.com.closelook.network.NetworkHandler.sendToServer(new br.com.closelook.network.packets.C2SSampleFingerprint(ctx(), page, print.id));
            return true;
        }
        if (reading) return false;
        int[] r = pageRect(shown().type());
        if (button == 0 && CloseLookUi.inside(mx, my, r[0], r[1], r[2], r[3])) {
            zoomed = true;
            return true;
        }
        if (button == 0 && mx < LEFT_W && my >= revListY && my < revListY + revListH) {
            int i = (int) ((my - revListY + revScroll) / (ROW * 2));
            List<DocumentView.RevisionLine> revs = current.revisions();
            if (i >= 0 && i < revs.size()) {
                int number = revs.get(revs.size() - 1 - i).number();
                if (number == current.revision()) {
                    revision = null;
                    rebuildWidgets();
                } else send(C2SDocumentOp.revision(ctx(), C2SDocumentOp.Op.VIEW_REVISION, number));
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (!reading && mx < LEFT_W && my >= revListY) {
            int max = Math.max(0, current.revisions().size() * ROW * 2 - revListH);
            revScroll = (int) Math.max(0, Math.min(max, revScroll - delta * 12));
            return true;
        }
        int pages = shown().pages().size();
        int next = Math.max(0, Math.min(pages - 1, page - (int) Math.signum(delta)));
        if (next != page) {
            page = next;
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (zoomed && key == 256) {
            zoomed = false;
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void onClose() {
        active = null;
        NetworkHandler.sendToServer(new C2SCloseDocument());
        Minecraft.getInstance().setScreen(parent instanceof BoardScreen || parent instanceof BoardChild ? parent : null);
    }

    /** Fecha sem avisar o servidor (acesso perdido). */
    public void closeSilently() {
        active = null;
        Minecraft.getInstance().setScreen(parent instanceof BoardScreen ? parent : null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
