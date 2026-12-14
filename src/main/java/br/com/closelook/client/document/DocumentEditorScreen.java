package br.com.closelook.client.document;

import br.com.closelook.board.BoardRules;
import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.board.ColorSwatches;
import br.com.closelook.client.screen.BoardScreen;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentRules;
import br.com.closelook.document.DocumentSprite;
import br.com.closelook.document.DocumentType;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.DocumentView;
import br.com.closelook.network.packets.C2SDocumentOp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Editor visual de uma página: camadas de texto, imagem e sprites com posição (arrastar), escala,
 * rotação, opacidade e ordem. Sprites e tarjas ficam em camadas próprias, sem tocar no texto
 * original. Salvar envia a página inteira com a revisão de base; se outra pessoa salvou antes, o
 * editor avisa e só sobrescreve com confirmação explícita.
 */
public class DocumentEditorScreen extends Screen implements BoardChild {
    private static final int LEFT_W = 96, RIGHT_W = 156, ROW = 11, LIST_ROWS = 6;
    private final DocumentScreen parent;
    private DocumentView view;
    private final int pageIndex;
    private final DocumentPage page;
    private int baseRevision;
    private int selected = -1;
    // Desfazer/refazer (Ctrl+Z, Ctrl+Y ou Ctrl+Shift+Z): fotos da página. Uma mudança entra no histórico quando a
    // página fica parada por alguns ticks e o mouse está solto (um arrasto ou uma palavra digitada viram um passo só).
    private static final int UNDO_LIMIT = 100, STABLE_TICKS = 6;
    private final java.util.ArrayDeque<net.minecraft.nbt.CompoundTag> undo = new java.util.ArrayDeque<>(),
            redo = new java.util.ArrayDeque<>();
    private net.minecraft.nbt.CompoundTag committed, lastSeen;
    private int stable;
    private int activeSlot;
    private boolean sprites;
    private int spriteScroll;
    /** Os PNGs da pasta do servidor, pedidos ao abrir a grade de marcas. */
    public static List<br.com.closelook.core.Markers.Marker> markers = List.of();
    private boolean dirty, saving, conflict;
    private boolean dragging;
    private double dragOffX, dragOffY;
    private int listScroll;
    private String error;
    private ColorSwatches swatches;
    private MultiLineEditBox textBox;
    private boolean typewriterReady, focusText;
    private int listY, propsY;
    /** Carimbo em uso: o mouse vira a prévia do carimbo e o clique na página carimba. */
    private br.com.closelook.document.StampDesign stamping;
    private br.com.closelook.client.board.ContextMenu stampMenu;

    public DocumentEditorScreen(DocumentScreen parent, DocumentView view, int pageIndex) {
        super(Component.translatable("closelook.screen.editor.title"));
        this.parent = parent;
        this.view = view;
        this.pageIndex = pageIndex;
        this.page = view.pages().get(pageIndex).copy();
        this.committed = page.save();
        this.lastSeen = committed;
        this.baseRevision = view.revision();
    }

    @Override
    public BoardScreen board() {
        return parent.board();
    }

    public DocumentScreen parent() {
        return parent;
    }

    public java.util.UUID documentId() {
        return view.id();
    }

    private DocumentType type() {
        return view.type();
    }

    private DocumentLayer sel() {
        return selected >= 0 && selected < page.layers.size() ? page.layers.get(selected) : null;
    }

    /** Resposta do servidor depois de salvar (ou alteração de outra pessoa durante a edição). */
    public void onServerView(DocumentView v) {
        if (v.isRevision()) return;
        view = v;
        if (!saving) {
            if (v.revision() != baseRevision) conflict = true;
            rebuildWidgets();
            return;
        }
        saving = false;
        List<DocumentView.RevisionLine> revs = v.revisions();
        String me = Minecraft.getInstance().getUser().getName();
        boolean mine = !revs.isEmpty() && revs.get(revs.size() - 1).author().equals(me)
                && revs.get(revs.size() - 1).number() == v.revision();
        if (v.revision() > baseRevision && mine && !conflict) {
            dirty = false;
            Minecraft.getInstance().setScreen(parent);
            return;
        }
        if (v.revision() != baseRevision) conflict = true;
        rebuildWidgets();
    }

    private void save(boolean overwrite) {
        CompoundTag tag = page.save();
        if (DocumentRules.bytes(tag) > DocumentRules.MAX_PAGE_BYTES) {
            error = Component.translatable("closelook.editor.too_large").getString();
            return;
        }
        if (overwrite) {
            baseRevision = view.revision();
            conflict = false;
        }
        error = null;
        saving = true;
        NetworkHandler.sendToServer(C2SDocumentOp.savePage(view.context(), pageIndex, baseRevision, tag));
    }

    private void select(int index) {
        selected = index;
        sprites = false;
        rebuildWidgets();
    }

