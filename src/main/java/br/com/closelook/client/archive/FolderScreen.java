package br.com.closelook.client.archive;

import br.com.closelook.archive.FolderRole;
import br.com.closelook.character.CharacterKind;
import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.board.ContextMenu;
import br.com.closelook.client.document.SlotPickScreen;
import br.com.closelook.client.screen.BoardScreen;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.compat.CompatRegistry;
import br.com.closelook.document.DocumentType;
import br.com.closelook.item.CharacterSheetItem;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.FolderView;
import br.com.closelook.network.packets.C2SCharacterOp;
import br.com.closelook.network.packets.C2SFolderOp;
import br.com.closelook.network.packets.C2SOpenDocument;
import br.com.closelook.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/**
 * Conteúdo de uma pasta: fichas, documentos, notas, páginas, fotografias e livros guardados (por
 * referência). Quem pode organizar guarda, retira, reordena e move entre pastas do mesmo Arquivo;
 * o dono compartilha a pasta com outros jogadores (consultar ou organizar).
 */
public class FolderScreen extends Screen implements BoardChild {
    private static final int ROW = 22;
    private static FolderScreen active;
    private final Screen parent;
    private FolderView view;
    private UUID selected;
    private int scroll;
    private String shareName = "";
    private FolderRole shareRole = FolderRole.READ;
    private ContextMenu menu;
    private int px, py, pw, ph, listW;

    public FolderScreen(FolderView view, Screen parent) {
        super(Component.literal(view.name()));
        this.view = view;
        this.parent = parent;
        active = this;
    }

    public static FolderScreen active(UUID folder) {
        return active != null && active.view.id().equals(folder) ? active : null;
    }

    public static void forget() {
        active = null;
    }

    @Override
    public BoardScreen board() {
        return null;
    }

    public FolderView view() {
        return view;
    }

    public void update(FolderView v) {
        view = v;
        if (selected != null && v.entries().stream().noneMatch(e -> e.id().equals(selected))) selected = null;
        rebuildWidgets();
    }

    private FolderView.Entry selectedEntry() {
        for (FolderView.Entry e : view.entries()) if (e.id().equals(selected)) return e;
        return null;
    }

    private int visibleRows() {
        return Math.max(1, (ph - 110) / ROW);
    }

    private void send(C2SFolderOp op) {
        NetworkHandler.sendToServer(op);
    }

