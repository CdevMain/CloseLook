package br.com.closelook.client.book;

import br.com.closelook.book.Book;
import br.com.closelook.book.BookLayout;
import br.com.closelook.book.BookMark;
import br.com.closelook.book.BookPage;
import br.com.closelook.client.document.ClientImages;
import br.com.closelook.client.document.Magnifier;
import br.com.closelook.client.screen.ToolButton;
import br.com.closelook.core.DeskTools;
import br.com.closelook.registry.ModItems;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Leitor do livro: capa fechada, depois duas páginas abertas que viram. As ferramentas que estiverem no inventário (ou
 * na mesa ao lado) aparecem embaixo: lápis e caneta sublinham, marca-texto pinta, marcador marca a página, e qualquer
 * folha pode ser arrancada — ou cortada, com tesoura.
 */
public class BookScreen extends Screen {
    private static final int W = BookLayout.PAGE_W, H = BookLayout.PAGE_H;
    private static final int BAR = 46;
    private static final long TURN_MS = 320;
    private static final float[] ZOOMS = {1f, 1.6f, 2.4f};

    private enum Tool {READ, PENCIL, PEN, HIGHLIGHTER, BOOKMARK, TEAR, LENS}

    private static final class Sheet {
        BookPage page;
        List<BookMark> marks = List.of();
        byte state;
    }

    private final UUID copy;
    private final String cover, bookTitle, author;
    private final int coverW, coverH, coverColor, count;
    private final String[] names;
    private final List<Book.Chapter> chapters = new ArrayList<>();
    private TreeSet<Integer> bookmarks = new TreeSet<>(), removed = new TreeSet<>();
    private final Map<Integer, Sheet> sheets = new HashMap<>();
    private final Map<Integer, Long> asked = new HashMap<>();

    /** -1: capa fechada. n: a página 2n fica à direita e a 2n-1 à esquerda. */
    private int spread = -1, from = -1;
    private long turnAt;
    private Tool tool = Tool.READ;
    private int penColor, inkColor;
    private int zoom;
    private float panX, panY;
    private boolean index;
    private int indexScroll;
    private EditBox goTo;
    private final String uploader;
    private String available = "";
    private static final Map<UUID, Integer> LAST = new HashMap<>();

    // seleção em andamento
    private int selPage = -1, selBlock, selStart, selLineStart, selLineEnd;
    private float selX, selY;

    public BookScreen(CompoundTag t) {
        super(Component.literal(t.getString("title")));
        copy = t.getUUID("id");
        cover = t.getString("cover");
        uploader = t.getString("by");
        bookTitle = t.getString("title");
        author = t.getString("author");
        coverW = Math.max(1, t.getInt("cw"));
        coverH = Math.max(1, t.getInt("ch"));
        coverColor = t.getInt("cc");
        count = t.getInt("n");
        StringBuilder all = new StringBuilder();
        ListTag parts = t.getList("names", Tag.TAG_STRING);
        for (int i = 0; i < parts.size(); i++) all.append(parts.getString(i));
        String[] n = all.toString().split("\n", -1);
        names = new String[count];
        for (int i = 0; i < count; i++) names[i] = i < n.length ? n[i] : Integer.toString(i + 1);
        ListTag ch = t.getList("chapters", Tag.TAG_COMPOUND);
        for (int i = 0; i < ch.size(); i++) chapters.add(new Book.Chapter(ch.getCompound(i).getString("t"), ch.getCompound(i).getInt("p")));
        state(t);
        spread = from = Math.min(maxSpread(), LAST.getOrDefault(copy, -1));
    }

    private void state(CompoundTag t) {
        bookmarks = new TreeSet<>();
        for (int i : t.getIntArray("bookmarks")) bookmarks.add(i);
        removed = new TreeSet<>();
        for (int i : t.getIntArray("removed")) removed.add(i);
    }

    void receivePage(CompoundTag t) {
        Sheet s = new Sheet();
        s.state = t.getByte("state");
        if (t.contains("page")) s.page = BookPage.load(t.getCompound("page"));
        s.marks = BookMark.loadAll(t, "marks");
        Sheet old = sheets.put(t.getInt("i"), s);
        // A página não muda, só os riscos: reaproveita a diagramação já feita.
        if (old != null && old.page != null && s.page != null) s.page = old.page;
        state(t);
    }

