package br.com.closelook.client.screen;

import br.com.closelook.board.BoardDelta;
import br.com.closelook.board.BoardRules;
import br.com.closelook.client.board.BoardModel;
import br.com.closelook.client.board.BoardViewState;
import br.com.closelook.client.board.ContextMenu;
import br.com.closelook.client.document.ClientDocuments;
import br.com.closelook.client.document.DocumentCreateScreen;
import br.com.closelook.client.document.DocumentRenderer;
import br.com.closelook.client.document.DocumentScreen;
import br.com.closelook.client.document.SlotPickScreen;
import br.com.closelook.config.CloseLookConfig;
import br.com.closelook.document.DocumentState;
import br.com.closelook.document.DocumentType;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.dto.DocumentView;
import br.com.closelook.network.packets.C2SOpenDocument;
import br.com.closelook.investigation.ElementType;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.investigation.InvestigationGroup;
import br.com.closelook.investigation.InvestigationRelation;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.BoardView;
import br.com.closelook.network.packets.C2SBoardOp;
import br.com.closelook.network.packets.C2SCloseView;
import br.com.closelook.network.packets.C2SOpenInvestigation;
import br.com.closelook.sharing.InvestigationPermission;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Quadro investigativo: canvas livre com zoom, movimento, elementos arrastáveis e
 * redimensionáveis, linhas de relação, grupos recolhíveis, busca e menu contextual.
 * Cada alteração é enviada na hora ao servidor (salvamento automático), que valida e devolve
 * o delta a todos os participantes com o quadro aberto.
 */
public class BoardScreen extends Screen implements InvestigationScreen {
    private static final int TB = 26;
    private static final int CORK = 0xFF8C6A46;
    private static final int CORK_DOT = 0xFF7A5B3B;
    private static final int NOTE_PAPER = 0xFFF3EBC8;
    private static final int ITEM_PAPER = 0xFFE4DCC6;
    private static final float GROUP_PAD = 10f;
    private static final float FOLDER_W = 120f, FOLDER_H = 48f;
    private static final long DOUBLE_CLICK_MS = 300;

    /** Quadro aberto (ou suspenso atrás de um diálogo) que recebe as atualizações do servidor. */
    private static BoardScreen active;

    private BoardView view;
    private final BoardModel model = new BoardModel();
    private final BoardViewState state;
    private final Map<UUID, ItemStack> itemCache = new HashMap<>();
    private int pendingOps;

    private EditBox searchBox;
    private ContextMenu menu;

    private enum Drag {NONE, PAN, MOVE, RESIZE}

    private Drag drag = Drag.NONE;
    private UUID dragId;
    private float dragOffX, dragOffY, startX, startY, startW, startH;
    /** Posições iniciais dos elementos arrastados juntos (seleção múltipla). */
    private final java.util.Map<UUID, float[]> groupStart = new java.util.LinkedHashMap<>();
    /** Ctrl + clique num elemento já selecionado: sem arrasto, ele sai da seleção ao soltar. */
    private UUID toggleOff;
    private double pressX, pressY;
    private boolean dragMoved;
    private UUID connectFrom;
    private long lastClickTime;
    private UUID lastClickId;
    private int searchCursor = -1;

    public BoardScreen(BoardView view) {
        super(Component.literal(view.name()));
        this.view = view;
        this.state = BoardViewState.of(view.investigationId());
        model.replace(view);
        active = this;
    }

    /** Elementos do quadro como o cliente os conhece (para escolher alvos em fichas e vínculos). */
    public java.util.Collection<InvestigationElement> elements() {
        return java.util.Collections.unmodifiableCollection(model.elements.values());
    }

    public static BoardScreen active(UUID investigation) {
        return active != null && active.investigationId().equals(investigation) ? active : null;
    }

    public static void forget() {
        active = null;
    }

    @Override
    public UUID investigationId() {
        return view.investigationId();
    }

    public BoardView view() {
        return view;
    }

    public BoardModel model() {
        return model;
    }

    public boolean can(InvestigationPermission p) {
        return view.can(p);
    }

    // ------------------------------------------------------------------ sincronização

    public void applySnapshot(BoardView newView) {
        view = newView;
        model.replace(newView);
        itemCache.clear();
        pendingOps = 0;
        drag = Drag.NONE;
        validateSelection();
        if (minecraft != null && minecraft.screen == this) rebuildWidgets();
    }

    public void applyDelta(UUID actor, BoardDelta delta) {
        if (minecraft != null && minecraft.player != null && actor.equals(minecraft.player.getUUID()) && pendingOps > 0)
            pendingOps--;
        // Preserva o arrasto em andamento mesmo que outro jogador mova o mesmo elemento.
        InvestigationElement dragged = dragId == null ? null : model.elements.get(dragId);
        float lx = 0, ly = 0, lw = 0, lh = 0;
        if (dragged != null) {
            lx = dragged.x();
            ly = dragged.y();
            lw = dragged.width();
            lh = dragged.height();
        }
        model.apply(delta);
        delta.elements.forEach(e -> itemCache.remove(e.id()));
        delta.removedElements.forEach(itemCache::remove);
        if (drag == Drag.MOVE || drag == Drag.RESIZE) {
            InvestigationElement now = model.elements.get(dragId);
            if (now == null) drag = Drag.NONE;
            else if (dragMoved) {
                now.setPosition(lx, ly);
                now.setSize(lw, lh);
            }
        }
        validateSelection();
    }

    private void validateSelection() {
        if (state.selected != null && !model.elements.containsKey(state.selected)) state.selected = null;
        state.multi.removeIf(id -> !model.elements.containsKey(id));
        if (state.selectedRelation != null && !model.relations.containsKey(state.selectedRelation)) state.selectedRelation = null;
        if (connectFrom != null && !model.elements.containsKey(connectFrom)) connectFrom = null;
        state.collapsed.removeIf(g -> !model.groups.containsKey(g));
    }

    public void send(C2SBoardOp op) {
        pendingOps++;
        NetworkHandler.sendToServer(op);
    }

    // ------------------------------------------------------------------ coordenadas

    private float sx(float wx) {
        return state.panX + wx * state.zoom;
    }

    private float sy(float wy) {
        return TB + state.panY + wy * state.zoom;
    }

    private float wx(double sx) {
        return (float) ((sx - state.panX) / state.zoom);
    }

    private float wy(double sy) {
        return (float) ((sy - TB - state.panY) / state.zoom);
    }

    public float centerWorldX() {
        return wx(width / 2.0);
    }

    public float centerWorldY() {
        return wy(TB + (height - TB) / 2.0);
    }

    private void centerOn(float x, float y) {
        state.panX = width / 2f - x * state.zoom;
        state.panY = (height - TB) / 2f - y * state.zoom;
    }

    private void centerOnContent() {
        if (model.elements.isEmpty()) {
            state.zoom = Mth.clamp(state.zoom, BoardViewState.MIN_ZOOM, BoardViewState.MAX_ZOOM);
            centerOn(0, 0);
            return;
        }
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (InvestigationElement e : model.elements.values()) {
            minX = Math.min(minX, e.x());
            minY = Math.min(minY, e.y());
            maxX = Math.max(maxX, e.x() + e.width());
            maxY = Math.max(maxY, e.y() + e.height());
        }
        float bw = Math.max(1, maxX - minX), bh = Math.max(1, maxY - minY);
        state.zoom = Mth.clamp(Math.min((width - 60) / bw, (height - TB - 60) / bh), BoardViewState.MIN_ZOOM, 1.5f);
        centerOn((minX + maxX) / 2, (minY + maxY) / 2);
    }