    @Override
    protected void init() {
        pw = Math.min(420, width - 20);
        ph = Math.min(280, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        listW = pw - 150;
        scroll = Math.max(0, Math.min(scroll, view.entries().size() - visibleRows()));
        var ctx = view.context();

        Button store = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.store_item"), b ->
                Minecraft.getInstance().setScreen(new SlotPickScreen(this, Component.translatable("closelook.button.store_item"),
                        Component.translatable("closelook.folder.pick_item"),
                        s -> DocumentItem.documentId(s) != null || CharacterSheetItem.sheetId(s) != null || CompatRegistry.isExternal(s),
                        slot -> send(C2SFolderOp.slot(ctx, slot)))))
                .bounds(px + 10, py + ph - 28, 96, 20).build());
        store.active = view.canEdit();
        Button rename = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.rename"), b ->
                Minecraft.getInstance().setScreen(new FolderNameScreen(this, Component.translatable("closelook.screen.folder_name.rename"),
                        view.name(), name -> send(C2SFolderOp.named(ctx, C2SFolderOp.Op.RENAME, name)))))
                .bounds(px + 110, py + ph - 28, 80, 20).build());
        rename.active = view.canEdit();
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.read_as_book"),
                b -> Minecraft.getInstance().setScreen(new FolderBookScreen(this)))
                .bounds(px + 194, py + ph - 28, 92, 20).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.back"), b -> onClose())
                .bounds(px + pw - 78, py + ph - 28, 68, 20).build());

        // Ações da entrada selecionada
        FolderView.Entry sel = selectedEntry();
        int ay = py + ph - 52;
        Button open = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.open"), b -> openEntry(sel))
                .bounds(px + 10, ay, 56, 20).build());
        open.active = sel != null && sel.exists();
        Button take = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.take_out"), b ->
                send(C2SFolderOp.entry(ctx, C2SFolderOp.Op.TAKE, sel.id(), 0, null))).bounds(px + 70, ay, 56, 20).build());
        take.active = sel != null && view.canEdit();
        int idx = sel == null ? -1 : view.entries().indexOf(sel);
        Button up = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("▲"), b ->
                send(C2SFolderOp.entry(ctx, C2SFolderOp.Op.MOVE, sel.id(), -1, null))).bounds(px + 130, ay, 20, 20).build());
        up.active = sel != null && view.canEdit() && idx > 0;
        Button down = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("▼"), b ->
                send(C2SFolderOp.entry(ctx, C2SFolderOp.Op.MOVE, sel.id(), 1, null))).bounds(px + 152, ay, 20, 20).build());
        down.active = sel != null && view.canEdit() && idx >= 0 && idx < view.entries().size() - 1;
        Button moveTo = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.move_to_folder"), b -> {
            menu = new ContextMenu();
            for (FolderView.Sibling s : view.siblings())
                menu.add(Component.literal(s.name()), () -> send(C2SFolderOp.entry(ctx, C2SFolderOp.Op.TRANSFER, sel.id(), 0, s.id())));
            menu.open(font, px + 176, ay + 20, width, height);
        }).bounds(px + 176, ay, listW - 166, 20).build());
        moveTo.active = sel != null && view.canEdit() && !view.siblings().isEmpty();

        // Compartilhamento
        int rx = px + listW + 10, rw = pw - listW - 20;
        int my = py + 120;
        int rows = Math.max(0, (ay - 70 - my) / 12);
        if (view.canManage()) {
            for (int i = 0; i < Math.min(rows, view.members().size()); i++) {
                FolderView.Member m = view.members().get(i);
                addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("✕"), b -> send(C2SFolderOp.unshare(ctx, m.id())))
                        .bounds(rx + rw - 12, my + i * 12, 12, 11).build());
            }
            int ey = ay - 46;
            EditBox box = new EditBox(font, rx, ey, rw, 16, Component.translatable("closelook.folder.share_name"));
            box.setMaxLength(16);
            box.setValue(shareName);
            box.setResponder(s -> shareName = s);
            addRenderableWidget(box);
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(shareRole.translationKey()), b -> {
                shareRole = shareRole == FolderRole.READ ? FolderRole.EDIT : FolderRole.READ;
                rebuildWidgets();
            }).bounds(rx, ey + 20, rw / 2 - 2, 20).build());
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.share"), b -> {
                if (shareName.isBlank()) return;
                send(C2SFolderOp.share(ctx, shareName.trim(), shareRole));
                shareName = "";
                rebuildWidgets();
            }).bounds(rx + rw / 2 + 2, ey + 20, rw / 2 - 2, 20).build());
        } else {
            UUID me = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
            if (view.members().stream().anyMatch(m -> m.id().equals(me)))
                addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.leave_folder"), b -> send(C2SFolderOp.unshare(ctx, me)))
                        .bounds(rx, ay - 26, rw, 20).build());
        }
    }

    private void openEntry(FolderView.Entry e) {
        if (e == null || !e.exists()) return;
        DocContext ctx = DocContext.folder(view.id(), e.ref());
        if ("CHARACTER".equals(e.kind())) NetworkHandler.sendToServer(C2SCharacterOp.simple(ctx, C2SCharacterOp.Op.OPEN));
        else NetworkHandler.sendToServer(new C2SOpenDocument(ctx, false));
    }

    private int entryAt(double mx, double my) {
        int top = py + 46;
        if (mx < px + 10 || mx >= px + listW || my < top) return -1;
        int i = (int) ((my - top) / ROW);
        if (i >= visibleRows()) return -1;
        int idx = scroll + i;
        return idx < view.entries().size() ? idx : -1;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (menu != null) {
            boolean hit = menu.click(mx, my);
            menu = null;
            if (hit) return true;
        }
        int idx = entryAt(mx, my);
        if (idx >= 0) {
            FolderView.Entry e = view.entries().get(idx);
            if (e.id().equals(selected) && button == 0) {
                openEntry(e);
                return true;
            }
            selected = e.id();
            rebuildWidgets();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        int max = Math.max(0, view.entries().size() - visibleRows());
        int next = Math.max(0, Math.min(max, scroll - (int) Math.signum(delta)));
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
        }
        return true;
    }

    private ItemStack icon(FolderView.Entry e) {
        if ("CHARACTER".equals(e.kind())) return new ItemStack(ModItems.CHARACTER_SHEET.get());
        try {
            return DocumentItem.iconStack(DocumentType.valueOf(e.detail()));
        } catch (IllegalArgumentException ex) {
            return new ItemStack(ModItems.DOCUMENT.get());
        }
    }

    private Component detail(FolderView.Entry e) {
        try {
            if ("CHARACTER".equals(e.kind())) return Component.translatable(CharacterKind.valueOf(e.detail()).translationKey());
            return Component.translatable(DocumentType.valueOf(e.detail()).translationKey());
        } catch (IllegalArgumentException ex) {
            return Component.literal(e.detail());
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, CloseLookUi.ellipsize(font, view.name(), pw - 80), px + 10, py + 8, CloseLookUi.PAPER, false);
        String count = view.entries().size() + "";
        g.drawString(font, Component.translatable("closelook.folder.items", count), px + pw - 10
                - font.width(Component.translatable("closelook.folder.items", count)), py + 8, CloseLookUi.MUTED, false);

        CloseLookUi.section(g, font, Component.translatable("closelook.folder.content"), px + 10, py + 30, listW - 10);
        if (view.entries().isEmpty())
            g.drawString(font, Component.translatable("closelook.folder.empty"), px + 12, py + 50, CloseLookUi.MUTED, false);
        int rows = visibleRows();
        for (int i = 0; i < rows && scroll + i < view.entries().size(); i++) {
            FolderView.Entry e = view.entries().get(scroll + i);
            int y = py + 46 + i * ROW;
            boolean hover = CloseLookUi.inside(mx, my, px + 10, y, listW - 10, ROW - 3);
            CloseLookUi.paper(g, px + 10, y, listW - 10, ROW - 3, hover || e.id().equals(selected));
            if (e.id().equals(selected)) g.fill(px + 10, y, px + 13, y + ROW - 3, CloseLookUi.INK);
            g.renderItem(icon(e), px + 15, y + 1);
            int tw = listW - 46;
            String title = e.exists() ? e.title() : Component.translatable("closelook.folder.missing").getString();
            g.drawString(font, CloseLookUi.ellipsize(font, title, tw), px + 34, y + 1, e.exists() ? CloseLookUi.INK : CloseLookUi.ACCENT, false);
            g.drawString(font, CloseLookUi.ellipsize(font, detail(e).getString(), tw), px + 34, y + 10, CloseLookUi.INK_SOFT, false);
        }

        int rx = px + listW + 10, rw = pw - listW - 20;
        CloseLookUi.section(g, font, Component.translatable("closelook.folder.details"), rx, py + 30, rw);
        g.drawString(font, CloseLookUi.ellipsize(font, Component.translatable("closelook.document.owner", view.ownerName()).getString(), rw),
                rx, py + 46, CloseLookUi.LABEL, false);
        g.drawString(font, Component.translatable("closelook.folder.created", CloseLookUi.date(view.createdAt())), rx, py + 58, CloseLookUi.MUTED, false);
        g.drawString(font, Component.translatable("closelook.folder.modified", CloseLookUi.date(view.modifiedAt())), rx, py + 70, CloseLookUi.MUTED, false);
        Component access = Component.translatable(view.canManage() ? "closelook.folder.access.owner"
                : view.canEdit() ? "closelook.folder.access.edit" : "closelook.folder.access.read");
        g.drawString(font, CloseLookUi.ellipsize(font, access.getString(), rw), rx, py + 82, CloseLookUi.MUTED, false);

        CloseLookUi.section(g, font, Component.translatable("closelook.folder.members"), rx, py + 104, rw);
        int ay = py + ph - 52;
        int memberY = py + 120;
        int memberRows = Math.max(0, (ay - 70 - memberY) / 12);
        if (view.members().isEmpty())
            g.drawString(font, Component.translatable("closelook.folder.no_members"), rx, memberY, CloseLookUi.MUTED, false);
        for (int i = 0; i < Math.min(memberRows, view.members().size()); i++) {
            FolderView.Member m = view.members().get(i);
            String role = Component.translatable(FolderRole.byName(m.role()).translationKey()).getString();
            g.drawString(font, CloseLookUi.ellipsize(font, m.name() + " · " + role, rw - 16), rx, memberY + i * 12 + 2, CloseLookUi.LABEL, false);
        }
        if (view.members().size() > memberRows && memberRows > 0)
            g.drawString(font, "+" + (view.members().size() - memberRows), rx, memberY + memberRows * 12 + 2, CloseLookUi.MUTED, false);
        if (view.canManage())
            g.drawString(font, Component.translatable("closelook.folder.share_name"), rx, ay - 57, CloseLookUi.LABEL, false);

        super.render(g, mx, my, pt);
        if (menu != null) menu.render(g, font, mx, my);
    }

    @Override
    public void onClose() {
        active = null;
        send(C2SFolderOp.of(view.context(), C2SFolderOp.Op.CLOSE));
        Minecraft.getInstance().setScreen(parent);
    }

    /** Fecha sem avisar o servidor (acesso perdido ou pasta retirada). */
    public void closeSilently() {
        active = null;
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
