package br.com.closelook.client.book;

import br.com.closelook.CloseLook;
import br.com.closelook.book.BookBlock;
import br.com.closelook.book.BookLayout;
import br.com.closelook.book.BookMark;
import br.com.closelook.book.BookPage;
import br.com.closelook.client.document.ClientImages;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Desenha uma folha de livro em coordenadas de página (192 x 256): papel, gravuras (a tinta entra no papel), riscos
 * dos leitores e o texto diagramado. Usado pelo leitor e pela folha arrancada, que vira documento.
 */
public final class BookPageRender {
    public static final ResourceLocation PAPER = CloseLook.id("textures/document/paper/book_page.png");
    private static final int INK = 0xFF2B2118;

    private record Word(FormattedCharSequence text, float x, float y, float scale) {
    }

    private record Ready(BookLayout layout, List<Word> words) {
    }

    private static final Map<BookPage, Ready> CACHE = new java.util.LinkedHashMap<>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<BookPage, Ready> e) {
            return size() > 48;
        }
    };
    private static final Map<Integer, Float> WIDTHS = new HashMap<>();

    /** Faixa (em pontos da tela) que está sendo desenhada pela lupa: o que fica fora não precisa ser desenhado. */
    public static float visibleTop = Float.NEGATIVE_INFINITY, visibleBottom = Float.POSITIVE_INFINITY;

    private BookPageRender() {
    }

    private static final BookLayout.Metrics FONT = (cp, bold) -> WIDTHS.computeIfAbsent(cp * 2 + (bold ? 1 : 0), k -> {
        Font f = Minecraft.getInstance().font;
        return f.getSplitter().stringWidth(Component.literal(new String(Character.toChars(cp))).withStyle(Style.EMPTY.withBold(bold)));
    });

    public static void clear() {
        CACHE.clear();
        WIDTHS.clear();
    }

    public static BookLayout layout(BookPage page) {
        return ready(page).layout;
    }

    private static Ready ready(BookPage page) {
        return CACHE.computeIfAbsent(page, p -> {
            BookLayout l = BookLayout.fit(p, FONT, BookLayout.MIN_SCALE);
            List<Word> words = new ArrayList<>();
            for (BookLayout.Line line : l.lines) {
                BookBlock b = p.blocks.get(line.block);
                String s = line.tail ? b.tail : b.text;
                int i = line.start;
                // Linha justificada: palavra por palavra; as outras, trecho por trecho do mesmo estilo.
                while (i < line.end) {
                    int style = line.tail ? 0 : b.styleAt(i), j = i;
                    while (j < line.end && (line.tail || b.styleAt(j) == style) && (line.gap == 0 || s.charAt(j) != ' ')) j++;
                    if (j > i) {
                        Style st = Style.EMPTY.withBold((style & BookBlock.BOLD) != 0).withItalic((style & BookBlock.ITALIC) != 0)
                                .withUnderlined((style & BookBlock.UNDERLINE) != 0);
                        words.add(new Word(Component.literal(s.substring(i, j)).withStyle(st).getVisualOrderText(), l.xAt(line, i), line.y, line.scale));
                    }
                    i = j;
                    while (i < line.end && line.gap != 0 && s.charAt(i) == ' ') i++;
                }
            }
            return new Ready(l, words);
        });
    }

    /** Retângulo com medidas quebradas. */
    public static void rect(GuiGraphics g, float x0, float y0, float x1, float y1, int argb) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x0, y0, 0);
        pose.scale((x1 - x0) / 16f, (y1 - y0) / 16f, 1);
        g.fill(0, 0, 16, 16, argb);
        pose.popPose();
    }

    private static boolean hidden(GuiGraphics g, float y, float h) {
        if (visibleTop == Float.NEGATIVE_INFINITY) return false;
        var m = g.pose().last().pose();
        float a = m.transform(new org.joml.Vector4f(0, y, 0, 1)).y, b = m.transform(new org.joml.Vector4f(0, y + h, 0, 1)).y;
        return Math.max(a, b) < visibleTop - 2 || Math.min(a, b) > visibleBottom + 2;
    }

    /** Só o papel da folha; {@code shadeLeft} escurece o lado da costura. */
    public static void paper(GuiGraphics g) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(PAPER, 0, 0, BookLayout.PAGE_W, BookLayout.PAGE_H, 0, 0, 96, 128, 96, 128);
    }

    public static void content(GuiGraphics g, BookPage page, List<BookMark> marks) {
        Font font = Minecraft.getInstance().font;
        Ready r = ready(page);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(BookLayout.MARGIN_X, BookLayout.MARGIN_TOP, 0);
        for (BookLayout.Picture p : r.layout.pictures) if (!hidden(g, p.y(), p.h())) picture(g, font, page.blocks.get(p.block()), p);
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (BookMark m : marks) if (m.tool() == BookMark.Tool.HIGHLIGHTER) mark(g, page, r.layout, m);
        for (BookLayout.Rule l : r.layout.rules) if (!hidden(g, l.y(), 1)) rect(g, l.x(), l.y(), l.x() + l.w(), l.y() + 0.5f, 0xB02B2118);
        g.drawManaged(() -> {
            for (Word w : r.words) {
                if (hidden(g, w.y, BookLayout.LINE * w.scale)) continue;
                pose.pushPose();
                pose.translate(w.x, w.y, 0);
                pose.scale(w.scale, w.scale, 1);
                g.drawString(font, w.text, 0, 0, INK, false);
                pose.popPose();
            }
        });
        for (BookMark m : marks) if (m.tool() != BookMark.Tool.HIGHLIGHTER) mark(g, page, r.layout, m);
        if (!page.label.isEmpty()) {
            String n = page.label;
            pose.pushPose();
            pose.translate(BookLayout.TEXT_W / 2, BookLayout.TEXT_H + 4, 0);
            pose.scale(0.6f, 0.6f, 1);
            g.drawString(font, n, -font.width(n) / 2, 0, 0xFF7A6A55, false);
            pose.popPose();
        }
        g.flush();
        pose.popPose();
    }

    private static void picture(GuiGraphics g, Font font, BookBlock b, BookLayout.Picture p) {
        var pose = g.pose();
        ClientImages.Entry e = b.image.isEmpty() ? null : ClientImages.get(b.image, null);
        pose.pushPose();
        pose.translate(p.x(), p.y(), 0);
        if (e != null && e.state == ClientImages.State.READY && e.texture != null) {
            g.flush();
            pose.scale(p.w() / 256f, p.h() / 256f, 1);
            // Multiplica: o branco da gravura some e fica só a tinta, impressa no papel.
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ZERO);
            // A textura volta a ter filtro suave: as gravuras têm traço fino.
            Minecraft.getInstance().getTextureManager().getTexture(e.texture).setFilter(true, false);
            g.blit(e.texture, 0, 0, 256, 256, 0, 0, e.width, e.height, e.width, e.height);
            RenderSystem.defaultBlendFunc();
        } else {
            rect(g, 0, 0, p.w(), p.h(), 0x18000000);
            String s = e == null || e.state == ClientImages.State.FAILED ? (b.alt.isEmpty() ? "✕" : b.alt) : "…";
            pose.scale(0.5f, 0.5f, 1);
            int w = Math.max(10, (int) (p.w() * 2) - 4), y = 2;
            for (FormattedCharSequence line : font.split(Component.literal(s), w)) {
                if (y + 9 > p.h() * 2) break;
                g.drawString(font, line, 2, y, 0xFF7A6A55, false);
                y += 9;
            }
        }
        pose.popPose();
    }

    private static void mark(GuiGraphics g, BookPage page, BookLayout l, BookMark m) {
        if (m.block() < 0 || m.block() >= page.blocks.size()) return;
        for (BookLayout.Line line : l.lines) {
            if (line.block != m.block() || line.tail || m.end() <= line.start || m.start() >= line.end || hidden(g, line.y, line.height())) continue;
            float x0 = l.xAt(line, Math.max(line.start, m.start())), x1 = l.xAt(line, Math.min(line.end, m.end()));
            if (x1 <= x0) continue;
            float h = line.height();
            switch (m.tool()) {
                case HIGHLIGHTER -> {
                    rect(g, x0 - 0.8f, line.y - 0.6f, x1 + 0.8f, line.y + h - 0.5f, 0x8C000000 | m.color());
                    rect(g, x0 - 1.2f, line.y + 0.2f, x1 + 1.4f, line.y + h - 1.4f, 0x30000000 | m.color());
                }
                case PEN -> rect(g, x0, line.y + h - 1f, x1, line.y + h - 0.45f, 0xF0000000 | m.color());
                case PENCIL -> {
                    // Grafite: traço claro que treme um pouco.
                    int n = Math.max(1, (int) ((x1 - x0) / 5));
                    for (int i = 0; i < n; i++) {
                        float a = x0 + (x1 - x0) * i / n, b = x0 + (x1 - x0) * (i + 1) / n;
                        float dy = (float) Math.sin((m.start() + i) * 1.7) * 0.18f;
                        rect(g, a, line.y + h - 0.95f + dy, b, line.y + h - 0.5f + dy, (0x90 + (i * 37 % 48)) << 24 | m.color());
                    }
                }
            }
        }
    }

    /** Índice do risco (o mais recente) sob o ponto, em coordenadas de página; -1 se nenhum. */
    public static int markAt(BookPage page, List<BookMark> marks, float px, float py) {
        BookLayout l = layout(page);
        float x = px - BookLayout.MARGIN_X, y = py - BookLayout.MARGIN_TOP;
        for (int i = marks.size() - 1; i >= 0; i--) {
            BookMark m = marks.get(i);
            for (BookLayout.Line line : l.lines) {
                if (line.block != m.block() || line.tail || m.end() <= line.start || m.start() >= line.end) continue;
                if (y < line.y - 1 || y > line.y + line.height()) continue;
                if (x >= l.xAt(line, Math.max(line.start, m.start())) - 1 && x <= l.xAt(line, Math.min(line.end, m.end())) + 1) return i;
            }
        }
        return -1;
    }

    /**
     * Borda da folha que saiu do livro, do lado da costura: rasgada (irregular) ou cortada com tesoura (reta). Desenhada
     * por cima, na cor do fundo não dá: por isso o papel da folha arrancada começa depois dela.
     */
    public static float tornEdge(int y) {
        return 3.2f + (float) (Math.sin(y * 0.9) * 1.1 + Math.sin(y * 0.37 + 2) * 1.3 + Math.sin(y * 2.3) * 0.5);
    }

    /** Folha solta: papel com a borda rasgada ou cortada, e o conteúdo igual ao que estava no livro. */
    public static void loose(GuiGraphics g, BookPage page, List<BookMark> marks, boolean cut) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        looseEdge(g, PAPER, 96, 128, BookLayout.PAGE_W, BookLayout.PAGE_H, cut);
        content(g, page, marks);
    }

    /** Papel de qualquer documento, sem a tira que ficou presa na origem. */
    public static void looseEdge(GuiGraphics g, ResourceLocation tex, int tw, int th, int w, int h, boolean cut) {
        var pose = g.pose();
        int step = cut ? h : 2;
        for (int y = 0; y < h; y += step) {
            float x = cut ? 2.5f : Math.max(0.5f, tornEdge(y));
            float k = tw / (float) w;
            pose.pushPose();
            pose.translate(x, 0, 0);
            // recorte horizontal fino: a faixa começa em x e vai até a borda de fora
            g.blit(tex, 0, y, (int) (w - x), step, x * k, y * th / (float) h, (int) ((w - x) * k), Math.max(1, step * th / h), tw, th);
            pose.popPose();
            if (!cut) rect(g, x - 0.6f, y, x + 0.5f, y + step, 0xFFF7F1E2);
        }
    }
}