    // ------------------------------------------------------------------ consultas

    private boolean hidden(InvestigationElement e) {
        return e.groupId() != null && state.collapsed.contains(e.groupId()) && model.groups.containsKey(e.groupId());
    }

    /** Limites (x0, y0, x1, y1) dos membros de um grupo em coordenadas do quadro, ou null se vazio. */
    private float[] groupBounds(UUID group) {
        float[] b = null;
        for (InvestigationElement e : model.elements.values()) {
            if (!group.equals(e.groupId())) continue;
            if (b == null) b = new float[]{e.x(), e.y(), e.x() + e.width(), e.y() + e.height()};
            else {
                b[0] = Math.min(b[0], e.x());
                b[1] = Math.min(b[1], e.y());
                b[2] = Math.max(b[2], e.x() + e.width());
                b[3] = Math.max(b[3], e.y() + e.height());
            }
        }
        if (b == null) return null;
        return new float[]{b[0] - GROUP_PAD, b[1] - GROUP_PAD, b[2] + GROUP_PAD, b[3] + GROUP_PAD};
    }

    /** Ponto onde as linhas de um elemento se prendem (o centro da pasta, se o grupo estiver recolhido). */
    private float[] anchor(InvestigationElement e) {
        if (hidden(e)) {
            float[] b = groupBounds(e.groupId());
            if (b != null) return new float[]{b[0] + FOLDER_W / 2, b[1] + FOLDER_H / 2};
        }
        return new float[]{e.centerX(), e.centerY()};
    }

    private ItemStack stackOf(InvestigationElement e) {
        return itemCache.computeIfAbsent(e.id(), k -> ItemStack.of(e.data().getCompound(BoardRules.ITEM)));
    }

    private boolean matches(InvestigationElement e) {
        String q = state.search.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return true;
        StringBuilder hay = new StringBuilder(e.title()).append(' ').append(e.category()).append(' ')
                .append(Component.translatable(e.type().translationKey()).getString());
        if (e.type() == ElementType.NOTE) hay.append(' ').append(BoardRules.noteText(e));
        if (e.type() == ElementType.ITEM || e.type() == ElementType.BLOCK) {
            var key = ForgeRegistries.ITEMS.getKey(stackOf(e).getItem());
            if (key != null) hay.append(' ').append(key);
        }
        return hay.toString().toLowerCase(Locale.ROOT).contains(q);
    }

    private List<InvestigationElement> searchResults() {
        List<InvestigationElement> out = new ArrayList<>();
        if (state.search.isBlank()) return out;
        for (InvestigationElement e : model.elements.values()) if (matches(e)) out.add(e);
        return out;
    }

    /** Coordenadas locais (relativas ao centro, sem rotação) de um ponto do quadro. */
    private static float[] local(InvestigationElement e, float px, float py) {
        double r = Math.toRadians(-e.rotation());
        float dx = px - e.centerX(), dy = py - e.centerY();
        return new float[]{(float) (dx * Math.cos(r) - dy * Math.sin(r)), (float) (dx * Math.sin(r) + dy * Math.cos(r))};
    }

    private InvestigationElement elementAt(double mx, double my) {
        float px = wx(mx), py = wy(my);
        List<InvestigationElement> list = drawOrder();
        for (int i = list.size() - 1; i >= 0; i--) {
            InvestigationElement e = list.get(i);
            if (hidden(e)) continue;
            float[] l = local(e, px, py);
            if (Math.abs(l[0]) <= e.width() / 2 && Math.abs(l[1]) <= e.height() / 2) return e;
        }
        return null;
    }

    private float handleSize() {
        return Math.max(6f, 8f / state.zoom);
    }

    private boolean onResizeHandle(InvestigationElement e, double mx, double my) {
        float[] l = local(e, wx(mx), wy(my));
        float hs = handleSize();
        return l[0] >= e.width() / 2 - hs && l[0] <= e.width() / 2 && l[1] >= e.height() / 2 - hs && l[1] <= e.height() / 2;
    }

    private UUID groupTabAt(double mx, double my) {
        for (InvestigationGroup g : model.groups.values()) {
            if (state.collapsed.contains(g.id())) continue;
            float[] b = groupBounds(g.id());
            if (b == null) continue;
            int x = (int) sx(b[0]), y = (int) sy(b[1]);
            int w = font.width(g.name()) + 16;
            if (CloseLookUi.inside(mx, my, x, y - 12, w, 12)) return g.id();
        }
        return null;
    }

    private UUID folderAt(double mx, double my) {
        float px = wx(mx), py = wy(my);
        for (UUID g : state.collapsed) {
            float[] b = groupBounds(g);
            if (b != null && px >= b[0] && px <= b[0] + FOLDER_W && py >= b[1] && py <= b[1] + FOLDER_H) return g;
        }
        return null;
    }

    private InvestigationRelation relationAt(double mx, double my) {
        InvestigationRelation best = null;
        double bestD = 5;
        for (InvestigationRelation r : model.relations.values()) {
            InvestigationElement a = model.elements.get(r.from()), b = model.elements.get(r.to());
            if (a == null || b == null) continue;
            float[] pa = anchor(a), pb = anchor(b);
            double d = distToSegment(mx, my, sx(pa[0]), sy(pa[1]), sx(pb[0]), sy(pb[1]));
            if (d < bestD) {
                bestD = d;
                best = r;
            }
        }
        return best;
    }

    private static double distToSegment(double px, double py, double x1, double y1, double x2, double y2) {
        double dx = x2 - x1, dy = y2 - y1, len2 = dx * dx + dy * dy;
        double t = len2 == 0 ? 0 : Mth.clamp(((px - x1) * dx + (py - y1) * dy) / len2, 0, 1);
        double cx = x1 + t * dx, cy = y1 + t * dy;
        return Math.sqrt((px - cx) * (px - cx) + (py - cy) * (py - cy));
    }

    /** Ordem de desenho: criação, com o selecionado/arrastado por cima. */
    private List<InvestigationElement> drawOrder() {
        List<InvestigationElement> list = new ArrayList<>(model.elements.values());
        UUID top = dragId != null && drag != Drag.NONE ? dragId : state.selected;
        if (top != null) {
            InvestigationElement e = model.elements.get(top);
            if (e != null && list.remove(e)) list.add(e);
        }
        return list;
    }

    // ------------------------------------------------------------------ interface

