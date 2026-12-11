package br.com.closelook.client.archive;

import br.com.closelook.character.CharacterKind;
import br.com.closelook.character.CharacterStatus;
import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.document.ClientImages;
import br.com.closelook.client.document.DocumentRenderer;
import br.com.closelook.client.document.DocumentScreen;
import br.com.closelook.client.document.SlotPickScreen;
import br.com.closelook.client.screen.BoardScreen;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.compat.CompatRegistry;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.item.CharacterSheetItem;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.CharacterView;
import br.com.closelook.network.dto.DocumentView;
import br.com.closelook.network.dto.FolderView;
import br.com.closelook.network.packets.C2SCharacterOp;
import br.com.closelook.network.packets.C2SFolderOp;
import br.com.closelook.network.packets.C2SOpenDocument;
import br.com.closelook.network.packets.S2CFolderBookPage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A pasta lida como um livro montado: as páginas de cada documento (papéis, notas, fotografias, livros)
 * e cada ficha aparecem em sequência, duas por vez. Quem organiza monta o livro guardando itens numa
 * posição, mudando a ordem e retirando. Clicar numa página a seleciona; clicar de novo abre a entrada
 * naquela página (onde se edita, coloca e retira notas).
 */
public class FolderBookScreen extends Screen implements BoardChild {
    private static FolderBookScreen active;
    private final FolderScreen list;
    private final Map<UUID, Content> cache = new HashMap<>();
    private final Set<UUID> requested = new HashSet<>();
    private FolderView seenView;
    private int spread;
    /** Página selecionada (índice na sequência do livro), ou -1. */
    private int selected = -1;
    private int px, py, pw, ph;

    /** Conteúdo recebido de uma entrada; os dois nulos = ausente ou sem acesso. */
    private record Content(@Nullable DocumentView document, @Nullable CharacterView character) {
        int pages() {
            return document != null ? Math.max(1, document.pages().size()) : 1;
        }
    }

    /** Uma página do livro: entrada e página dentro dela. */
    private record BookPage(int entry, int page) {
    }

    public FolderBookScreen(FolderScreen list) {
        super(Component.translatable("closelook.screen.folder_book.title", list.view().name()));
        this.list = list;
        active = this;
    }

    public static void receive(S2CFolderBookPage msg) {
        FolderBookScreen b = active;
        if (b == null || !b.list.view().id().equals(msg.folder())) return;
        b.cache.put(msg.entry(), new Content(msg.document(), msg.character()));
        b.requested.remove(msg.entry());
    }

    public static void forget() {
        active = null;
    }

    public UUID folderId() {
        return list.view().id();
    }

    @Override
    public BoardScreen board() {
        return null;
    }

    private FolderView view() {
        return list.view();
    }

    private List<BookPage> pages() {
        List<BookPage> out = new ArrayList<>();
        List<FolderView.Entry> entries = view().entries();
        for (int i = 0; i < entries.size(); i++) {
            Content c = cache.get(entries.get(i).id());
            int n = c == null ? 1 : c.pages();
            for (int p = 0; p < n; p++) out.add(new BookPage(i, p));
        }
        return out;
    }

    private void request(FolderView.Entry e) {
        if (cache.containsKey(e.id()) || !requested.add(e.id())) return;
        NetworkHandler.sendToServer(C2SFolderOp.book(view().context(), e.id()));
    }

    /** Conteúdo antigo descartado: volta do editor ou a pasta mudou. */
    private void invalidate() {
        cache.clear();
        requested.clear();
        seenView = view();
    }