    private int maxSpread() {
        return count / 2;
    }

    private Sheet sheet(int i) {
        if (i < 0 || i >= count) return null;
        Sheet s = sheets.get(i);
        if (s != null) return s;
        long now = net.minecraft.Util.getMillis();
        if (now - asked.getOrDefault(i, 0L) > 4000) {
            asked.put(i, now);
            CompoundTag a = new CompoundTag();
            a.putInt("i", i);
            ClientBooks.send("page", a);
        }
        return null;
    }

    // ------------------------------------------------------------------ botões

    private boolean has(Tool t) {
        var p = minecraft.player;
        return switch (t) {
            case READ, TEAR -> true;
            case PENCIL -> DeskTools.hasTool(p, BookMark.Tool.PENCIL);
            case PEN -> DeskTools.hasTool(p, BookMark.Tool.PEN);
            case HIGHLIGHTER -> DeskTools.hasTool(p, BookMark.Tool.HIGHLIGHTER);
            case BOOKMARK -> !bookmarks.isEmpty() || DeskTools.has(p, s -> s.is(ModItems.BOOKMARK.get()));
            case LENS -> Magnifier.available();
        };
    }

    private String availableNow() {
        StringBuilder b = new StringBuilder();
        for (Tool t : Tool.values()) b.append(has(t) ? '1' : '0');
        return b.append(DeskTools.hasScissors(minecraft.player)).toString();
    }

    @Override
    protected void init() {
        available = availableNow();
        if (!has(tool)) tool = Tool.READ;
        List<Tool> tools = new ArrayList<>();
        for (Tool t : Tool.values()) if (has(t)) tools.add(t);
        // Com nome quando cabe; em tela estreita, só o ícone (o nome aparece na dica).
        int gap = 3, widest = 0;
        for (Tool t : tools) widest = Math.max(widest, font.width(toolName(t)) + 29);
        boolean labels = tools.size() * (widest + gap) <= width - 12;
        int bw = labels ? widest : 24, total = tools.size() * (bw + gap) - gap, x = (width - total) / 2, y = height - 44;
        for (Tool t : tools) {
            addRenderableWidget(ToolButton.item(toolIcon(t), toolName(t), labels ? toolTip(t) : toolName(t).copy().append("\n").append(toolTip(t)), labels, tool == t,
                    x, y, bw, 20, k -> {
                        tool = t;
                        rebuildWidgets();
                    }));
            x += bw + gap;
        }
        y = height - 21;
        int cx = width / 2;
        addRenderableWidget(ToolButton.icon(ToolButton.Icon.LEFT, Component.translatable("closelook.book.prev"), false, false, cx - 128, y, 20, 18, b -> turn(-1)));
        addRenderableWidget(ToolButton.icon(ToolButton.Icon.RIGHT, Component.translatable("closelook.book.next"), false, false, cx - 24, y, 20, 18, b -> turn(1)));
        goTo = new EditBox(font, cx - 105, y + 1, 78, 16, Component.translatable("closelook.book.goto"));
        goTo.setHint(Component.translatable("closelook.book.goto"));
        goTo.setMaxLength(12);
        addRenderableWidget(goTo);
        if (!chapters.isEmpty() || !bookmarks.isEmpty())
            addRenderableWidget(ToolButton.icon(ToolButton.Icon.INDEX, Component.translatable("closelook.book.index"), true, index, cx, y, 60, 18, b -> {
                index = !index;
                rebuildWidgets();
            }));
        addRenderableWidget(ToolButton.icon(ToolButton.Icon.ZOOM, Component.literal(Math.round(ZOOMS[zoom] * 100) + "%"), true, zoom > 0, cx + 63, y, 58, 18, b -> {
            zoom = (zoom + 1) % ZOOMS.length;
            panX = panY = 0;
            rebuildWidgets();
        }));
    }

    private String toolKey(Tool t) {
        return "closelook.book.tool." + (t == Tool.TEAR && DeskTools.hasScissors(minecraft.player) ? "cut" : t.name().toLowerCase());
    }