    private void addLayer(DocumentLayer l) {
        if (page.layers.size() >= DocumentRules.MAX_LAYERS) {
            error = Component.translatable("closelook.editor.layer_limit", DocumentRules.MAX_LAYERS).getString();
            return;
        }
        if (page.isNoteGroup()) l.slot = Math.min(activeSlot, page.notes - 1);
        page.layers.add(l);
        dirty = true;
        select(page.layers.size() - 1);
    }

    /** Até oito desenhos diferentes. */
    /** Procurados no inventário só ao montar a tela, não a cada quadro. */
    private List<net.minecraft.world.item.ItemStack> icons = List.of();

    private static List<net.minecraft.world.item.ItemStack> heldIcons() {
        List<net.minecraft.world.item.ItemStack> out = new java.util.ArrayList<>();
        var p = Minecraft.getInstance().player;
        if (p == null) return out;
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (var s : br.com.closelook.core.DeskTools.all(p, s -> !br.com.closelook.item.PaperIconItem.image(s).isEmpty()))
            if (out.size() < 8 && seen.add(br.com.closelook.item.PaperIconItem.image(s))) out.add(s);
        return out;
    }

    /** Carimbos gerados no inventário do jogador (o servidor confere de novo ao salvar). */
    private static List<br.com.closelook.document.StampDesign> heldStamps() {
        List<br.com.closelook.document.StampDesign> out = new java.util.ArrayList<>();
        var p = Minecraft.getInstance().player;
        if (p == null) return out;
        java.util.Set<java.util.UUID> seen = new java.util.HashSet<>();
        for (var st : br.com.closelook.core.DeskTools.all(p, s -> s.getItem() instanceof br.com.closelook.item.StampItem)) {
            var d = br.com.closelook.document.StampDesign.of(st);
            if (d != null && seen.add(d.id())) out.add(d);
        }
        return out;
    }

    private void placeStamp(double mx, double my) {
        double[] p = toPage(mx, my);
        float halfW = stamping.width() * br.com.closelook.document.StampDesign.UNIT / 2f;
        float halfH = stamping.height() * br.com.closelook.document.StampDesign.UNIT / 2f;
        float ox = page.isNoteGroup() ? DocumentRules.noteX(activeSlot, page.notes) : 0;
        float oy = page.isNoteGroup() ? DocumentRules.noteY(activeSlot, page.notes) : 0;
        addLayer(DocumentLayer.stamp(stamping, (float) (p[0] - ox - halfW), (float) (p[1] - oy - halfH)));
    }

    private int areaW() {
        return page.isNoteGroup() ? DocumentRules.NOTE_W : type().pageWidth();
    }

    private int areaH() {
        return page.isNoteGroup() ? DocumentRules.NOTE_H : type().pageHeight();
    }

    private void addText() {
        int w = Math.min(160, areaW() - 16);
        float[] spot = freeTextSpot(w);
        DocumentLayer l = DocumentLayer.text(Component.translatable("closelook.editor.new_text").getString(), spot[0], spot[1], w,
                type().handwritten());
        addLayer(l);
    }

    /**
     * Lugar para um texto novo sem cobrir o que já existe: logo abaixo da camada mais baixa da área (página ou nota
     * ativa); se não couber, desloca em cascata a partir do topo para nunca nascer exatamente em cima de outro.
     */
    private float[] freeTextSpot(int w) {
        int slot = page.isNoteGroup() ? Math.min(activeSlot, page.notes - 1) : 0;
        float bottom = -1;
        java.util.Set<Long> taken = new java.util.HashSet<>();
        for (DocumentLayer o : page.layers) {
            if (page.isNoteGroup() && o.slot != slot) continue;
            float[] sz = DocumentRenderer.size(font, page, o);
            bottom = Math.max(bottom, o.y + sz[1] * o.scale);
            taken.add(((long) Math.round(o.x) << 32) | (Math.round(o.y) & 0xFFFFFFFFL));
        }
        float y = bottom < 0 ? 10 : bottom + 6;
        if (y + 14 <= areaH() - 4) return new float[]{8, y};
        for (int k = 0; k < 40; k++) {
            float x = 8 + (k % 8) * 10, yy = 10 + k * 12 % Math.max(12, areaH() - 24);
            if (!taken.contains(((long) Math.round(x) << 32) | (Math.round(yy) & 0xFFFFFFFFL))) return new float[]{x, yy};
        }
        return new float[]{8, 10};
    }

    private void addSprite(DocumentSprite s) {
        DocumentLayer l = DocumentLayer.sprite(s, (areaW() - s.width()) / 2f, (areaH() - s.height()) / 2f);
        if (s.width() > areaW()) {
            l.scale = areaW() / (float) s.width();
            l.x = 0;
        }
        addLayer(l);
    }

    private void addImage(String hash, int w, int h) {
        float max = Math.min(120, Math.min(areaW(), areaH()) - 8);
        float f = Math.min(max / w, max / h);
        float iw = Math.max(DocumentRules.MIN_IMAGE, w * f), ih = Math.max(DocumentRules.MIN_IMAGE, h * f);
        addLayer(DocumentLayer.image(hash, (areaW() - iw) / 2f, (areaH() - ih) / 2f, iw, ih));
    }