    @Override
    protected void init() {
        invalidate();
        pw = Math.min(width - 20, 540);
        ph = Math.min(height - 54, 340);
        px = (width - pw) / 2;
        py = 22;
        List<BookPage> pages = pages();
        int spreads = Math.max(1, (pages.size() + 1) / 2);
        spread = Math.max(0, Math.min(spread, spreads - 1));
        if (selected >= pages.size()) selected = -1;
        var ctx = view().context();
        int by = py + ph + 6;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("◀"), b -> flip(-1)).bounds(px, by, 20, 20).build()).active = spread > 0;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("▶"), b -> flip(1)).bounds(px + 24, by, 20, 20).build()).active = spread < spreads - 1;

        BookPage sel = selected >= 0 && selected < pages.size() ? pages.get(selected) : null;
        FolderView.Entry selEntry = sel == null ? null : view().entries().get(sel.entry());
        int x = px + 52;
        Button open = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.open"), b -> openPage(sel))
                .bounds(x, by, 52, 20).build());
        open.active = selEntry != null && selEntry.exists();
        x += 56;
        // Guarda um item logo depois da entrada selecionada (ou no fim, sem seleção).
        int at = sel == null ? view().entries().size() : sel.entry() + 1;
        Button store = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.store_here"), b ->
                Minecraft.getInstance().setScreen(new SlotPickScreen(this, Component.translatable("closelook.button.store_here"),
                        Component.translatable("closelook.folder.pick_item"),
                        s -> DocumentItem.documentId(s) != null || CharacterSheetItem.sheetId(s) != null || CompatRegistry.isExternal(s),
                        slot -> NetworkHandler.sendToServer(C2SFolderOp.storeAt(ctx, slot, at)))))
                .bounds(x, by, 88, 20).build());
        store.active = view().canEdit() && view().entries().size() < 64;
        x += 92;
        Button take = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.take_out"), b ->
                NetworkHandler.sendToServer(C2SFolderOp.entry(ctx, C2SFolderOp.Op.TAKE, selEntry.id(), 0, null))).bounds(x, by, 56, 20).build());
        take.active = selEntry != null && view().canEdit();
        x += 60;
        Button earlier = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.book_earlier"), b ->
                NetworkHandler.sendToServer(C2SFolderOp.entry(ctx, C2SFolderOp.Op.MOVE, selEntry.id(), -1, null))).bounds(x, by, 20, 20).build());
        earlier.active = selEntry != null && view().canEdit() && sel.entry() > 0;
        earlier.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("closelook.folder.book_move_earlier")));
        x += 22;
        Button later = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.book_later"), b ->
                NetworkHandler.sendToServer(C2SFolderOp.entry(ctx, C2SFolderOp.Op.MOVE, selEntry.id(), 1, null))).bounds(x, by, 20, 20).build());
        later.active = selEntry != null && view().canEdit() && sel.entry() < view().entries().size() - 1;
        later.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("closelook.folder.book_move_later")));
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.folder_list"), b -> onClose())
                .bounds(px + pw - 70, by, 70, 20).build());
    }

    private void flip(int d) {
        spread += d;
        rebuildWidgets();
    }

    private void openPage(BookPage p) {
        if (p == null) return;
        FolderView.Entry e = view().entries().get(p.entry());
        if (!e.exists()) return;
        DocContext ctx = DocContext.folder(view().id(), e.ref());
        if ("CHARACTER".equals(e.kind())) {
            NetworkHandler.sendToServer(C2SCharacterOp.simple(ctx, C2SCharacterOp.Op.OPEN));
        } else {
            DocumentScreen.openAtPage(e.ref(), p.page());
            NetworkHandler.sendToServer(new C2SOpenDocument(ctx, false));
        }
    }

    /** Área de uma das duas páginas do par aberto: {x, y, w, h}. */
    private int[] slot(int side) {
        int w = (pw - 18) / 2, h = ph - 12;
        return new int[]{px + 6 + side * (w + 6), py + 6, w, h};
    }

    @Override
    public void tick() {
        if (view() != seenView) {
            invalidate();
            rebuildWidgets();
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        List<BookPage> pages = pages();
        for (int side = 0; side < 2; side++) {
            int idx = spread * 2 + side;
            int[] r = slot(side);
            if (idx < pages.size() && button == 0 && CloseLookUi.inside(mx, my, r[0], r[1], r[2], r[3])) {
                if (selected == idx) openPage(pages.get(idx));
                else {
                    selected = idx;
                    rebuildWidgets();
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        int spreads = Math.max(1, (pages().size() + 1) / 2);
        int next = Math.max(0, Math.min(spreads - 1, spread - (int) Math.signum(delta)));
        if (next != spread) {
            spread = next;
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        g.drawString(font, CloseLookUi.ellipsize(font, getTitle().getString(), pw), px, 8, CloseLookUi.PAPER, false);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.fill(px + pw / 2 - 1, py + 4, px + pw / 2 + 1, py + ph - 4, 0x60000000);
        List<BookPage> pages = pages();
        if (pages.isEmpty())
            g.drawCenteredString(font, Component.translatable("closelook.folder.empty"), px + pw / 2, py + ph / 2, CloseLookUi.MUTED);
        for (int side = 0; side < 2; side++) {
            int idx = spread * 2 + side;
            if (idx >= pages.size()) continue;
            BookPage p = pages.get(idx);
            FolderView.Entry e = view().entries().get(p.entry());
            int[] r = slot(side);
            drawPage(g, e, p, r);
            if (idx == selected) {
                int c = CloseLookUi.ACCENT;
                g.fill(r[0] - 2, r[1] - 2, r[0] + r[2] + 2, r[1] - 1, c);
                g.fill(r[0] - 2, r[1] + r[3] + 1, r[0] + r[2] + 2, r[1] + r[3] + 2, c);
                g.fill(r[0] - 2, r[1] - 2, r[0] - 1, r[1] + r[3] + 2, c);
                g.fill(r[0] + r[2] + 1, r[1] - 2, r[0] + r[2] + 2, r[1] + r[3] + 2, c);
            }
        }
        int total = pages.size();
        String n = total == 0 ? "0 / 0" : (spread * 2 + 1) + "–" + Math.min(total, spread * 2 + 2) + " / " + total;
        g.drawString(font, n, px + pw - font.width(n), 8, CloseLookUi.MUTED, false);
        super.render(g, mx, my, pt);
    }

    private void drawPage(GuiGraphics g, FolderView.Entry e, BookPage p, int[] r) {
        Content c = cache.get(e.id());
        String footer = CloseLookUi.ellipsize(font, e.exists() ? e.title() : Component.translatable("closelook.folder.missing").getString(), r[2] - 40);
        int areaH = r[3] - 12;
        if (c == null) {
            request(e);
            CloseLookUi.paper(g, r[0], r[1], r[2], areaH, false);
            g.drawCenteredString(font, "…", r[0] + r[2] / 2, r[1] + areaH / 2, CloseLookUi.INK_SOFT);
        } else if (c.document() != null && !c.document().pages().isEmpty()) {
            DocumentView d = c.document();
            DocumentType type = d.type();
            DocumentPage page = d.pages().get(Math.min(p.page(), d.pages().size() - 1));
            float s = Math.min((float) r[2] / type.pageWidth(), (float) areaH / type.pageHeight());
            float dw = type.pageWidth() * s, dh = type.pageHeight() * s;
            var pose = g.pose();
            pose.pushPose();
            pose.translate(r[0] + (r[2] - dw) / 2f, r[1] + (areaH - dh) / 2f, 0);
            pose.scale(s, s, 1);
            DocumentRenderer.drawPage(g, type, page, d.context());
            pose.popPose();
            if (d.pages().size() > 1) footer += " · " + (p.page() + 1) + "/" + d.pages().size();
        } else if (c.character() != null) {
            drawCharacter(g, c.character(), r[0], r[1], r[2], areaH);
        } else {
            CloseLookUi.paper(g, r[0], r[1], r[2], areaH, false);
            g.drawCenteredString(font, Component.translatable("closelook.folder.missing"), r[0] + r[2] / 2, r[1] + areaH / 2, CloseLookUi.ACCENT);
        }
        g.drawString(font, footer, r[0] + 2, r[1] + r[3] - 9, CloseLookUi.LABEL, false);
    }

    /** Ficha como página: foto, nome, tipo, situação e campos preenchidos. */
    private void drawCharacter(GuiGraphics g, CharacterView v, int x, int y, int w, int h) {
        CloseLookUi.paper(g, x, y, w, h, false);
        CompoundTag f = v.fields();
        int photo = Math.min(56, w / 3);
        String hash = f.getString("photo");
        if (!hash.isEmpty()) {
            ClientImages.Entry img = ClientImages.get(hash, v.context());
            if (img.state == ClientImages.State.READY)
                g.blit(img.texture, x + w - photo - 6, y + 6, photo, photo, 0, 0, img.width, img.height, img.width, img.height);
            else g.fill(x + w - photo - 6, y + 6, x + w - 6, y + 6 + photo, 0xFF5A5650);
        }
        int tw = w - (hash.isEmpty() ? 12 : photo + 18);
        int ty = y + 8;
        g.drawString(font, CloseLookUi.ellipsize(font, f.getString("name"), tw), x + 6, ty, CloseLookUi.INK, false);
        ty += 12;
        String kind = Component.translatable(CharacterKind.byName(f.getString("kind")).translationKey()).getString() + " · "
                + Component.translatable(CharacterStatus.byName(f.getString("status")).translationKey()).getString();
        g.drawString(font, CloseLookUi.ellipsize(font, kind, tw), x + 6, ty, CloseLookUi.INK_SOFT, false);
        ty = Math.max(ty + 14, hash.isEmpty() ? 0 : y + photo + 12);
        for (String key : new String[]{"customId", "nicknames", "age", "gender", "occupation", "lastLocation"}) {
            String value = f.getString(key);
            if (value.isBlank() || ty > y + h - 20) continue;
            String line = Component.translatable("closelook.character.field." + key.toLowerCase()).getString() + ": " + value;
            g.drawString(font, CloseLookUi.ellipsize(font, line, w - 12), x + 6, ty, CloseLookUi.INK, false);
            ty += 10;
        }
        for (String key : new String[]{"description", "notes"}) {
            String value = f.getString(key);
            if (value.isBlank() || ty > y + h - 20) continue;
            ty += 4;
            g.drawString(font, Component.translatable("closelook.character.field." + key), x + 6, ty, CloseLookUi.INK_SOFT, false);
            ty += 10;
            for (FormattedCharSequence seq : font.split(Component.literal(value), w - 12)) {
                if (ty > y + h - 10) break;
                g.drawString(font, seq, x + 6, ty, CloseLookUi.INK, false);
                ty += 9;
            }
        }
    }

    @Override
    public void onClose() {
        active = null;
        Minecraft.getInstance().setScreen(list);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