    @Override
    protected void init() {
        active = this;
        if (!state.initialized) {
            centerOnContent();
            state.initialized = true;
        }
        int x = width - 6;
        x -= 56;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.done"), b -> onClose()).bounds(x, 3, 56, 20).build());
        x -= 60;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.details"), b -> {
            forget();
            NetworkHandler.sendToServer(new C2SOpenInvestigation(view.investigationId(), view.context()));
        }).bounds(x, 3, 58, 20).build());
        x -= 58;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.groups"),
                b -> Minecraft.getInstance().setScreen(new GroupsScreen(this, null, null))).bounds(x, 3, 56, 20).build());
        if (can(InvestigationPermission.ADD_ELEMENTS)) {
            x -= 50;
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.add_item"),
                    b -> openItemPicker(centerWorldX(), centerWorldY())).bounds(x, 3, 48, 20).build());
        }
        if (can(InvestigationPermission.ATTACH_DOCUMENTS)) {
            x -= 50;
            int bx = x;
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.add_document"),
                    b -> openDocumentMenu(bx, TB, centerWorldX(), centerWorldY())).bounds(x, 3, 48, 20).build());
        }
        if (can(InvestigationPermission.CREATE_NOTES)) {
            x -= 50;
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.add_note"),
                    b -> openNoteCreator(centerWorldX(), centerWorldY(), null)).bounds(x, 3, 48, 20).build());
        }
        int searchW = Mth.clamp(x - 160, 60, 140);
        x -= searchW + 6;
        searchBox = new EditBox(font, x, 5, searchW, 16, Component.translatable("closelook.field.search"));
        searchBox.setMaxLength(48);
        searchBox.setHint(Component.translatable("closelook.field.search").withStyle(ChatFormatting.DARK_GRAY));
        searchBox.setValue(state.search);
        searchBox.setResponder(s -> {
            state.search = s;
            searchCursor = -1;
        });
        addRenderableWidget(searchBox);
    }

    private boolean atLimit() {
        return model.elements.size() >= view.maxElements();
    }

    private void openNoteCreator(float x, float y, UUID linked) {
        if (atLimit()) {
            minecraft.gui.setOverlayMessage(Component.translatable("closelook.board.status.limit_reached"), false);
            return;
        }
        minecraft.setScreen(ElementEditScreen.createNote(this, x, y, linked));
    }

    private void openItemPicker(float x, float y) {
        if (atLimit()) {
            minecraft.gui.setOverlayMessage(Component.translatable("closelook.board.status.limit_reached"), false);
            return;
        }
        minecraft.setScreen(new ItemPickScreen(this, x, y));
    }

    /** Menu "documento": criar um novo direto no quadro ou anexar um do inventário. */
    private void openDocumentMenu(int sx, int sy, float x, float y) {
        ContextMenu m = new ContextMenu();
        m.add(Component.translatable("closelook.board.menu.new_document"), () -> newDocument(x, y));
        m.add(Component.translatable("closelook.board.menu.attach_document"), () -> attachDocument(x, y));
        m.add(Component.translatable("closelook.board.menu.new_character"), () -> newCharacter(x, y));
        m.add(Component.translatable("closelook.board.menu.attach_character"), () -> attachCharacter(x, y));
        m.add(Component.translatable("closelook.board.menu.attach_external"), () -> attachExternal(x, y));
        m.open(font, sx, sy, width, height);
        menu = m;
    }

    private void newCharacter(float x, float y) {
        if (atLimit()) {
            minecraft.gui.setOverlayMessage(Component.translatable("closelook.board.status.limit_reached"), false);
            return;
        }
        minecraft.setScreen(br.com.closelook.client.character.CharacterCreateScreen.forBoard(this, x, y));
    }

    private void attachCharacter(float x, float y) {
        if (atLimit()) {
            minecraft.gui.setOverlayMessage(Component.translatable("closelook.board.status.limit_reached"), false);
            return;
        }
        minecraft.setScreen(new SlotPickScreen(this, Component.translatable("closelook.screen.attach_character.title"),
                Component.translatable("closelook.screen.attach.hint"), st -> br.com.closelook.item.CharacterSheetItem.sheetId(st) != null,
                slot -> send(C2SBoardOp.addCharacter(view.investigationId(), view.context(), x, y, slot))));
    }

    /** Livro ou fotografia de outro mod: escolhe o item e depois anexar, transferir ou copiar. */
    private void attachExternal(float x, float y) {
        if (atLimit()) {
            minecraft.gui.setOverlayMessage(Component.translatable("closelook.board.status.limit_reached"), false);
            return;
        }
        minecraft.setScreen(new SlotPickScreen(this, Component.translatable("closelook.screen.attach_external.title"),
                Component.translatable("closelook.screen.attach_external.hint"), br.com.closelook.compat.CompatRegistry::isExternal,
                slot -> {
                    ContextMenu m = new ContextMenu();
                    for (br.com.closelook.core.ExternalService.Action a : br.com.closelook.core.ExternalService.Action.values())
                        m.add(Component.translatable("closelook.compat.action." + a.name().toLowerCase()), () -> NetworkHandler.sendToServer(
                                new br.com.closelook.network.packets.C2SAttachExternal(view.investigationId(), view.context(), x, y, slot, a)));
                    m.open(font, width / 2 - 60, height / 2 - 20, width, height);
                    menu = m;
                }));
    }

    private void newDocument(float x, float y) {
        if (atLimit()) {
            minecraft.gui.setOverlayMessage(Component.translatable("closelook.board.status.limit_reached"), false);
            return;
        }
        minecraft.setScreen(DocumentCreateScreen.forBoard(this, x, y));
    }

    private void attachDocument(float x, float y) {
        if (atLimit()) {
            minecraft.gui.setOverlayMessage(Component.translatable("closelook.board.status.limit_reached"), false);
            return;
        }
        minecraft.setScreen(new SlotPickScreen(this, Component.translatable("closelook.screen.attach.title"),
                Component.translatable("closelook.screen.attach.hint"), st -> DocumentItem.documentId(st) != null,
                slot -> send(C2SBoardOp.addDocument(view.investigationId(), view.context(), x, y, slot))));
    }

    private DocContext docContext(InvestigationElement e) {
        return DocContext.board(view.investigationId(), e.id(), view.context());
    }

    private void confirm(Component title, Component message, Runnable onYes) {
        minecraft.setScreen(new ConfirmScreen(yes -> {
            if (yes) onYes.run();
            minecraft.setScreen(this);
        }, title, message));
    }

    private void deleteElement(InvestigationElement e) {
        confirm(Component.translatable("closelook.board.confirm.delete_element"), Component.literal(e.title()),
                () -> send(C2SBoardOp.remove(view.investigationId(), view.context(), e.id())));
    }

    private void deleteRelation(InvestigationRelation r) {
        confirm(Component.translatable("closelook.board.confirm.delete_relation"), Component.literal(r.label()),
                () -> send(C2SBoardOp.removeRelation(view.investigationId(), view.context(), r.id())));
    }

    public void deleteGroup(InvestigationGroup g) {
        confirm(Component.translatable("closelook.board.confirm.delete_group"),
                Component.translatable("closelook.board.confirm.delete_group_detail", g.name()),
                () -> send(C2SBoardOp.removeGroup(view.investigationId(), view.context(), g.id())));
    }

    public void toggleGroup(UUID group) {
        if (!state.collapsed.remove(group)) state.collapsed.add(group);
    }

    /** Expande o grupo e centraliza a visão nele. */
    public void focusGroup(UUID group) {
        state.collapsed.remove(group);
        float[] b = groupBounds(group);
        if (b != null) centerOn((b[0] + b[2]) / 2, (b[1] + b[3]) / 2);
    }

    public boolean isCollapsed(UUID group) {
        return state.collapsed.contains(group);
    }

    private void openElement(InvestigationElement e) {
        if (BoardRules.characterId(e) != null) {
            NetworkHandler.sendToServer(br.com.closelook.network.packets.C2SCharacterOp.simple(docContext(e),
                    br.com.closelook.network.packets.C2SCharacterOp.Op.OPEN));
            return;
        }
        if (BoardRules.documentId(e) != null) {
            NetworkHandler.sendToServer(new C2SOpenDocument(docContext(e), false));
            return;
        }
        minecraft.setScreen(ElementEditScreen.edit(this, e));
    }

    // ------------------------------------------------------------------ menu contextual

    private void openMenu(double mx, double my) {
        ContextMenu m = new ContextMenu();
        UUID tab = groupTabAt(mx, my);
        UUID folder = tab == null ? folderAt(mx, my) : null;
        InvestigationElement e = tab == null && folder == null ? elementAt(mx, my) : null;
        InvestigationRelation r = tab == null && folder == null && e == null ? relationAt(mx, my) : null;
        float px = wx(mx), py = wy(my);
        UUID inv = view.investigationId();
        if (tab != null || folder != null) {
            InvestigationGroup g = model.groups.get(tab != null ? tab : folder);
            m.add(Component.translatable(isCollapsed(g.id()) ? "closelook.board.menu.expand" : "closelook.board.menu.collapse"),
                    () -> toggleGroup(g.id()));
            m.add(Component.translatable("closelook.board.menu.group_details"),
                    () -> minecraft.setScreen(new GroupsScreen(this, null, g.id())));
            if (can(InvestigationPermission.MOVE_ELEMENTS))
                m.add(Component.translatable("closelook.board.menu.delete_group"), () -> deleteGroup(g));
        } else if (e != null) {
            state.selected = e.id();
            m.add(Component.translatable("closelook.board.menu.open"), () -> openElement(e));
            boolean isDoc = BoardRules.documentId(e) != null || BoardRules.characterId(e) != null;
            if (isDoc && can(InvestigationPermission.EDIT_ELEMENTS))
                m.add(Component.translatable("closelook.board.menu.board_properties"),
                        () -> minecraft.setScreen(ElementEditScreen.edit(this, e)));
            if (isDoc && e.type() != ElementType.BOOK && can(InvestigationPermission.MOVE_ELEMENTS)) {
                boolean fixed = e.displayMode() == InvestigationElement.DisplayMode.FIXED;
                m.add(Component.translatable(fixed ? "closelook.board.menu.compact" : "closelook.board.menu.fixed"),
                        () -> send(C2SBoardOp.setDisplay(inv, view.context(), e.id(), fixed
                                ? InvestigationElement.DisplayMode.COMPACT : InvestigationElement.DisplayMode.FIXED)));
            }
            if (can(InvestigationPermission.CREATE_NOTES))
                m.add(Component.translatable("closelook.board.menu.linked_note"),
                        () -> openNoteCreator(e.x() + e.width() + 16, e.y(), e.id()));
            if (can(InvestigationPermission.CREATE_RELATIONS) && model.elements.size() > 1)
                m.add(Component.translatable("closelook.board.menu.connect"), () -> connectFrom = e.id());
            if (can(InvestigationPermission.MOVE_ELEMENTS))
                m.add(Component.translatable("closelook.board.menu.group"),
                        () -> minecraft.setScreen(new GroupsScreen(this, e.id(), e.groupId())));
            if (can(InvestigationPermission.EDIT_ELEMENTS))
                m.add(Component.translatable("closelook.board.menu.delete"), () -> deleteElement(e));
        } else if (r != null) {
            state.selectedRelation = r.id();
            m.add(Component.translatable("closelook.board.menu.open_relation"),
                    () -> minecraft.setScreen(RelationEditScreen.edit(this, r)));
            if (can(InvestigationPermission.CREATE_RELATIONS))
                m.add(Component.translatable("closelook.board.menu.delete_relation"), () -> deleteRelation(r));
        } else {
            if (can(InvestigationPermission.CREATE_NOTES))
                m.add(Component.translatable("closelook.board.menu.note_here"), () -> openNoteCreator(px, py, null));
            if (can(InvestigationPermission.ADD_ELEMENTS))
                m.add(Component.translatable("closelook.board.menu.item_here"), () -> openItemPicker(px, py));
            if (can(InvestigationPermission.ATTACH_DOCUMENTS)) {
                m.add(Component.translatable("closelook.board.menu.new_document"), () -> newDocument(px, py));
                m.add(Component.translatable("closelook.board.menu.attach_document"), () -> attachDocument(px, py));
                m.add(Component.translatable("closelook.board.menu.new_character"), () -> newCharacter(px, py));
                m.add(Component.translatable("closelook.board.menu.attach_external"), () -> attachExternal(px, py));
            }
            if (can(InvestigationPermission.MOVE_ELEMENTS))
                m.add(Component.translatable("closelook.board.menu.new_group"),
                        () -> minecraft.setScreen(new GroupsScreen(this, null, null)));
            m.add(Component.translatable("closelook.board.menu.fit"), this::centerOnContent);
            m.add(Component.translatable("closelook.board.menu.reset_zoom"), () -> {
                float cx = centerWorldX(), cy = centerWorldY();
                state.zoom = 1f;
                centerOn(cx, cy);
            });
        }
        if (m.isEmpty()) return;
        m.open(font, (int) mx, (int) my, width, height);
        menu = m;
    }

    // ------------------------------------------------------------------ entrada

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (menu != null) {
            ContextMenu m = menu;
            menu = null;
            if (m.click(mx, my)) return true;
            if (m.contains(mx, my)) return true;
        }
        if (my < TB) return super.mouseClicked(mx, my, button);
        setFocused(null);
        if (searchBox != null) searchBox.setFocused(false);
        if (button == 1) {
            connectFrom = null;
            openMenu(mx, my);
            return true;
        }
        if (button != 0) return false;

        if (connectFrom != null) {
            InvestigationElement target = elementAt(mx, my);
            UUID from = connectFrom;
            connectFrom = null;
            if (target != null && !target.id().equals(from))
                minecraft.setScreen(RelationEditScreen.create(this, from, target.id()));
            return true;
        }
        UUID tab = groupTabAt(mx, my);
        if (tab != null) {
            toggleGroup(tab);
            return true;
        }
        UUID folder = folderAt(mx, my);
        if (folder != null) {
            toggleGroup(folder);
            return true;
        }
        boolean canMove = can(InvestigationPermission.MOVE_ELEMENTS);
        InvestigationElement sel = state.selected == null ? null : model.elements.get(state.selected);
        if (sel != null && canMove && !hidden(sel) && onResizeHandle(sel, mx, my)) {
            beginDrag(Drag.RESIZE, sel, mx, my);
            return true;
        }
        InvestigationElement e = elementAt(mx, my);
        if (e != null && hasControlDown()) {
            // Ctrl + clique: soma o elemento à seleção (com o que já estava selecionado) e já permite arrastar todos.
            if (state.selected != null && model.elements.containsKey(state.selected)) state.multi.add(state.selected);
            toggleOff = state.multi.contains(e.id()) ? e.id() : null;
            state.multi.add(e.id());
            state.selected = e.id();
            state.selectedRelation = null;
            lastClickId = null;
            if (canMove) beginDrag(Drag.MOVE, e, mx, my);
            return true;
        }
        if (e != null && !state.multi.contains(e.id())) state.multi.clear();
        if (e != null) {
            state.selected = e.id();
            state.selectedRelation = null;
            long now = Util.getMillis();
            if (e.id().equals(lastClickId) && now - lastClickTime < DOUBLE_CLICK_MS) {
                lastClickId = null;
                openElement(e);
                return true;
            }
            lastClickId = e.id();
            lastClickTime = now;
            if (canMove) beginDrag(Drag.MOVE, e, mx, my);
            return true;
        }
        InvestigationRelation r = relationAt(mx, my);
        if (r != null) {
            state.selectedRelation = r.id();
            state.selected = null;
            return true;
        }
        state.selected = null;
        state.selectedRelation = null;
        state.multi.clear();
        drag = Drag.PAN;
        pressX = mx;
        pressY = my;
        return true;
    }

    private void beginDrag(Drag kind, InvestigationElement e, double mx, double my) {
        drag = kind;
        dragId = e.id();
        dragMoved = false;
        pressX = mx;
        pressY = my;
        startX = e.x();
        startY = e.y();
        startW = e.width();
        startH = e.height();
        dragOffX = wx(mx) - e.x();
        dragOffY = wy(my) - e.y();
        groupStart.clear();
        if (kind == Drag.MOVE && state.multi.contains(e.id()))
            for (UUID id : state.multi) {
                InvestigationElement o = model.elements.get(id);
                if (o != null && !hidden(o)) groupStart.put(id, new float[]{o.x(), o.y()});
            }
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (button != 0 || drag == Drag.NONE) return super.mouseDragged(mx, my, button, dx, dy);
        if (drag == Drag.PAN) {
            state.panX += (float) dx;
            state.panY += (float) dy;
            return true;
        }
        InvestigationElement e = model.elements.get(dragId);
        if (e == null) {
            drag = Drag.NONE;
            return true;
        }
        if (!dragMoved && Math.abs(mx - pressX) + Math.abs(my - pressY) < 3) return true;
        dragMoved = true;
        if (drag == Drag.MOVE) {
            e.setPosition(BoardRules.clampCoord(wx(mx) - dragOffX), BoardRules.clampCoord(wy(my) - dragOffY));
            float ddx = e.x() - startX, ddy = e.y() - startY;
            for (var g : groupStart.entrySet()) {
                if (g.getKey().equals(e.id())) continue;
                InvestigationElement o = model.elements.get(g.getKey());
                if (o != null) o.setPosition(BoardRules.clampCoord(g.getValue()[0] + ddx), BoardRules.clampCoord(g.getValue()[1] + ddy));
            }
        } else {
            // Redimensiona no eixo do elemento, mantendo o canto superior esquerdo do retângulo sem rotação.
            double r = Math.toRadians(-e.rotation());
            float ddx = (float) ((mx - pressX) / state.zoom), ddy = (float) ((my - pressY) / state.zoom);
            float lx = (float) (ddx * Math.cos(r) - ddy * Math.sin(r));
            float ly = (float) (ddx * Math.sin(r) + ddy * Math.cos(r));
            e.setSize(BoardRules.clampSize(startW + lx), BoardRules.clampSize(startH + ly));
            e.setPosition(startX, startY);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button == 0 && drag != Drag.NONE) {
            InvestigationElement e = dragId == null ? null : model.elements.get(dragId);
            if (e != null && !dragMoved && toggleOff != null && toggleOff.equals(e.id())) {
                state.multi.remove(e.id());
                if (e.id().equals(state.selected)) state.selected = state.multi.isEmpty() ? null : state.multi.iterator().next();
            }
            toggleOff = null;
            if (e != null && dragMoved && drag == Drag.MOVE && !groupStart.isEmpty()) {
                for (var g : groupStart.entrySet()) {
                    InvestigationElement o = model.elements.get(g.getKey());
                    if (o != null && (o.x() != g.getValue()[0] || o.y() != g.getValue()[1]))
                        send(C2SBoardOp.move(view.investigationId(), view.context(), o.id(), o.x(), o.y()));
                }
            } else if (e != null && dragMoved) {
                if (drag == Drag.MOVE && (e.x() != startX || e.y() != startY))
                    send(C2SBoardOp.move(view.investigationId(), view.context(), e.id(), e.x(), e.y()));
                else if (drag == Drag.RESIZE && (e.width() != startW || e.height() != startH))
                    send(C2SBoardOp.transform(view.investigationId(), view.context(), e.id(), e.width(), e.height(),
                            e.rotation(), e.scale()));
            }
            drag = Drag.NONE;
            dragId = null;
            groupStart.clear();
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (my < TB) return false;
        // Ctrl + rodinha: gira o elemento sob o mouse (ou os selecionados) de 15 em 15 graus; com Shift, de 5 em 5.
        if (hasControlDown()) {
            if (!can(InvestigationPermission.MOVE_ELEMENTS)) return true;
            java.util.Set<UUID> ids = new java.util.LinkedHashSet<>();
            InvestigationElement under = elementAt(mx, my);
            if (under != null && (state.multi.contains(under.id()) || under.id().equals(state.selected))) {
                ids.addAll(state.multi);
                if (state.selected != null) ids.add(state.selected);
            } else if (under != null) ids.add(under.id());
            else {
                ids.addAll(state.multi);
                if (state.selected != null) ids.add(state.selected);
            }
            float step = (hasShiftDown() ? 5f : 15f) * (delta > 0 ? 1 : -1);
            for (UUID id : ids) {
                InvestigationElement e = model.elements.get(id);
                if (e == null) continue;
                e.setRotation(BoardRules.wrapRotation(e.rotation() + step));
                send(C2SBoardOp.transform(view.investigationId(), view.context(), e.id(), e.width(), e.height(), e.rotation(), e.scale()));
            }
            return true;
        }
        float before = state.zoom;
        float z = Mth.clamp(before * (delta > 0 ? 1.12f : 1 / 1.12f), BoardViewState.MIN_ZOOM, BoardViewState.MAX_ZOOM);
        if (z == before) return true;
        float wxp = wx(mx), wyp = wy(my);
        state.zoom = z;
        state.panX = (float) (mx - wxp * z);
        state.panY = (float) (my - TB - wyp * z);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE && (menu != null || connectFrom != null)) {
            menu = null;
            connectFrom = null;
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && state.multi.size() > 1) {
            state.multi.clear();
            return true;
        }
        boolean typing = searchBox != null && searchBox.isFocused();
        if (typing && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            List<InvestigationElement> results = searchResults();
            if (!results.isEmpty()) {
                searchCursor = (searchCursor + 1) % results.size();
                InvestigationElement e = results.get(searchCursor);
                if (hidden(e)) state.collapsed.remove(e.groupId());
                state.selected = e.id();
                centerOn(e.centerX(), e.centerY());
            }
            return true;
        }
        if (!typing && (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE)) {
            // Vários selecionados (Ctrl + clique): apaga todos de uma vez, com uma confirmação só.
            java.util.Set<UUID> many = new java.util.LinkedHashSet<>(state.multi);
            if (state.selected != null) many.add(state.selected);
            many.removeIf(id -> !model.elements.containsKey(id));
            if (many.size() > 1 && can(InvestigationPermission.EDIT_ELEMENTS)) {
                confirm(Component.translatable("closelook.board.confirm.delete_many", many.size()),
                        Component.translatable("closelook.board.confirm.delete_many_detail"), () -> {
                            for (UUID id : many) send(C2SBoardOp.remove(view.investigationId(), view.context(), id));
                            state.multi.clear();
                            state.selected = null;
                        });
                return true;
            }
            InvestigationElement e = state.selected == null ? null : model.elements.get(state.selected);
            if (e != null && can(InvestigationPermission.EDIT_ELEMENTS)) {
                deleteElement(e);
                return true;
            }
            InvestigationRelation r = state.selectedRelation == null ? null : model.relations.get(state.selectedRelation);
            if (r != null && can(InvestigationPermission.CREATE_RELATIONS)) {
                deleteRelation(r);
                return true;
            }
        }
        return super.keyPressed(key, scan, mods);
    }

    // ------------------------------------------------------------------ desenho

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, TB, width, height, CORK);
        renderGrid(g);
        g.enableScissor(0, TB, width, height);
        renderGroupFrames(g);
        renderLinks(g);
        renderRelationLines(g);
        List<InvestigationElement> order = drawOrder();
        boolean searching = !state.search.isBlank();
        for (InvestigationElement e : order) {
            if (hidden(e)) continue;
            g.flush();
            RenderSystem.clear(256, Minecraft.ON_OSX);
            renderElement(g, e, searching && !matches(e));
        }
        g.flush();
        RenderSystem.clear(256, Minecraft.ON_OSX);
        renderFolders(g);
        renderRelationLabels(g);
        if (connectFrom != null) {
            InvestigationElement from = model.elements.get(connectFrom);
            if (from != null) {
                float[] a = anchor(from);
                line(g, sx(a[0]), sy(a[1]), mx, my, 2, 0xFF000000 | BoardRules.DEFAULT_RELATION_COLOR);
            }
        }
        g.disableScissor();
        renderToolbar(g);
        super.render(g, mx, my, pt);
        if (menu != null) menu.render(g, font, mx, my);
        else if (my > TB && drag == Drag.NONE) {
            renderHoverPreview(g, mx, my);
            renderHoverTooltip(g, mx, my);
        }
    }

    private void renderGrid(GuiGraphics g) {
        float step = 32 * state.zoom;
        if (step < 8) step *= 4;
        float ox = ((state.panX % step) + step) % step;
        float oy = ((state.panY % step) + step) % step;
        for (float x = ox; x < width; x += step)
            for (float y = TB + oy; y < height; y += step) g.fill((int) x, (int) y, (int) x + 1, (int) y + 1, CORK_DOT);
    }

    private void renderToolbar(GuiGraphics g) {
        g.fill(0, 0, width, TB, CloseLookUi.FOLDER_TAB);
        g.fill(0, TB - 1, width, TB, CloseLookUi.ACCENT);
        int titleMax = (searchBox == null ? width / 3 : searchBox.getX()) - 12;
        g.drawString(font, CloseLookUi.ellipsize(font, view.name(), Math.max(20, titleMax)), 8, 5, CloseLookUi.PAPER, false);
        Component status = pendingOps > 0 ? Component.translatable("closelook.board.saving")
                : Component.translatable("closelook.board.saved");
        String info = Math.round(state.zoom * 100) + "% · " + model.elements.size() + "/" + view.maxElements() + " · "
                + status.getString();
        g.drawString(font, CloseLookUi.ellipsize(font, info, Math.max(20, titleMax)), 8, 15, CloseLookUi.MUTED, false);
        if (!state.search.isBlank()) {
            Component found = Component.translatable("closelook.board.search_results", searchResults().size());
            g.drawString(font, found, 8, TB + 6, CloseLookUi.PAPER, true);
        }
        if (connectFrom != null) {
            Component hint = Component.translatable("closelook.board.connect_hint");
            g.drawString(font, hint, (width - font.width(hint)) / 2, TB + 6, CloseLookUi.PAPER, true);
        }
    }

    private void renderGroupFrames(GuiGraphics g) {
        for (InvestigationGroup grp : model.groups.values()) {
            if (state.collapsed.contains(grp.id())) continue;
            float[] b = groupBounds(grp.id());
            if (b == null) continue;
            int x0 = (int) sx(b[0]), y0 = (int) sy(b[1]), x1 = (int) sx(b[2]), y1 = (int) sy(b[3]);
            int c = 0xFF000000 | grp.color();
            g.fill(x0, y0, x1, y1, 0x30000000 | grp.color());
            g.fill(x0, y0, x1, y0 + 1, c);
            g.fill(x0, y1 - 1, x1, y1, c);
            g.fill(x0, y0, x0 + 1, y1, c);
            g.fill(x1 - 1, y0, x1, y1, c);
            int tw = font.width(grp.name()) + 16;
            g.fill(x0, y0 - 12, x0 + tw, y0, c);
            g.drawString(font, "▾ " + grp.name(), x0 + 3, y0 - 10, 0xFFFFFFFF, false);
        }
    }

    private void renderFolders(GuiGraphics g) {
        for (UUID id : state.collapsed) {
            InvestigationGroup grp = model.groups.get(id);
            float[] b = groupBounds(id);
            if (grp == null || b == null) continue;
            int x0 = (int) sx(b[0]), y0 = (int) sy(b[1]);
            int w = (int) (FOLDER_W * state.zoom), h = (int) (FOLDER_H * state.zoom);
            int c = 0xFF000000 | grp.color();
            g.fill(x0 + 2, y0 + 2, x0 + w + 2, y0 + h + 2, CloseLookUi.PAPER_SHADOW);
            g.fill(x0, y0 - 5, x0 + w / 3, y0, c);
            g.fill(x0, y0, x0 + w, y0 + h, c);
            g.fill(x0 + 2, y0 + 2, x0 + w - 2, y0 + h - 2, 0xFFD8C08C);
            g.drawString(font, CloseLookUi.ellipsize(font, "▸ " + grp.name(), Math.max(10, w - 8)), x0 + 5, y0 + 5, CloseLookUi.INK, false);
            Component count = Component.translatable("closelook.board.group_count", model.membersOf(id).size());
            g.drawString(font, CloseLookUi.ellipsize(font, count.getString(), Math.max(10, w - 8)), x0 + 5, y0 + 17,
                    CloseLookUi.INK_SOFT, false);
        }
    }

    private void renderLinks(GuiGraphics g) {
        for (InvestigationElement e : model.elements.values()) {
            UUID target = BoardRules.linked(e);
            InvestigationElement t = target == null ? null : model.elements.get(target);
            if (t == null || (hidden(e) && hidden(t))) continue;
            float[] a = anchor(e), b = anchor(t);
            dashed(g, sx(a[0]), sy(a[1]), sx(b[0]), sy(b[1]), 0xCC3A2F27);
        }
    }

    private void renderRelationLines(GuiGraphics g) {
        for (InvestigationRelation r : model.relations.values()) {
            InvestigationElement a = model.elements.get(r.from()), b = model.elements.get(r.to());
            if (a == null || b == null) continue;
            float[] pa = anchor(a), pb = anchor(b);
            boolean sel = r.id().equals(state.selectedRelation);
            if (sel) line(g, sx(pa[0]), sy(pa[1]), sx(pb[0]), sy(pb[1]), 5, 0xAAFFFFFF);
            line(g, sx(pa[0]), sy(pa[1]), sx(pb[0]), sy(pb[1]), 2, 0xFF000000 | r.color());
        }
    }

    private void renderRelationLabels(GuiGraphics g) {
        for (InvestigationRelation r : model.relations.values()) {
            String text = !r.label().isEmpty() ? r.label() : r.relationType();
            if (text.isEmpty()) continue;
            InvestigationElement a = model.elements.get(r.from()), b = model.elements.get(r.to());
            if (a == null || b == null) continue;
            float[] pa = anchor(a), pb = anchor(b);
            int cx = (int) ((sx(pa[0]) + sx(pb[0])) / 2), cy = (int) ((sy(pa[1]) + sy(pb[1])) / 2);
            String shown = CloseLookUi.ellipsize(font, text, 120);
            int w = font.width(shown) + 6;
            g.fill(cx - w / 2, cy - 6, cx + w / 2, cy + 6, 0xFF000000 | r.color());
            g.fill(cx - w / 2 + 1, cy - 5, cx + w / 2 - 1, cy + 5, CloseLookUi.PAPER);
            g.drawString(font, shown, cx - w / 2 + 3, cy - 4, CloseLookUi.INK, false);
        }
    }

    private void line(GuiGraphics g, float x1, float y1, float x2, float y2, int thickness, int color) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1) return;
        g.pose().pushPose();
        g.pose().translate(x1, y1, 0);
        g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        g.fill(0, -thickness / 2, Math.round(len), thickness - thickness / 2, color);
        g.pose().popPose();
    }

    private void dashed(GuiGraphics g, float x1, float y1, float x2, float y2, int color) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1) return;
        g.pose().pushPose();
        g.pose().translate(x1, y1, 0);
        g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        for (int s = 0; s < len; s += 10) g.fill(s, -1, Math.min(s + 6, Math.round(len)), 0, color);
        g.pose().popPose();
    }

    private void renderElement(GuiGraphics g, InvestigationElement e, boolean dim) {
        int w = Math.round(e.width()), h = Math.round(e.height());
        g.pose().pushPose();
        g.pose().translate(state.panX, TB + state.panY, 0);
        g.pose().scale(state.zoom, state.zoom, 1f);
        g.pose().translate(e.centerX(), e.centerY(), 0);
        if (e.rotation() != 0) g.pose().mulPose(Axis.ZP.rotationDegrees(e.rotation()));
        g.pose().translate(-w / 2f, -h / 2f, 0);

        g.fill(3, 3, w + 3, h + 3, CloseLookUi.PAPER_SHADOW);
        if (BoardRules.characterId(e) != null) renderCharacter(g, e, w, h);
        else if (BoardRules.documentId(e) != null) renderDocument(g, e, w, h);
        else switch (e.type()) {
            case NOTE -> renderNote(g, e, w, h);
            case ITEM, BLOCK -> renderItemCard(g, e, w, h);
            default -> renderGenericCard(g, e, w, h);
        }
        if (!e.category().isEmpty()) {
            String cat = CloseLookUi.ellipsize(font, "#" + e.category(), w - 8);
            g.drawString(font, cat, w - 4 - font.width(cat), h - 10, CloseLookUi.INK_SOFT, false);
        }
        if (dim) g.fill(0, 0, w, h, 0xB0302418);
        boolean selected = e.id().equals(state.selected) || state.multi.contains(e.id());
        if (selected) {
            int t = Math.max(1, Math.round(2 / state.zoom));
            g.fill(-t, -t, w + t, 0, CloseLookUi.ACCENT);
            g.fill(-t, h, w + t, h + t, CloseLookUi.ACCENT);
            g.fill(-t, 0, 0, h, CloseLookUi.ACCENT);
            g.fill(w, 0, w + t, h, CloseLookUi.ACCENT);
            if (can(InvestigationPermission.MOVE_ELEMENTS)) {
                int hs = Math.round(handleSize());
                g.fill(w - hs, h - hs, w, h, CloseLookUi.ACCENT);
                g.fill(w - hs + 1, h - hs + 1, w - 1, h - 1, CloseLookUi.PAPER);
            }
        }
        g.pose().popPose();
    }

    private void renderNote(GuiGraphics g, InvestigationElement e, int w, int h) {
        g.fill(0, 0, w, h, NOTE_PAPER);
        g.fill(0, 0, w, 5, 0xFF000000 | BoardRules.noteColor(e));
        if (BoardRules.linked(e) != null) g.fill(w / 2 - 2, 1, w / 2 + 2, 5, 0xFF3A2F27);
        int y = 8;
        if (!e.title().isEmpty()) {
            g.drawString(font, CloseLookUi.ellipsize(font, e.title(), w - 8), 4, y, CloseLookUi.INK, false);
            y += 11;
        }
        List<FormattedCharSequence> lines = font.split(Component.literal(BoardRules.noteText(e)), Math.max(10, w - 8));
        int bottom = h - (e.category().isEmpty() ? 4 : 12);
        for (FormattedCharSequence l : lines) {
            if (y + 9 > bottom) break;
            g.drawString(font, l, 4, y, CloseLookUi.INK_SOFT, false);
            y += 9;
        }
    }

    private void renderItemCard(GuiGraphics g, InvestigationElement e, int w, int h) {
        g.fill(0, 0, w, h, CloseLookUi.FOLDER_EDGE);
        g.fill(1, 1, w - 1, h - 1, ITEM_PAPER);
        ItemStack stack = stackOf(e);
        float area = Math.max(8, Math.min(w - 8, h - 24));
        float k = area / 16f * e.scale();
        g.pose().pushPose();
        g.pose().translate(w / 2f, 4 + area / 2f, 0);
        g.pose().scale(k, k, 1f);
        br.com.closelook.client.compat.ClientCompat.INSTANCE.renderIcon(g, stack, -8, -8);
        g.pose().popPose();
        if (stack.getCount() > 1) {
            String count = "×" + stack.getCount();
            g.drawString(font, count, w - 4 - font.width(count), 4, CloseLookUi.INK, false);
        }
        g.drawString(font, CloseLookUi.ellipsize(font, e.title(), w - 8), 4, h - (e.category().isEmpty() ? 12 : 21),
                CloseLookUi.INK, false);
    }

    /**
     * Documento no quadro: livros mostram só ícone e nome; os demais, a miniatura da primeira página
     * (conteúdo pedido sob demanda pelo UUID e revisão; imagens não viajam com o quadro).
     */
    private void renderDocument(GuiGraphics g, InvestigationElement e, int w, int h) {
        DocumentType type = DocumentType.byName(e.data().getString(BoardRules.DOC_TYPE));
        String title = DocumentScreen.displayTitle(e.title(), type);
        if (type == DocumentType.BOOK) {
            g.fill(0, 0, w, h, CloseLookUi.FOLDER_EDGE);
            g.fill(1, 1, w - 1, h - 1, ITEM_PAPER);
            float area = Math.max(8, Math.min(w - 8, h - 24));
            float k = area / 16f;
            g.pose().pushPose();
            g.pose().translate(w / 2f, 4 + area / 2f, 0);
            g.pose().scale(k, k, 1f);
            g.renderItem(DocumentItem.iconStack(type), -8, -8);
            g.pose().popPose();
            g.drawString(font, CloseLookUi.ellipsize(font, title, w - 8), 4, h - 12, CloseLookUi.INK, false);
            return;
        }
        drawDocumentPage(g, e, type, w, h);
        String docState = e.data().getString(BoardRules.DOC_STATE);
        if (!docState.isEmpty() && !docState.equals("ORIGINAL")) {
            g.fill(w - 9, 0, w, 9, 0xFFD9A45A);
            g.drawString(font, "C", w - 7, 1, CloseLookUi.INK, false);
        }
        if (state.zoom >= 0.5f) {
            g.pose().pushPose();
            g.pose().translate(0, h + 2, 0);
            float k = Math.min(1f, 1f / state.zoom);
            g.pose().scale(k, k, 1);
            String t = CloseLookUi.ellipsize(font, title, Math.round((w + 40) / k));
            g.fill(-1, -1, font.width(t) + 1, 9, 0xA0201A15);
            g.drawString(font, t, 0, 0, CloseLookUi.PAPER, false);
            g.pose().popPose();
        }
    }

    /** Ficha de personagem: foto (miniatura), faixa do tipo, nome e status. */
    private void renderCharacter(GuiGraphics g, InvestigationElement e, int w, int h) {
        var kind = br.com.closelook.character.CharacterKind.byName(e.data().getString(BoardRules.CHAR_KIND));
        var status = br.com.closelook.character.CharacterStatus.byName(e.data().getString(BoardRules.CHAR_STATUS));
        g.fill(0, 0, w, h, CloseLookUi.PAPER);
        g.fill(0, 0, w, 4, 0xFF000000 | kind.color());
        int photoH = Math.max(8, h - 30);
        int pw = w - 8;
        g.fill(4, 7, 4 + pw, 7 + photoH, 0xFFD8CDB5);
        String photo = e.data().getString(BoardRules.CHAR_PHOTO);
        if (!photo.isEmpty()) {
            br.com.closelook.client.document.ClientImages.Entry img = br.com.closelook.client.document.ClientImages.get(photo, docContext(e));
            if (img.state == br.com.closelook.client.document.ClientImages.State.READY && img.texture != null) {
                float k = Math.min(pw / (float) img.width, photoH / (float) img.height);
                int iw = Math.round(img.width * k), ih = Math.round(img.height * k);
                RenderSystem.enableBlend();
                g.blit(img.texture, 4 + (pw - iw) / 2, 7 + (photoH - ih) / 2, iw, ih, 0, 0, img.width, img.height, img.width, img.height);
            }
        } else {
            // silhueta simples quando não há foto
            int cx = 4 + pw / 2, cy = 7 + photoH / 2;
            int r = Math.max(3, Math.min(pw, photoH) / 6);
            g.fill(cx - r, cy - r * 2, cx + r, cy, 0xFF9C8F7A);
            g.fill(cx - r * 2, cy + 2, cx + r * 2, Math.min(7 + photoH, cy + r * 3), 0xFF9C8F7A);
        }
        g.drawString(font, CloseLookUi.ellipsize(font, e.title(), w - 8), 4, h - 21, CloseLookUi.INK, false);
        g.fill(4, h - 10, 8, h - 6, 0xFF000000 | status.color());
        g.drawString(font, CloseLookUi.ellipsize(font, Component.translatable(status.translationKey()).getString(), w - 16), 10, h - 11,
                CloseLookUi.INK_SOFT, false);
    }

    /** Primeira página do documento ajustada à área (w x h). */
    private void drawDocumentPage(GuiGraphics g, InvestigationElement e, DocumentType type, int w, int h) {
        DocumentView preview = ClientDocuments.preview(BoardRules.documentId(e), BoardRules.documentRevision(e), docContext(e));
        float k = Math.min(w / (float) type.pageWidth(), h / (float) type.pageHeight());
        g.pose().pushPose();
        g.pose().translate((w - type.pageWidth() * k) / 2f, (h - type.pageHeight() * k) / 2f, 0);
        g.pose().scale(k, k, 1);
        if (preview != null && !preview.pages().isEmpty()) {
            DocumentRenderer.drawPage(g, type, preview.pages().get(0), docContext(e));
        } else {
            RenderSystem.enableBlend();
            g.blit(DocumentRenderer.paper(type), 0, 0, type.pageWidth(), type.pageHeight(), 0, 0,
                    type == DocumentType.PHOTO ? 88 : 96, type == DocumentType.PHOTO ? 100 : 128,
                    type == DocumentType.PHOTO ? 88 : 96, type == DocumentType.PHOTO ? 100 : 128);
        }
        g.pose().popPose();
    }

    /**
     * Modo Hover (preferência do cliente): ampliação temporária do documento compacto sob o cursor.
     * Só desenha; o tamanho salvo na investigação não muda.
     */
    private void renderHoverPreview(GuiGraphics g, int mx, int my) {
        if (CloseLookConfig.CLIENT.documentDisplayMode.get() != CloseLookConfig.DocumentDisplayMode.HOVER) return;
        InvestigationElement e = elementAt(mx, my);
        if (e == null || BoardRules.documentId(e) == null || e.type() == ElementType.BOOK
                || e.displayMode() == InvestigationElement.DisplayMode.FIXED) return;
        DocumentType type = DocumentType.byName(e.data().getString(BoardRules.DOC_TYPE));
        int h = Math.min(240, height - TB - 20);
        int w = Math.round(h * type.pageWidth() / (float) type.pageHeight());
        int x = mx + 16 + w > width ? mx - 16 - w : mx + 16;
        int y = Mth.clamp(my - h / 2, TB + 4, height - h - 4);
        g.pose().pushPose();
        g.pose().translate(x, y, 300);
        g.fill(3, 3, w + 3, h + 3, 0x80000000);
        drawDocumentPage(g, e, type, w, h);
        g.pose().popPose();
    }

    private void renderGenericCard(GuiGraphics g, InvestigationElement e, int w, int h) {
        g.fill(0, 0, w, h, CloseLookUi.PAPER);
        g.fill(0, 0, 3, h, CloseLookUi.ACCENT);
        g.drawString(font, Component.translatable(e.type().translationKey()), 6, 4, CloseLookUi.INK_SOFT, false);
        g.drawString(font, CloseLookUi.ellipsize(font, e.title(), w - 10), 6, 16, CloseLookUi.INK, false);
    }

    private void renderHoverTooltip(GuiGraphics g, int mx, int my) {
        InvestigationElement e = elementAt(mx, my);
        if (e != null && BoardRules.characterId(e) != null) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(e.title()));
            lines.add(Component.translatable(br.com.closelook.character.CharacterKind.byName(e.data().getString(BoardRules.CHAR_KIND))
                    .translationKey()).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable(br.com.closelook.character.CharacterStatus.byName(e.data().getString(BoardRules.CHAR_STATUS))
                    .translationKey()).withStyle(ChatFormatting.DARK_AQUA));
            lines.add(Component.translatable("closelook.board.open_hint").withStyle(ChatFormatting.DARK_GRAY));
            g.renderComponentTooltip(font, lines, mx, my);
            return;
        }
        if (e != null && BoardRules.documentId(e) != null) {
            if (CloseLookConfig.CLIENT.documentDisplayMode.get() == CloseLookConfig.DocumentDisplayMode.HOVER
                    && e.type() != ElementType.BOOK && e.displayMode() != InvestigationElement.DisplayMode.FIXED) return;
            DocumentType type = DocumentType.byName(e.data().getString(BoardRules.DOC_TYPE));
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(DocumentScreen.displayTitle(e.title(), type)));
            lines.add(Component.translatable(type.translationKey()).withStyle(ChatFormatting.GRAY));
            try {
                lines.add(Component.translatable(DocumentState.valueOf(e.data().getString(BoardRules.DOC_STATE)).translationKey())
                        .withStyle(ChatFormatting.DARK_AQUA));
            } catch (IllegalArgumentException ignored) {
            }
            lines.add(Component.translatable("closelook.board.open_hint").withStyle(ChatFormatting.DARK_GRAY));
            g.renderComponentTooltip(font, lines, mx, my);
            return;
        }
        if (e == null || (e.type() != ElementType.ITEM && e.type() != ElementType.BLOCK)) return;
        ItemStack stack = stackOf(e);
        List<Component> lines = new ArrayList<>(getTooltipFromItem(minecraft, stack));
        var key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        lines.add(Component.translatable("closelook.board.item_count", stack.getCount()).withStyle(ChatFormatting.GRAY));
        if (key != null) lines.add(Component.literal(key.toString()).withStyle(ChatFormatting.DARK_GRAY));
        if (e.data().getBoolean(BoardRules.ITEM_TRIMMED))
            lines.add(Component.translatable("closelook.board.item_trimmed").withStyle(ChatFormatting.DARK_GRAY));
        g.renderComponentTooltip(font, lines, mx, my);
    }

    // ------------------------------------------------------------------ ciclo de vida

    @Override
    public void onClose() {
        forget();
        NetworkHandler.sendToServer(new C2SCloseView());
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