    private Component toolName(Tool t) {
        return Component.translatable(toolKey(t));
    }

    private Component toolTip(Tool t) {
        return Component.translatable(toolKey(t) + ".tip");
    }

    private ItemStack toolIcon(Tool t) {
        return new ItemStack(switch (t) {
            case READ -> Items.BOOK;
            case PENCIL -> ModItems.PENCIL.get();
            case PEN -> ModItems.PEN.get();
            case HIGHLIGHTER -> ModItems.HIGHLIGHTER.get();
            case BOOKMARK -> ModItems.BOOKMARK.get();
            case TEAR -> DeskTools.hasScissors(minecraft.player) ? Items.SHEARS : Items.PAPER;
            case LENS -> ModItems.MAGNIFIER.get();
        });
    }

    @Override
    public void tick() {
        super.tick();
        goTo.tick();
        if (!availableNow().equals(available)) rebuildWidgets();
    }

    private int[] colors() {
        return tool == Tool.PEN ? BookMark.PEN_COLORS : tool == Tool.HIGHLIGHTER ? BookMark.HIGHLIGHT_COLORS : new int[0];
    }

    private int swatchX(int i) {
        return width - 22 - (colors().length - 1 - i) * 18;
    }

    // ------------------------------------------------------------------ navegação

    private void show(int s) {
        s = Math.max(-1, Math.min(maxSpread(), s));
        if (s == spread) return;
        from = spread;
        spread = s;
        turnAt = net.minecraft.Util.getMillis();
        LAST.put(copy, s);
        selPage = -1;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1f));
    }

    private void turn(int d) {
        show(spread + d);
    }

    private void showPage(int i) {
        show((i + 1) / 2);
    }

    private void goTo(String s) {
        s = s.trim();
        if (s.isEmpty()) return;
        for (int i = 0; i < count; i++)
            if (names[i].equalsIgnoreCase(s)) {
                showPage(i);
                return;
            }
    }

    // ------------------------------------------------------------------ geometria

    private float scale() {
        return Math.min((width - 36) / (float) (W * 2), (height - BAR - 22) / (float) H) * ZOOMS[zoom];
    }

    private float originX() {
        return width / 2f + panX;
    }

    private float originY() {
        return (height - BAR) / 2f - H * scale() / 2 + 3 + panY;
    }

    private boolean inBook(double my) {
        return my < height - BAR;
    }

    /** Página sob o cursor, ou -1. */
    private int pageAt(double mx, double my) {
        if (spread < 0 || !inBook(my)) return -1;
        float s = scale(), x = (float) (mx - originX()) / s, y = (float) (my - originY()) / s;
        if (y < 0 || y > H || x < -W || x > W) return -1;
        int i = x < 0 ? spread * 2 - 1 : spread * 2;
        return i >= 0 && i < count ? i : -1;
    }

    private float pageX(int i, double mx) {
        return (float) (mx - originX()) / scale() + (i % 2 == 0 ? 0 : W);
    }

    private float pageY(double my) {
        return (float) (my - originY()) / scale();
    }

    // ------------------------------------------------------------------ desenho

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        boolean lens = tool == Tool.LENS && inBook(my) && !index;
        g.enableScissor(0, 0, width, height - BAR);
        book(g, mx, my);
        g.disableScissor();
        if (lens) {
            Magnifier.lens(g, mx, my, new int[]{0, 0, width, height - BAR}, () -> book(g, mx, my));
        }
        Magnifier.cursor(lens);
        g.fill(0, height - BAR, width, height, 0xC0140E09);
        String where = spread < 0 ? Component.translatable("closelook.book.cover").getString() : spreadName();
        g.drawString(font, where, 6, height - 16, 0xFFE9D8B0);
        // só a administração recebe este dado
        if (!uploader.isEmpty()) g.drawString(font, Component.translatable("closelook.book.uploaded_by", uploader), 6, 6, 0xFFC9A86A);
        int[] cs = colors();
        int current = tool == Tool.PEN ? penColor : inkColor;
        for (int i = 0; i < cs.length; i++) {
            int x = swatchX(i), y = height - 19;
            g.fill(x - 1, y - 1, x + 15, y + 15, i == current ? 0xFFFFFFFF : 0xFF000000);
            g.fill(x, y, x + 14, y + 14, 0xFF000000 | cs[i]);
        }
        super.render(g, mx, my, pt);
        if (index) renderIndex(g, mx, my);
        else if (!lens) tips(g, mx, my);
    }

    private String spreadName() {
        int l = spread * 2 - 1, r = spread * 2;
        String a = l >= 0 && l < count ? names[l] : "", b = r < count ? names[r] : "";
        String both = a.isEmpty() ? b : b.isEmpty() ? a : a + " – " + b;
        return Component.translatable("closelook.book.page", both).getString();
    }

    private void tips(GuiGraphics g, int mx, int my) {
        int tab = tabAt(mx, my);
        if (tab >= 0) g.renderTooltip(font, Component.translatable("closelook.book.tab", names[tab]), mx, my);
    }

    private void book(GuiGraphics g, int mx, int my) {
        var pose = g.pose();
        float s = scale();
        pose.pushPose();
        pose.translate(originX(), originY(), 0);
        pose.scale(s, s, 1);
        float t = Math.min(1f, (net.minecraft.Util.getMillis() - turnAt) / (float) TURN_MS);
        boolean moving = t < 1 && from != spread;
        if (spread < 0 && !moving) {
            closed(g);
        } else if (moving && (spread < 0 || from < 0)) {
            // Abrir/fechar a capa: o livro desliza do centro enquanto a capa gira.
            float k = spread < 0 ? 1 - t : t;
            pose.translate(-W / 2f * (1 - k), 0, 0);
            board(g, 0, W);
            side(g, Math.max(spread, from) * 2, mx, my);
            float c = (float) Math.cos(k * Math.PI);
            pose.pushPose();
            pose.scale(Math.max(0.01f, Math.abs(c)), 1, 1);
            if (c > 0) coverImage(g, 0);
            else {
                pose.translate(-W, 0, 0);
                board(g, 0, W);
                endPaper(g);
            }
            pose.popPose();
        } else {
            board(g, -W, W);
            if (!moving) {
                side(g, spread * 2 - 1, mx, my);
                side(g, spread * 2, mx, my);
            } else {
                boolean fwd = spread > from;
                int lo = Math.min(spread, from), hi = Math.max(spread, from);
                side(g, lo * 2 - 1, mx, my);
                side(g, hi * 2, mx, my);
                float k = fwd ? t : 1 - t, c = (float) Math.cos(k * Math.PI);
                pose.pushPose();
                pose.scale(Math.max(0.01f, Math.abs(c)), 1, 1);
                side(g, c > 0 ? lo * 2 : hi * 2 - 1, mx, my);
                int dark = (int) ((1 - Math.abs(c)) * 70);
                g.fill(c > 0 ? 0 : -W, 0, c > 0 ? W : 0, H, dark << 24);
                pose.popPose();
            }
            gutter(g);
            tabs(g);
        }
        pose.popPose();
    }

    private static int darker(int c, float k) {
        return 0xFF000000 | (int) ((c >> 16 & 255) * k) << 16 | (int) ((c >> 8 & 255) * k) << 8 | (int) ((c & 255) * k);
    }

    /** A capa dura, um pouco maior que o miolo, e as bordas das folhas. */
    private void board(GuiGraphics g, int x0, int x1) {
        g.fill(x0 - 5, -3, x1 + 5, H + 5, darker(coverColor, 0.55f));
        g.fill(x0 - 4, -2, x1 + 4, H + 4, darker(coverColor, 0.85f));
        // folhas empilhadas: mais de um lado do que do outro conforme se lê
        float at = count == 0 ? 0 : Math.max(0, spread) * 2f / count;
        for (int i = 0; i < 3; i++) {
            int c = i % 2 == 0 ? 0xFFD9CBA8 : 0xFFC4B48E;
            if (x1 > 0 && (1 - at) * 3 > i) g.fill(x1 + 2 - i, 1, x1 + 3 - i, H + 2 - i, c);
            if (x0 < 0 && at * 3 > i) g.fill(x0 - 3 + i, 1, x0 - 2 + i, H + 2 - i, c);
        }
        g.fill(x0, H, x1, H + 2, 0xFFC4B48E);
    }

    private void endPaper(GuiGraphics g) {
        g.fill(0, 0, W, H, darker(coverColor, 1f));
        g.fill(0, 0, W, H, 0xB0E9DDBF);
    }

    private void closed(GuiGraphics g) {
        g.pose().pushPose();
        // A foto da capa inteira, sem esticar: fechado, o livro tem a proporção dela.
        float k = Math.max(0.55f, Math.min(1.25f, H * coverW / (float) coverH / W));
        g.pose().scale(k, 1, 1);
        g.pose().translate(-W / 2f, 0, 0);
        coverImage(g, 1);
        g.pose().popPose();
    }

    /** A capa verdadeira; sem imagem, couro com o título. */
    private void coverImage(GuiGraphics g, int shadow) {
        if (shadow > 0) g.fill(4, 5, W + 6, H + 7, 0x60000000);
        ClientImages.Entry e = cover.isEmpty() ? null : ClientImages.get(cover, null);
        g.fill(-3, -2, W + 3, H + 4, darker(coverColor, 0.6f));
        if (e != null && e.state == ClientImages.State.READY) {
            minecraft.getTextureManager().getTexture(e.texture).setFilter(true, false);
            g.blit(e.texture, -2, -2, W + 4, H + 4, 0, 0, e.width, e.height, e.width, e.height);
        } else {
            g.fill(-2, -1, W + 2, H + 3, 0xFF000000 | coverColor);
            g.renderOutline(8, 8, W - 16, H - 16, 0xFFD9B56A);
            int light = (coverColor >> 16 & 255) * 3 + (coverColor >> 8 & 255) * 6 + (coverColor & 255), ink = light > 1300 ? 0xFF3A2A1A : 0xFFF0D9A0, y = 60;
            for (var l : font.split(Component.literal(bookTitle), W - 40)) {
                g.drawString(font, l, (W - font.width(l)) / 2, y, ink, false);
                y += 11;
            }
            String by = font.plainSubstrByWidth(author, W - 40);
            g.drawString(font, by, (W - font.width(by)) / 2, H - 50, ink, false);
        }
        // vinco da lombada
        for (int i = 0; i < 6; i++) g.fill(i, -2, i + 1, H + 2, (i == 3 ? 0x50 : 0x18) << 24);
    }

    private void gutter(GuiGraphics g) {
        for (int i = 0; i < 12; i++) {
            int a = (12 - i) * 5;
            g.fill(i, 0, i + 1, H, a << 24);
            g.fill(-i - 1, 0, -i, H, a << 24);
        }
    }

    /** Uma página no lugar dela: as pares à direita (0..W), as ímpares à esquerda (-W..0). */
    private void side(GuiGraphics g, int i, int mx, int my) {
        var pose = g.pose();
        pose.pushPose();
        if (Math.floorMod(i, 2) == 1) pose.translate(-W, 0, 0);
        if (i < 0 || i >= count) {
            endPaper(g);
            pose.popPose();
            return;
        }
        Sheet s = sheet(i);
        BookPageRender.paper(g);
        if (s == null) {
            g.drawCenteredString(font, "…", W / 2, H / 2, 0xFF7A6A55);
        } else if (s.state != Book.Copy.WHOLE || s.page == null) {
            stub(g, i, s.state == Book.Copy.CUT);
        } else {
            BookPageRender.content(g, s.page, s.marks);
            if (selPage == i) selection(g, i, s, mx, my);
            else if (selPage < 0 && pageAt(mx, my) == i && spread == from) hover(g, i, s, mx, my);
        }
        pose.popPose();
    }

    /** Folha que falta: só o toquinho preso na costura; no lugar, a sombra da folha de baixo. */
    private void stub(GuiGraphics g, int i, boolean cut) {
        g.fill(0, 0, W, H, 0x38000000);
        boolean right = i % 2 == 0;
        for (int y = 0; y < H; y += 2) {
            float w = cut ? 7 : BookPageRender.tornEdge(y) + 5;
            if (right) BookPageRender.rect(g, 0, y, w, y + 2, 0xFFF3EAD2);
            else BookPageRender.rect(g, W - w, y, W, y + 2, 0xFFF3EAD2);
        }
        Component c = Component.translatable(cut ? "closelook.book.page_cut" : "closelook.book.page_torn", names[i]);
        g.drawString(font, c, (W - font.width(c)) / 2, H / 2 - 4, 0xFF6B5B44, false);
    }

    private BookMark.Tool markTool() {
        return switch (tool) {
            case PENCIL -> BookMark.Tool.PENCIL;
            case PEN -> BookMark.Tool.PEN;
            case HIGHLIGHTER -> BookMark.Tool.HIGHLIGHTER;
            default -> null;
        };
    }

    private int color() {
        return switch (tool) {
            case PEN -> BookMark.PEN_COLORS[penColor];
            case HIGHLIGHTER -> BookMark.HIGHLIGHT_COLORS[inkColor];
            default -> BookMark.PENCIL_COLOR;
        };
    }

    private void hover(GuiGraphics g, int i, Sheet s, int mx, int my) {
        if (markTool() != null) {
            BookLayout l = BookPageRender.layout(s.page);
            BookLayout.Line line = l.lineAt(pageX(i, mx) - BookLayout.MARGIN_X, pageY(my) - BookLayout.MARGIN_TOP);
            if (line == null) return;
            float x = BookLayout.MARGIN_X, y = BookLayout.MARGIN_TOP;
            BookPageRender.rect(g, x + line.x - 1, y + line.y - 0.5f, x + l.xAt(line, line.end) + 1, y + line.y + line.height(), 0x28000000 | color());
        } else if (tool == Tool.BOOKMARK) {
            g.fill(W - 22, 0, W - 12, 40, 0x80B03030);
        } else if (tool == Tool.TEAR) {
            g.fill(0, 0, W, H, 0x18C02020);
        }
    }

    private List<BookMark> selected(Sheet s, int mx, int my) {
        BookLayout l = BookPageRender.layout(s.page);
        float x = pageX(selPage, mx) - BookLayout.MARGIN_X, y = pageY(my) - BookLayout.MARGIN_TOP;
        List<BookMark> out = new ArrayList<>();
        if (Math.abs(x - selX) < 2.5f && Math.abs(y - selY) < 2.5f) {
            out.add(new BookMark(markTool(), selBlock, selLineStart, selLineEnd, color()));
            return out;
        }
        BookLayout.Line end = l.lineAt(x, y);
        if (end == null) {
            // Passou da margem: vale a linha nessa altura.
            for (BookLayout.Line c : l.lines) if (!c.tail && y >= c.y && y < c.y + c.height()) end = c;
            if (end == null) return out;
        }
        int b1 = selBlock, c1 = selStart, b2 = end.block, c2 = l.charAt(end, x);
        if (b2 < b1 || b1 == b2 && c2 < c1) {
            int t = b1;
            b1 = b2;
            b2 = t;
            t = c1;
            c1 = c2;
            c2 = t;
        }
        for (int b = b1; b <= b2; b++) {
            int n = s.page.blocks.get(b).text.length(), a = b == b1 ? c1 : 0, z = b == b2 ? c2 : n;
            if (z > a) out.add(new BookMark(markTool(), b, a, z, color()));
        }
        return out;
    }

    private void selection(GuiGraphics g, int i, Sheet s, int mx, int my) {
        if (markTool() == null) return;
        List<BookMark> all = selected(s, mx, my);
        BookLayout l = BookPageRender.layout(s.page);
        for (BookMark m : all)
            for (BookLayout.Line line : l.lines) {
                if (line.block != m.block() || line.tail || m.end() <= line.start || m.start() >= line.end) continue;
                BookPageRender.rect(g, BookLayout.MARGIN_X + l.xAt(line, Math.max(line.start, m.start())), BookLayout.MARGIN_TOP + line.y,
                        BookLayout.MARGIN_X + l.xAt(line, Math.min(line.end, m.end())), BookLayout.MARGIN_TOP + line.y + line.height(), 0x50000000 | color());
            }
    }

    // ------------------------------------------------------------------ marcadores

    private static final int[] TAB = {0xFFB03030, 0xFF2F6FA8, 0xFF3E8E4A, 0xFFC08A2E, 0xFF7A4AA0};

    /** Posição da fita do marcador, em coordenadas do livro; na página aberta ela desce sobre o papel. */
    private float[] tab(int page) {
        boolean left = page < spread * 2 - 1, right = page > spread * 2;
        float w = 8, at = count <= 1 ? 0 : page / (float) count;
        if (!left && !right) {
            float x = page % 2 == 0 ? W - 21 : -21;
            return new float[]{x, -7, x + w, 34};
        }
        float x = left ? -W + 8 + at * (W - 40) : 30 + at * (W - 60);
        return new float[]{x, -7, x + w, 0};
    }

    private void tabs(GuiGraphics g) {
        int k = 0;
        for (int p : bookmarks) {
            float[] r = tab(p);
            int c = TAB[k++ % TAB.length];
            BookPageRender.rect(g, r[0], r[1], r[2], r[3], c);
            BookPageRender.rect(g, r[0], r[1], r[0] + 1, r[3], 0x30FFFFFF);
            if (r[3] > 0) BookPageRender.rect(g, r[0] + 2.5f, r[3] - 3, r[2] - 2.5f, r[3], 0xFFE9DDBF);
        }
        g.flush();
    }

    private int tabAt(double mx, double my) {
        if (spread < 0) return -1;
        float x = (float) (mx - originX()) / scale(), y = (float) (my - originY()) / scale();
        for (int p : bookmarks) {
            float[] r = tab(p);
            if (x >= r[0] && x <= r[2] && y >= r[1] && y <= Math.min(r[3], 2)) return p;
        }
        return -1;
    }

    // ------------------------------------------------------------------ sumário

    private record Entry(String text, int page, boolean mark) {
    }

    private List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        for (int p : bookmarks) out.add(new Entry(Component.translatable("closelook.book.tab", names[p]).getString(), p, true));
        for (Book.Chapter c : chapters) out.add(new Entry(c.title(), c.page(), false));
        return out;
    }

    private int[] indexBox() {
        int w = Math.min(300, width - 40), h = height - BAR - 30;
        return new int[]{(width - w) / 2, 14, w, h};
    }

    private void renderIndex(GuiGraphics g, int mx, int my) {
        int[] b = indexBox();
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], 0xF0201812);
        g.renderOutline(b[0], b[1], b[2], b[3], 0xFF8A6A3E);
        List<Entry> all = entries();
        int rows = (b[3] - 10) / 11;
        indexScroll = Math.max(0, Math.min(Math.max(0, all.size() - rows), indexScroll));
        for (int i = 0; i < rows && i + indexScroll < all.size(); i++) {
            Entry e = all.get(i + indexScroll);
            int y = b[1] + 6 + i * 11;
            boolean over = mx >= b[0] && mx < b[0] + b[2] && my >= y - 1 && my < y + 10;
            String n = names[e.page];
            if (over) g.fill(b[0] + 2, y - 1, b[0] + b[2] - 2, y + 10, 0x40FFE0A0);
            if (e.mark) g.fill(b[0] + 6, y, b[0] + 9, y + 8, 0xFFB03030);
            g.drawString(font, font.plainSubstrByWidth(e.text, b[2] - 34 - font.width(n)), b[0] + 13, y, e.mark ? 0xFFF0B0A0 : 0xFFE9D8B0);
            g.drawString(font, n, b[0] + b[2] - 8 - font.width(n), y, 0xFF9C8B6B);
        }
        g.pose().popPose();
    }

    // ------------------------------------------------------------------ entrada

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (index) {
            int[] b = indexBox();
            if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) {
                int i = (int) ((my - b[1] - 5) / 11) + indexScroll;
                List<Entry> all = entries();
                if (i >= 0 && i < all.size()) {
                    index = false;
                    showPage(all.get(i).page);
                }
                return true;
            }
            index = false;
            return true;
        }
        if (super.mouseClicked(mx, my, button)) return true;
        setFocused(null);
        int[] cs = colors();
        for (int i = 0; i < cs.length; i++)
            if (mx >= swatchX(i) && mx < swatchX(i) + 14 && my >= height - 19 && my < height - 5) {
                if (tool == Tool.PEN) penColor = i;
                else inkColor = i;
                return true;
            }
        if (!inBook(my)) return false;
        if (spread < 0) {
            turn(1);
            return true;
        }
        int tab = tabAt(mx, my);
        if (tab >= 0 && tool != Tool.BOOKMARK) {
            showPage(tab);
            return true;
        }
        int i = pageAt(mx, my);
        if (i < 0) return false;
        Sheet s = sheet(i);
        if (button == 1) {
            if (s != null && s.page != null) {
                int n = BookPageRender.markAt(s.page, s.marks, pageX(i, mx), pageY(my));
                if (n >= 0) {
                    CompoundTag t = new CompoundTag();
                    t.putInt("i", i);
                    t.putInt("n", n);
                    ClientBooks.send("erase", t);
                }
            }
            return true;
        }
        if (button != 0 || s == null || s.page == null && tool != Tool.READ) return true;
        switch (tool) {
            case PENCIL, PEN, HIGHLIGHTER -> {
                BookLayout l = BookPageRender.layout(s.page);
                float x = pageX(i, mx) - BookLayout.MARGIN_X, y = pageY(my) - BookLayout.MARGIN_TOP;
                BookLayout.Line line = l.lineAt(x, y);
                if (line == null) return true;
                selPage = i;
                selBlock = line.block;
                selStart = l.charAt(line, x);
                selLineStart = line.start;
                selLineEnd = line.end;
                selX = x;
                selY = y;
            }
            case BOOKMARK -> page("bookmark", i);
            case TEAR -> {
                boolean cut = DeskTools.hasScissors(minecraft.player);
                minecraft.setScreen(new ConfirmScreen(yes -> {
                    minecraft.setScreen(this);
                    if (yes) page("tear", i);
                }, Component.translatable(cut ? "closelook.page.cut_confirm" : "closelook.page.tear_confirm", names[i]),
                        Component.translatable("closelook.page.confirm_note")));
            }
            case READ -> {
                // Lendo, sem zoom: clicar perto da borda de fora vira a página.
                if (zoom == 0) {
                    float x = pageX(i, mx);
                    if (i % 2 == 0 && x > W * 0.8f) turn(1);
                    else if (i % 2 == 1 && x < W * 0.2f) turn(-1);
                }
            }
            default -> {
            }
        }
        return true;
    }

    private void page(String op, int i) {
        CompoundTag t = new CompoundTag();
        t.putInt("i", i);
        ClientBooks.send(op, t);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (selPage >= 0) return true;
        if (zoom > 0 && inBook(my) && !index) {
            pan((float) dx, (float) dy);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    private void pan(float dx, float dy) {
        float mw = Math.max(0, W * scale() - width / 2f + 30), mh = Math.max(0, (H * scale() - (height - BAR)) / 2 + 30);
        panX = Math.max(-mw, Math.min(mw, panX + dx));
        panY = Math.max(-mh, Math.min(mh, panY + dy));
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (selPage >= 0 && button == 0) {
            Sheet s = sheet(selPage);
            if (s != null && s.page != null && markTool() != null)
                for (BookMark m : selected(s, (int) mx, (int) my)) {
                    CompoundTag t = new CompoundTag();
                    t.putInt("i", selPage);
                    t.put("mark", m.save());
                    ClientBooks.send("mark", t);
                }
            selPage = -1;
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double d) {
        if (index) indexScroll -= (int) Math.signum(d) * 3;
        else if (zoom > 0 && !hasControlDown()) pan(0, (float) d * 24);
        else turn(d < 0 ? 1 : -1);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (goTo.isFocused()) {
            if (key == 257 || key == 335) {
                goTo(goTo.getValue());
                goTo.setValue("");
                setFocused(null);
                return true;
            }
            return super.keyPressed(key, scan, mods);
        }
        if (key == 256 && index) {
            index = false;
            return true;
        }
        if (key == 262 || key == 267) {
            turn(1);
            return true;
        }
        if (key == 263 || key == 266) {
            turn(-1);
            return true;
        }
        if (key == 268) {
            show(-1);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void removed() {
        Magnifier.cursor(false);
    }

    @Override
    public void onClose() {
        ClientBooks.send("close", new CompoundTag());
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