    // ------------------------------------------------------------------ widgets

    @Override
    protected void init() {
        if (!typewriterReady && typewriter()) {
            // Na máquina de escrever, já começa com uma área de texto datilografado selecionada e o cursor nela.
            typewriterReady = true;
            int found = -1;
            for (int i = 0; i < page.layers.size(); i++) if (page.layers.get(i).kind == DocumentLayer.Kind.TEXT) found = i;
            if (found < 0) {
                page.layers.add(DocumentLayer.text("", 14, 16, 164, false));
                found = page.layers.size() - 1;
                dirty = true;
            }
            selected = found;
            focusText = true;
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.save"), b -> save(false))
                .bounds(width - 168, 3, 80, 18).build()).active = !saving;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(width - 84, 3, 80, 18).build());
        if (typewriter()) {
            Button snd = br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(TypewriterSounds.enabled() ? "closelook.typewriter.sound_on" : "closelook.typewriter.sound_off"),
                    b -> {
                        TypewriterSounds.toggle();
                        rebuildWidgets();
                    }).bounds(width - 290, 3, 118, 18).build();
            snd.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("closelook.typewriter.sound_tip")));
            addRenderableWidget(snd);
            // Concluir (a folha sai com o som do carro e do sininho) e Página nova (sai esta e entra outra).
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.typewriter.new_page"),
                    b -> typewriterDone(true)).bounds(width - 374, 3, 80, 18).build());
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.typewriter.finish"),
                    b -> typewriterDone(false)).bounds(width - 458, 3, 80, 18).build());
        }
        if (conflict) addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.save_anyway"), b -> save(true))
                .bounds(LEFT_W + 8, height - 22, 120, 18).build());
        List<br.com.closelook.document.StampDesign> stamps = heldStamps();
        if (!stamps.isEmpty()) {
            Button sb = br.com.closelook.client.screen.CloseLookButton.builder(Component.literal(stamping != null ? "✖" : "◉"), b -> {
                if (stamping != null) {
                    stamping = null;
                    rebuildWidgets();
                } else if (stamps.size() == 1) {
                    stamping = stamps.get(0);
                    rebuildWidgets();
                } else {
                    stampMenu = new br.com.closelook.client.board.ContextMenu();
                    for (var d : stamps) stampMenu.add(Component.translatable("closelook.stamp.serial", d.serial()), () -> {
                        stamping = d;
                        rebuildWidgets();
                    });
                    stampMenu.open(font, b.getX(), b.getY() + b.getHeight(), width, height);
                }
            }).bounds(width - RIGHT_W - 26, 28, 20, 20).build();
            sb.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(
                    stamping != null ? "closelook.stamp.cancel" : "closelook.stamp.tool")));
            addRenderableWidget(sb);
        }

        // Papelzinhos com desenho no inventário: um clique põe o ícone na página (depois pode virar marca d'água).
        icons = heldIcons();
        for (int i = 0; i < icons.size(); i++) {
            String hash = br.com.closelook.item.PaperIconItem.image(icons.get(i));
            Button ib = br.com.closelook.client.screen.CloseLookButton.builder(Component.empty(), b -> addImage(hash, 64, 64))
                    .bounds(width - RIGHT_W - 26, 52 + i * 22, 20, 20).build();
            ib.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("closelook.icon.insert")));
            addRenderableWidget(ib);
        }

        int x = 6, y = 30, w = LEFT_W - 12;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.add_text"), b -> addText()).bounds(x, y, w, 18).build());
        y += 21;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.add_image"), b ->
                minecraft.setScreen(new ImageImportScreen(this, (hash, iw, ih) -> addImage(hash, iw, ih)))).bounds(x, y, w, 18).build());
        y += 21;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(sprites ? "closelook.button.hide_sprites" : "closelook.button.add_sprite"), b -> {
            sprites = !sprites;
            spriteScroll = 0;
            if (sprites) NetworkHandler.sendToServer(new br.com.closelook.network.packets.C2SMarkers());
            rebuildWidgets();
        }).bounds(x, y, w, 18).build());
        y += 21;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(page.crumpled ? "closelook.button.crumpled_on" : "closelook.button.crumpled_off"), b -> {
            page.crumpled = !page.crumpled;
            dirty = true;
            rebuildWidgets();
        }).bounds(x, y, w, 18).build());
        y += 21;
        if (page.isNoteGroup() && page.notes > 1) {
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.active_note", activeSlot + 1), b -> {
                activeSlot = (activeSlot + 1) % page.notes;
                DocumentLayer l = sel();
                if (l != null) {
                    l.slot = activeSlot;
                    dirty = true;
                }
                rebuildWidgets();
            }).bounds(x, y, w, 18).build());
        }

        // Painel direito: camadas e propriedades
        int rx = width - RIGHT_W + 4, rw = RIGHT_W - 10;
        listY = 40;
        int by = listY + LIST_ROWS * ROW + 4;
        int third = (rw - 4) / 3;
        DocumentLayer l = sel();
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("▲"), b -> moveLayer(1)).bounds(rx, by, third, 16).build()).active =
                l != null && selected < page.layers.size() - 1;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("▼"), b -> moveLayer(-1)).bounds(rx + third + 2, by, third, 16).build()).active =
                l != null && selected > 0;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.remove"), b -> removeLayer())
                .bounds(rx + 2 * (third + 2), by, third, 16).build()).active = l != null;
        propsY = by + 20;
        textBox = null;
        swatches = null;
        if (l == null) return;
        int py = propsY;
        addRenderableWidget(new ValueSlider(rx, py, rw, 16, DocumentRules.MIN_SCALE, DocumentRules.MAX_SCALE, l.scale,
                v -> Component.translatable("closelook.field.scale", Math.round(v * 100)), v -> {
            l.scale = (float) v;
            dirty = true;
        }));
        py += 18;
        addRenderableWidget(new ValueSlider(rx, py, rw, 16, -180, 180, l.rotation,
                v -> Component.translatable("closelook.field.rotation", Math.round(v)), v -> {
            l.rotation = Math.round(v);
            dirty = true;
        }));
        py += 18;
        addRenderableWidget(new ValueSlider(rx, py, rw, 16, DocumentRules.MIN_OPACITY, 1, l.opacity,
                v -> Component.translatable("closelook.field.opacity", Math.round(v * 100)), v -> {
            l.opacity = (float) v;
            dirty = true;
        }));
        py += 20;
        if (l.kind == DocumentLayer.Kind.TEXT) {
            textBox = new MultiLineEditBox(font, rx, py, rw, 48, Component.translatable("closelook.field.note_text"), Component.empty());
            textBox.setCharacterLimit(DocumentRules.MAX_TEXT);
            textBox.setValue(l.text);
            textBox.setValueListener(s -> {
                l.text = s;
                dirty = true;
            });
            addRenderableWidget(textBox);
            if (focusText) {
                focusText = false;
                setFocused(textBox);
            }
            py += 50;
            addRenderableWidget(new ValueSlider(rx, py, rw, 16, DocumentRules.MIN_TEXT_WIDTH, Math.min(DocumentRules.MAX_TEXT_WIDTH, areaW() * 2),
                    l.width, v -> Component.translatable("closelook.field.text_width", Math.round(v)), v -> {
                l.width = (int) Math.round(v);
                dirty = true;
            }));
            py += 18;
            int fw = (rw - 8) / 5;
            toggle(rx, py, fw, "B", l.bold, () -> l.bold = !l.bold);
            toggle(rx + (fw + 2), py, fw, "I", l.italic, () -> l.italic = !l.italic);
            toggle(rx + 2 * (fw + 2), py, fw, "U", l.underline, () -> l.underline = !l.underline);
            toggle(rx + 3 * (fw + 2), py, fw, l.align == 0 ? "⇤" : l.align == 1 ? "↔" : "⇥", false, () -> l.align = (l.align + 1) % 3);
            toggle(rx + 4 * (fw + 2), py, fw, l.handwriting ? "✎" : "Aa", l.handwriting, () -> l.handwriting = !l.handwriting);
            py += 20;
        }
        if (l.kind == DocumentLayer.Kind.IMAGE) {
            toggle(rx, py, rw, Component.translatable(l.watermark ? "closelook.field.watermark_on" : "closelook.field.watermark_off").getString(),
                    l.watermark, () -> l.watermark = !l.watermark);
            py += 20;
        }
        if (l.kind == DocumentLayer.Kind.SPRITE && l.sprite != null && l.sprite.evidence()) {
            String hint = "closelook.field." + (l.sprite.blood() ? "blood_name" : "print_name");
            net.minecraft.client.gui.components.EditBox name = new net.minecraft.client.gui.components.EditBox(font, rx, py, rw, 16,
                    Component.translatable(hint));
            name.setMaxLength(32);
            name.setValue(l.printName);
            name.setHint(Component.translatable(hint));
            name.setResponder(v -> {
                l.printName = v;
                dirty = true;
            });
            addRenderableWidget(name);
            py += 18;
            if (!l.printName.isEmpty()) {
                var note = new net.minecraft.client.gui.components.MultiLineTextWidget(rx, py,
                        Component.translatable(l.printReal ? "closelook.field.print_real" : "closelook.field.print_fake"), font).setMaxWidth(rw);
                addRenderableWidget(note);
                py += note.getHeight() + 3;
            }
        }
        if (l.kind == DocumentLayer.Kind.TEXT || (l.kind == DocumentLayer.Kind.SPRITE && l.sprite != null && l.sprite.tintable())) {
            swatches = new ColorSwatches(rx, py + 2, l.color, true);
        }
    }

    private void toggle(int x, int y, int w, String label, boolean on, Runnable action) {
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal(on ? "§n" + label : label), b -> {
            action.run();
            dirty = true;
            rebuildWidgets();
        }).bounds(x, y, w, 16).build());
    }

    private void moveLayer(int dir) {
        int to = selected + dir;
        if (selected < 0 || to < 0 || to >= page.layers.size()) return;
        page.layers.add(to, page.layers.remove(selected));
        dirty = true;
        select(to);
    }

    private void removeLayer() {
        if (sel() == null) return;
        page.layers.remove(selected);
        dirty = true;
        select(-1);
    }

    // ------------------------------------------------------------------ desenho

    private float[] canvas() {
        int x0 = LEFT_W + 8, x1 = width - RIGHT_W - 8, y0 = 30, y1 = height - 26;
        float s = Math.min((x1 - x0) / (float) type().pageWidth(), (y1 - y0) / (float) type().pageHeight());
        float w = type().pageWidth() * s, h = type().pageHeight() * s;
        return new float[]{x0 + (x1 - x0 - w) / 2f, y0 + (y1 - y0 - h) / 2f, s};
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xF01A1714);
        g.fill(0, 0, width, 24, CloseLookUi.FOLDER_TAB);
        g.fill(0, 24, width, 25, CloseLookUi.ACCENT);
        String head = Component.translatable("closelook.editor.heading", pageIndex + 1,
                DocumentScreen.displayTitle(view.title(), view.type())).getString() + (dirty ? " *" : "");
        g.drawString(font, CloseLookUi.ellipsize(font, head, width - 190), 8, 8, CloseLookUi.PAPER, false);
        g.fill(0, 25, LEFT_W, height, 0xC02B2420);
        g.fill(width - RIGHT_W, 25, width, height, 0xC02B2420);

        float[] c = canvas();
        int pw = Math.round(type().pageWidth() * c[2]), ph = Math.round(type().pageHeight() * c[2]);
        g.fill((int) c[0] + 3, (int) c[1] + 3, (int) c[0] + pw + 3, (int) c[1] + ph + 3, 0x70000000);
        g.pose().pushPose();
        g.pose().translate(c[0], c[1], 0);
        g.pose().scale(c[2], c[2], 1);
        DocumentRenderer.drawPage(g, type(), page, view.context());
        if (page.isNoteGroup()) {
            int nx = DocumentRules.noteX(activeSlot, page.notes), ny = DocumentRules.noteY(activeSlot, page.notes);
            int col = 0x80B0322A;
            g.fill(nx - 2, ny - 2, nx + DocumentRules.NOTE_W + 2, ny - 1, col);
            g.fill(nx - 2, ny + DocumentRules.NOTE_H + 1, nx + DocumentRules.NOTE_W + 2, ny + DocumentRules.NOTE_H + 2, col);
        }
        DocumentLayer l = sel();
        if (l != null && stamping == null) DocumentRenderer.outline(g, font, page, l, 0xFFB0322A);
        if (stamping != null && mx > LEFT_W && mx < width - RIGHT_W && my > 25) {
            double[] pp = toPage(mx, my);
            int sw = stamping.width() * br.com.closelook.document.StampDesign.UNIT;
            int sh = stamping.height() * br.com.closelook.document.StampDesign.UNIT;
            g.pose().pushPose();
            g.pose().translate(pp[0] - sw / 2.0, pp[1] - sh / 2.0, 0);
            DocumentRenderer.drawStamp(g, stamping.pixels(), stamping.color(), stamping.seed(), 0.55f);
            int oc = 0xFFB0322A;
            g.fill(-1, -1, sw + 1, 0, oc);
            g.fill(-1, sh, sw + 1, sh + 1, oc);
            g.fill(-1, 0, 0, sh, oc);
            g.fill(sw, 0, sw + 1, sh, oc);
            g.pose().popPose();
        }
        g.pose().popPose();

        if (sprites) renderSprites(g, mx, my);
        renderLayers(g, mx, my);
        if (swatches != null) swatches.render(g, mx, my);
        if (conflict) g.drawString(font, Component.translatable("closelook.editor.conflict"), LEFT_W + 134, height - 17, 0xFFE07A5F, false);
        else if (saving) g.drawString(font, Component.translatable("closelook.board.saving"), LEFT_W + 8, height - 17, CloseLookUi.MUTED, false);
        if (error != null) g.drawString(font, error, LEFT_W + 8, height - 17, 0xFFE07A5F, false);
        super.render(g, mx, my, pt);
        for (int i = 0; i < icons.size(); i++)
            PaperIconArt.draw(g, br.com.closelook.item.PaperIconItem.pixels(icons.get(i)), width - RIGHT_W - 24, 54 + i * 22, 16);
        if (stampMenu != null) stampMenu.render(g, font, mx, my);
        if (stamping != null)
            g.drawString(font, Component.translatable("closelook.stamp.placing", stamping.serial()), LEFT_W + 8, height - 17, CloseLookUi.LABEL, false);
        if (sprites) {
            int at = cellAt(mx, my), own = at - DocumentSprite.values().length;
            if (at >= 0) g.renderTooltip(font, own < 0 ? Component.translatable(DocumentSprite.values()[at].translationKey())
                    : own < markers.size() ? Component.literal(markers.get(own).name()) : Component.translatable("closelook.editor.markers.folder"), mx, my);
        }
    }

    /** As marcas do mod, as da pasta e, no próprio mundo, o quadrinho que abre a pasta. */
    private int cells() {
        return DocumentSprite.values().length + markers.size() + (minecraft.hasSingleplayerServer() ? 1 : 0);
    }

    /** Em tela baixa, quatro colunas de quadrinhos menores. */
    private int spriteCols() {
        return spritesY() + (cells() + 2) / 3 * 28 > height - 4 ? 4 : 3;
    }

    private int spriteSize() {
        return spriteCols() == 3 ? 28 : 21;
    }

    private int spritesY() {
        return 30 + 21 * 4 + (page.isNoteGroup() && page.notes > 1 ? 21 : 0) + 4;
    }

    /** Quanto a grade passa da tela: é o que a roda do mouse rola. */
    private int spriteOverflow() {
        return Math.max(0, spritesY() + (cells() + spriteCols() - 1) / spriteCols() * spriteSize() - (height - 4));
    }

    private static br.com.closelook.core.Markers.Marker marker(String hash) {
        for (var m : markers) if (m.hash().equals(hash)) return m;
        return null;
    }

    private int cellAt(double mx, double my) {
        if (my < spritesY() || my > height - 4) return -1;
        for (int i = 0; i < cells(); i++) {
            int sx = 6 + (i % spriteCols()) * spriteSize(), sy = spritesY() + (i / spriteCols()) * spriteSize() - spriteScroll;
            if (CloseLookUi.inside(mx, my, sx, sy, spriteSize() - 2, spriteSize() - 2)) return i;
        }
        return -1;
    }

    private void pickCell(int i) {
        int own = i - DocumentSprite.values().length;
        if (own < 0) addSprite(DocumentSprite.values()[i]);
        else if (own < markers.size()) addImage(markers.get(own).hash(), markers.get(own).width(), markers.get(own).height());
        else net.minecraft.Util.getPlatform().openFile(br.com.closelook.core.Markers.folder().toFile());
    }

    private void renderSprites(GuiGraphics g, int mx, int my) {
        DocumentSprite[] all = DocumentSprite.values();
        spriteScroll = Math.min(spriteScroll, spriteOverflow());
        int cols = spriteCols(), size = spriteSize(), over = cellAt(mx, my);
        g.enableScissor(0, spritesY(), LEFT_W, height - 4);
        for (int i = 0; i < cells(); i++) {
            int sx = 6 + (i % cols) * size, sy = spritesY() + (i / cols) * size - spriteScroll, own = i - all.length;
            if (sy + size < spritesY() || sy > height) continue;
            g.fill(sx, sy, sx + size - 2, sy + size - 2, over == i ? CloseLookUi.PAPER_HOVER : CloseLookUi.PAPER);
            if (own >= markers.size()) {
                g.drawCenteredString(font, "+", sx + size / 2 - 1, sy + size / 2 - 5, 0xFF5A4636);
                continue;
            }
            int iw = own < 0 ? all[i].width() : markers.get(own).width(), ih = own < 0 ? all[i].height() : markers.get(own).height();
            float f = Math.min((size - 6f) / iw, (size - 6f) / ih);
            int w = Math.max(1, Math.round(iw * f)), h = Math.max(1, Math.round(ih * f)), x = sx + (size - 2 - w) / 2, y = sy + (size - 2 - h) / 2;
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            if (own < 0) {
                if (all[i].tintable()) g.setColor(0.15f, 0.2f, 0.4f, 1);
                g.blit(DocumentRenderer.sprite(all[i]), x, y, w, h, 0, 0, iw, ih, iw, ih);
                g.setColor(1, 1, 1, 1);
            } else {
                var e = ClientImages.get(markers.get(own).hash(), view.context());
                if (e.state == ClientImages.State.READY && e.texture != null) g.blit(e.texture, x, y, w, h, 0, 0, iw, ih, iw, ih);
                else g.drawCenteredString(font, e.state == ClientImages.State.FAILED ? "✕" : "…", sx + size / 2 - 1, sy + size / 2 - 5, 0xFF5A4636);
            }
        }
        g.disableScissor();
    }

    private String layerLabel(DocumentLayer l) {
        return switch (l.kind) {
            case TEXT -> "T  " + (l.text.isBlank() ? "…" : l.text.replace('\n', ' '));
            case IMAGE -> marker(l.image) != null ? "✦  " + marker(l.image).name() : l.watermark ? "◌  " + Component.translatable("closelook.editor.watermark").getString()
                    : "▣  " + Component.translatable("closelook.editor.image").getString();
            case SPRITE -> "✦  " + (l.sprite == null ? "?" : Component.translatable(l.sprite.translationKey()).getString());
            case STAMP -> "◉  " + Component.translatable("closelook.stamp.layer", l.stampDesign().serial()).getString();
        } + (page.isNoteGroup() ? "  [" + (l.slot + 1) + "]" : "");
    }

    private void renderLayers(GuiGraphics g, int mx, int my) {
        int rx = width - RIGHT_W + 4, rw = RIGHT_W - 10;
        g.drawString(font, Component.translatable("closelook.editor.layers", page.layers.size(), DocumentRules.MAX_LAYERS), rx, 29,
                CloseLookUi.LABEL, false);
        g.fill(rx - 1, listY - 1, rx + rw + 1, listY + LIST_ROWS * ROW + 1, 0xFF1E1A16);
        g.enableScissor(rx, listY, rx + rw, listY + LIST_ROWS * ROW);
        // Lista de cima para baixo: a camada da frente primeiro.
        for (int i = 0; i < page.layers.size(); i++) {
            int index = page.layers.size() - 1 - i;
            int y = listY + i * ROW - listScroll;
            boolean hover = CloseLookUi.inside(mx, my, rx, y, rw, ROW) && my >= listY && my < listY + LIST_ROWS * ROW;
            if (index == selected) g.fill(rx, y, rx + rw, y + ROW, 0x80B0322A);
            else if (hover) g.fill(rx, y, rx + rw, y + ROW, 0x30FFFFFF);
            g.drawString(font, CloseLookUi.ellipsize(font, layerLabel(page.layers.get(index)), rw - 4), rx + 2, y + 2, CloseLookUi.PAPER, false);
        }
        g.disableScissor();
        if (sel() == null)
            g.drawWordWrap(font, Component.translatable("closelook.editor.hint"), rx, propsY, rw, CloseLookUi.MUTED);
    }

    // ------------------------------------------------------------------ entrada

    private double[] toPage(double mx, double my) {
        float[] c = canvas();
        return new double[]{(mx - c[0]) / c[2], (my - c[1]) / c[2]};
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (swatches != null && swatches.click(mx, my)) {
            DocumentLayer l = sel();
            if (l != null) {
                l.color = swatches.color();
                dirty = true;
            }
            return true;
        }
        if (stampMenu != null) {
            var m = stampMenu;
            stampMenu = null;
            if (m.click(mx, my) || m.contains(mx, my)) return true;
        }
        if (super.mouseClicked(mx, my, button)) return true;
        if (stamping != null && mx > LEFT_W && mx < width - RIGHT_W && my > 25) {
            if (button == 0) placeStamp(mx, my);
            stamping = null;
            rebuildWidgets();
            return true;
        }
        if (sprites) {
            int cell = cellAt(mx, my);
            if (cell >= 0) {
                pickCell(cell);
                return true;
            }
        }
        int rx = width - RIGHT_W + 4, rw = RIGHT_W - 10;
        if (CloseLookUi.inside(mx, my, rx, listY, rw, LIST_ROWS * ROW)) {
            int i = (int) ((my - listY + listScroll) / ROW);
            if (i >= 0 && i < page.layers.size()) select(page.layers.size() - 1 - i);
            return true;
        }
        float[] c = canvas();
        if (mx > LEFT_W && mx < width - RIGHT_W && button == 0) {
            double[] p = toPage(mx, my);
            if (page.isNoteGroup()) {
                for (int s = 0; s < page.notes; s++)
                    if (CloseLookUi.inside(p[0], p[1], DocumentRules.noteX(s, page.notes), DocumentRules.noteY(s, page.notes), DocumentRules.NOTE_W, DocumentRules.NOTE_H))
                        activeSlot = s;
            }
            int hit = DocumentRenderer.hit(font, page, p[0], p[1]);
            if (hit != selected) select(hit);
            DocumentLayer l = sel();
            if (l != null) {
                dragging = true;
                dragOffX = p[0] - l.x;
                dragOffY = p[1] - l.y;
                if (page.isNoteGroup()) activeSlot = l.slot;
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        DocumentLayer l = sel();
        if (dragging && l != null) {
            double[] p = toPage(mx, my);
            l.x = (float) Math.round(p[0] - dragOffX);
            l.y = (float) Math.round(p[1] - dragOffY);
            dirty = true;
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        int rx = width - RIGHT_W + 4;
        if (mx >= rx && my >= listY && my < listY + LIST_ROWS * ROW) {
            int max = Math.max(0, page.layers.size() * ROW - LIST_ROWS * ROW);
            listScroll = (int) Math.max(0, Math.min(max, listScroll - delta * ROW));
            return true;
        }
        if (sprites && mx < LEFT_W && my >= spritesY()) {
            spriteScroll = (int) Math.max(0, Math.min(spriteOverflow(), spriteScroll - delta * spriteSize()));
            return true;
        }
        DocumentLayer l = sel();
        if (l != null && mx > LEFT_W && mx < width - RIGHT_W) {
            if (hasShiftDown()) l.rotation = Math.round(Math.max(-180, Math.min(180, l.rotation + delta * 5)));
            else l.scale = (float) Math.max(DocumentRules.MIN_SCALE, Math.min(DocumentRules.MAX_SCALE, l.scale * (delta > 0 ? 1.1 : 1 / 1.1)));
            dirty = true;
            rebuildWidgets();
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public void tick() {
        super.tick();
        net.minecraft.nbt.CompoundTag now = page.save();
        if (now.equals(committed)) return;
        if (!now.equals(lastSeen)) {
            lastSeen = now;
            stable = 0;
            return;
        }
        boolean mouseDown = org.lwjgl.glfw.GLFW.glfwGetMouseButton(net.minecraft.client.Minecraft.getInstance().getWindow().getWindow(),
                org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        if (++stable >= STABLE_TICKS && !mouseDown) commitHistory(now);
    }

    private void commitHistory(net.minecraft.nbt.CompoundTag now) {
        undo.push(committed);
        while (undo.size() > UNDO_LIMIT) undo.removeLast();
        redo.clear();
        committed = now;
        lastSeen = now;
    }

    /** Volta um passo. Uma mudança ainda não registrada é desfeita primeiro. */
    private void undo() {
        net.minecraft.nbt.CompoundTag now = page.save();
        if (!now.equals(committed)) {
            redo.push(now);
            restore(committed);
        } else if (!undo.isEmpty()) {
            redo.push(committed);
            committed = undo.pop();
            restore(committed);
        }
    }

    private void redoStep() {
        if (redo.isEmpty()) return;
        net.minecraft.nbt.CompoundTag now = page.save();
        if (!now.equals(committed)) commitHistory(now);
        undo.push(committed);
        committed = redo.pop();
        restore(committed);
    }

    private void restore(net.minecraft.nbt.CompoundTag tag) {
        DocumentPage p = DocumentPage.load(tag);
        page.layers.clear();
        page.layers.addAll(p.layers);
        page.crumpled = p.crumpled;
        page.notes = p.notes;
        if (selected >= page.layers.size()) selected = page.layers.size() - 1;
        lastSeen = tag;
        stable = 0;
        dirty = true;
        rebuildWidgets();
    }

    /** Salva o que foi escrito e tira a folha da máquina (com página nova, o servidor abre a próxima). */
    private void typewriterDone(boolean newPage) {
        var pos = view.context().typewriterPos();
        if (dirty) save(false);
        dirty = false;
        TypewriterSounds.sheetOut(pos);
        NetworkHandler.sendToServer(new br.com.closelook.network.packets.C2STypewriterOp(pos, newPage));
        if (newPage) {
            // O servidor já abre a próxima folha (o editor volta sozinho); fechar a vista aqui apagaria a nova.
            Minecraft.getInstance().setScreen(null);
        } else {
            Minecraft.getInstance().setScreen(parent);
            if (parent != null) parent.onClose();
        }
    }

    /** Editando a folha da máquina de escrever: as teclas fazem clec. */
    private boolean typewriter() {
        return parent() != null && parent().view() != null
                && parent().view().context().kind() == br.com.closelook.network.DocContext.Kind.TYPEWRITER;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        boolean r = super.charTyped(c, mods);
        if (r && typewriter() && textBox != null && textBox.isFocused()) TypewriterSounds.key();
        return r;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (typewriter() && textBox != null && textBox.isFocused()) {
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) TypewriterSounds.newLine();
            else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE || key == org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE) TypewriterSounds.key();
        }
        if (hasControlDown() && (key == org.lwjgl.glfw.GLFW.GLFW_KEY_Z || key == org.lwjgl.glfw.GLFW.GLFW_KEY_Y)) {
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_Y || hasShiftDown()) redoStep();
            else undo();
            return true;
        }
        if (key == 256 && (stamping != null || stampMenu != null)) {
            stamping = null;
            stampMenu = null;
            rebuildWidgets();
            return true;
        }
        boolean typing = textBox != null && textBox.isFocused();
        DocumentLayer l = sel();
        if (!typing && l != null) {
            int step = hasShiftDown() ? 10 : 1;
            switch (key) {
                case 261, 259 -> {
                    removeLayer();
                    return true;
                }
                case 263 -> l.x -= step;
                case 262 -> l.x += step;
                case 265 -> l.y -= step;
                case 264 -> l.y += step;
                default -> {
                    return super.keyPressed(key, scan, mods);
                }
            }
            dirty = true;
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void onClose() {
        if (!dirty) {
            Minecraft.getInstance().setScreen(parent);
            return;
        }
        Minecraft.getInstance().setScreen(new ConfirmScreen(ok -> Minecraft.getInstance().setScreen(ok ? parent : this),
                Component.translatable("closelook.editor.discard"), Component.translatable("closelook.editor.discard_detail")));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
