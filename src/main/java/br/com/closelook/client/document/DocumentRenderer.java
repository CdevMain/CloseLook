package br.com.closelook.client.document;

import br.com.closelook.CloseLook;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.StampDesign;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentRules;
import br.com.closelook.document.DocumentSprite;
import br.com.closelook.document.DocumentType;
import br.com.closelook.document.TextFlow;
import br.com.closelook.network.DocContext;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * Desenha páginas de documento em coordenadas de página (0,0 = canto superior esquerdo), usando a
 * pose atual do {@link GuiGraphics}; o mesmo código serve ao leitor, ao editor e às miniaturas do
 * quadro. Papel, sprites e papel amassado vêm de textures/document.
 */
public final class DocumentRenderer {
    public static final ResourceLocation NOTE_SLIP = CloseLook.id("textures/document/note_slip.png");
    public static final ResourceLocation CRUMPLED = CloseLook.id("textures/document/crumpled.png");
    private static final ResourceLocation UNIFORM = new ResourceLocation("minecraft", "uniform");
    public static final int LINE_H = 9;

    private DocumentRenderer() {
    }

    public static ResourceLocation paper(DocumentType t) {
        return CloseLook.id("textures/document/paper/" + t.key() + ".png");
    }

    private static int paperTexW(DocumentType t) {
        return t == DocumentType.PHOTO ? 88 : 96;
    }

    private static int paperTexH(DocumentType t) {
        return t == DocumentType.PHOTO ? 100 : 128;
    }

    public static ResourceLocation sprite(DocumentSprite s) {
        return CloseLook.id("textures/document/sprite/" + s.key() + ".png");
    }

    /** Origem da camada na página: em grupos de notas, o canto da nota. */
    public static float originX(DocumentPage page, DocumentLayer l) {
        return page.isNoteGroup() ? DocumentRules.noteX(l.slot, page.notes) : 0;
    }

    public static float originY(DocumentPage page, DocumentLayer l) {
        return page.isNoteGroup() ? DocumentRules.noteY(l.slot, page.notes) : 0;
    }

    public static Style textStyle(DocumentLayer l) {
        Style s = Style.EMPTY.withBold(l.bold).withItalic(l.italic).withUnderlined(l.underline);
        return l.handwriting ? s.withFont(UNIFORM) : s;
    }

    public static List<FormattedCharSequence> lines(Font font, DocumentLayer l) {
        return font.split(Component.literal(l.text).withStyle(textStyle(l)), Math.max(1, l.width));
    }

    /**
     * Imagens da mesma página (e da mesma nota) bloqueiam a escrita: viram retângulos nas coordenadas
     * locais do texto. Texto girado não contorna (as linhas seguem a própria rotação).
     */
    public static List<TextFlow.Block> blocks(DocumentPage page, DocumentLayer text) {
        List<TextFlow.Block> out = new ArrayList<>();
        if (page == null || text.rotation != 0) return out;
        double tx = originX(page, text) + text.x, ty = originY(page, text) + text.y;
        double ts = Math.max(0.01, text.scale);
        for (DocumentLayer o : page.layers) {
            // Marca d'água fica por baixo do texto: não empurra as linhas.
            if (o == text || o.kind != DocumentLayer.Kind.IMAGE || o.watermark) continue;
            if (page.isNoteGroup() && o.slot != text.slot) continue;
            double hw = o.imageWidth * o.scale / 2.0, hh = o.imageHeight * o.scale / 2.0;
            double cx = originX(page, o) + o.x + hw, cy = originY(page, o) + o.y + hh;
            double a = Math.toRadians(o.rotation), c = Math.abs(Math.cos(a)), s = Math.abs(Math.sin(a));
            double ex = c * hw + s * hh, ey = s * hw + c * hh;
            out.add(new TextFlow.Block((cx - ex - tx) / ts, (cy - ey - ty) / ts, (cx + ex - tx) / ts, (cy + ey - ty) / ts));
        }
        return out;
    }

    /** Linhas do texto já contornando as imagens da página. */
    public static List<TextFlow.Line> flow(Font font, DocumentPage page, DocumentLayer l) {
        Style style = textStyle(l);
        return TextFlow.layout(l.text, Math.max(1, l.width), LINE_H, blocks(page, l),
                (rest, w) -> font.getSplitter().findLineBreak(rest, w, style));
    }

    /** Largura e altura sem escala, considerando o contorno das imagens da página. */
    public static float[] size(Font font, DocumentPage page, DocumentLayer l) {
        if (l.kind == DocumentLayer.Kind.TEXT) return new float[]{l.width, TextFlow.height(flow(font, page, l), LINE_H)};
        return size(font, l);
    }

    /** Largura e altura sem escala. */
    public static float[] size(Font font, DocumentLayer l) {
        return switch (l.kind) {
            case TEXT -> new float[]{l.width, Math.max(1, lines(font, l).size()) * LINE_H};
            case IMAGE -> new float[]{l.imageWidth, l.imageHeight};
            case SPRITE -> l.sprite == null ? new float[]{32, 32} : new float[]{l.sprite.width(), l.sprite.height()};
            case STAMP -> new float[]{StampDesign.widthOf(l.stampPixels) * StampDesign.UNIT, StampDesign.heightOf(l.stampPixels) * StampDesign.UNIT};
        };
    }

    public static void drawPage(GuiGraphics g, DocumentType type, DocumentPage page, DocContext ctx) {
        Font font = Minecraft.getInstance().font;
        int w = type.pageWidth(), h = type.pageHeight();
        RenderSystem.enableBlend();
        if (page.book != null) br.com.closelook.client.book.BookPageRender.loose(g, page.book, page.bookMarks, page.edge == DocumentPage.CUT);
        else if (!type.isNotes()) {
            DocumentType look = page.paper.isEmpty() ? type : DocumentType.byName(page.paper);
            if (page.edge != DocumentPage.WHOLE && look != DocumentType.PHOTO)
                br.com.closelook.client.book.BookPageRender.looseEdge(g, paper(look), paperTexW(look), paperTexH(look), w, h, page.edge == DocumentPage.CUT);
            else g.blit(paper(look), 0, 0, w, h, 0, 0, paperTexW(look), paperTexH(look), paperTexW(look), paperTexH(look));
        }
        if (page.isNoteGroup()) {
            for (int s = 0; s < page.notes; s++) {
                int nx = DocumentRules.noteX(s, page.notes), ny = DocumentRules.noteY(s, page.notes);
                g.fill(nx + 2, ny + 2, nx + DocumentRules.NOTE_W + 2, ny + DocumentRules.NOTE_H + 2, 0x40000000);
                g.blit(NOTE_SLIP, nx, ny, DocumentRules.NOTE_W, DocumentRules.NOTE_H, 0, 0, 42, 48, 42, 48);
            }
        }
        // Nada passa da borda do papel: o que ficar para fora (carimbo no canto, imagem grande) é cortado.
        boolean clip = !type.isNotes() && clipToPage(g, w, h);
        for (DocumentLayer l : page.layers) if (l.kind == DocumentLayer.Kind.IMAGE && l.watermark) drawWatermark(g, page, l, ctx, w, h);
        for (DocumentLayer l : page.layers) if (!(l.kind == DocumentLayer.Kind.IMAGE && l.watermark)) drawLayer(g, font, page, l, ctx);
        if (!page.strokes.isEmpty()) {
            prepareBlend(g);
            StrokeTools.draw(g, page.strokes);
        }
        if (page.crumpled) {
            // Depois de texto o lote desliga a transparência; sem religar, as dobras viram borrões opacos.
            prepareBlend(g);
            g.setColor(1, 1, 1, 0.9f);
            g.blit(CRUMPLED, 0, 0, w, h, 0, 0, 96, 128, 96, 128);
            g.setColor(1, 1, 1, 1);
        }
        if (clip) {
            g.flush();
            g.disableScissor();
        }
        RenderSystem.disableBlend();
    }

    /** Opacidade máxima da marca d'água (bem leve, atrás de tudo). */
    public static final float WATERMARK_ALPHA = 0.14f;

    /** Recorte (scissor) na área da página, em coordenadas de tela, a partir da transformação atual. */
    private static boolean clipToPage(GuiGraphics g, int w, int h) {
        var m = g.pose().last().pose();
        org.joml.Vector4f a = m.transform(new org.joml.Vector4f(0, 0, 0, 1));
        org.joml.Vector4f b = m.transform(new org.joml.Vector4f(w, h, 0, 1));
        org.joml.Vector4f c = m.transform(new org.joml.Vector4f(w, 0, 0, 1));
        org.joml.Vector4f d = m.transform(new org.joml.Vector4f(0, h, 0, 1));
        int x0 = (int) Math.floor(Math.min(Math.min(a.x, b.x), Math.min(c.x, d.x)));
        int y0 = (int) Math.floor(Math.min(Math.min(a.y, b.y), Math.min(c.y, d.y)));
        int x1 = (int) Math.ceil(Math.max(Math.max(a.x, b.x), Math.max(c.x, d.x)));
        int y1 = (int) Math.ceil(Math.max(Math.max(a.y, b.y), Math.max(c.y, d.y)));
        if (x1 <= x0 || y1 <= y0) return false;
        g.flush();
        g.enableScissor(x0, y0, x1, y1);
        return true;
    }

    /** Marca d'água: a imagem ajustada à página inteira, centralizada e bem clara. */
    private static void drawWatermark(GuiGraphics g, DocumentPage page, DocumentLayer l, DocContext ctx, int w, int h) {
        ClientImages.Entry e = ClientImages.get(l.image, ctx);
        if (e.state != ClientImages.State.READY || e.texture == null) return;
        float k = Math.min(w / (float) e.width, h / (float) e.height);
        int iw = Math.max(1, Math.round(e.width * k)), ih = Math.max(1, Math.round(e.height * k));
        prepareBlend(g);
        g.setColor(1, 1, 1, Math.min(WATERMARK_ALPHA, l.opacity * WATERMARK_ALPHA));
        g.blit(e.texture, (w - iw) / 2, (h - ih) / 2, iw, ih, 0, 0, e.width, e.height, e.width, e.height);
        g.setColor(1, 1, 1, 1);
    }

    private static final float MIN_SPRITE_ALPHA = 0.25f;

    /**
     * O texto é desenhado em lote e, ao ser descarregado, desliga a mistura de transparência. Sem isto, um
     * sprite desenhado depois de texto (ou durante um arrasto, quando o lote descarrega em outro momento)
     * perdia a transparência. Descarrega o texto pendente e religa a mistura antes de cada imagem/sprite.
     */
    private static void prepareBlend(GuiGraphics g) {
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    public static void drawLayer(GuiGraphics g, Font font, DocumentPage page, DocumentLayer l, DocContext ctx) {
        float[] sz = size(font, page, l);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(originX(page, l) + l.x + sz[0] * l.scale / 2f, originY(page, l) + l.y + sz[1] * l.scale / 2f, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(l.rotation));
        pose.scale(l.scale, l.scale, 1);
        pose.translate(-sz[0] / 2f, -sz[1] / 2f, 0);
        int alpha = Math.max(12, Math.round(l.opacity * 255));
        switch (l.kind) {
            case TEXT -> {
                Style style = textStyle(l);
                for (TextFlow.Line line : flow(font, page, l)) {
                    FormattedCharSequence seq = Component.literal(line.text()).withStyle(style).getVisualOrderText();
                    int lw = font.width(seq);
                    int x = line.x() + (l.align == 1 ? (line.width() - lw) / 2 : l.align == 2 ? line.width() - lw : 0);
                    g.drawString(font, seq, x, line.y(), (alpha << 24) | (l.color & 0xFFFFFF), false);
                }
            }
            case IMAGE -> {
                ClientImages.Entry e = ClientImages.get(l.image, ctx);
                int iw = Math.round(l.imageWidth), ih = Math.round(l.imageHeight);
                if (e.state == ClientImages.State.READY) {
                    prepareBlend(g);
                    g.setColor(1, 1, 1, l.opacity);
                    g.blit(e.texture, 0, 0, iw, ih, 0, 0, e.width, e.height, e.width, e.height);
                    g.setColor(1, 1, 1, 1);
                } else {
                    g.fill(0, 0, iw, ih, (alpha << 24) | 0x5A5650);
                    String s = e.state == ClientImages.State.FAILED ? "✕" : "…";
                    g.drawString(font, s, (iw - font.width(s)) / 2, (ih - 8) / 2, 0xFFE8E2D0, false);
                }
            }
            case SPRITE -> {
                if (l.sprite != null) {
                    float r = 1, gr = 1, b = 1;
                    if (l.sprite.tintable()) {
                        r = ((l.color >> 16) & 0xFF) / 255f;
                        gr = ((l.color >> 8) & 0xFF) / 255f;
                        b = (l.color & 0xFF) / 255f;
                    }
                    prepareBlend(g);
                    // Carimbos e demais sprites nunca ficam invisíveis.
                    g.setColor(r, gr, b, Math.max(MIN_SPRITE_ALPHA, l.opacity));
                    int sw = l.sprite.width(), sh = l.sprite.height();
                    g.blit(sprite(l.sprite), 0, 0, sw, sh, 0, 0, sw, sh, sw, sh);
                    g.setColor(1, 1, 1, 1);
                }
            }
            case STAMP -> drawStamp(g, l.stampPixels, l.color, l.stampSeed, Math.max(MIN_SPRITE_ALPHA, l.opacity) * 0.92f);
        }
        pose.popPose();
    }

    /** Impressão do carimbo, pixel a pixel, com as variações de tonalidade da identidade do carimbo. */
    public static void drawStamp(GuiGraphics g, byte[] pixels, int color, long seed, float opacity) {
        drawStamp(g, pixels, color, seed, opacity, magnified);
    }

    /** Quando true, o desenho de carimbos realça as variações de tom (vista pela lente da lupa). */
    public static boolean magnified;

    public static void drawStamp(GuiGraphics g, byte[] pixels, int color, long seed, float opacity, boolean magnify) {
        if (!StampDesign.validPixels(pixels)) return;
        prepareBlend(g);
        int a = Math.round(Math.max(0, Math.min(1, opacity)) * 255) << 24, u = StampDesign.UNIT;
        int w = StampDesign.widthOf(pixels);
        for (int i = 0; i < pixels.length; i++) {
            if (pixels[i] == 0) continue;
            int x = (i % w) * u, y = (i / w) * u;
            g.fill(x, y, x + u, y + u, a | StampDesign.shade(color, seed, i, magnify));
        }
    }

    /** Camada sob o ponto (coordenadas de página), da frente para trás; -1 se nenhuma. */
    public static int hit(Font font, DocumentPage page, double px, double py) {
        // Marca d'água fica no fundo da página inteira: não é clicável no papel (seleciona-se pela lista de camadas).
        for (int i = page.layers.size() - 1; i >= 0; i--)
            if (!isWatermark(page.layers.get(i)) && contains(font, page, page.layers.get(i), px, py)) return i;
        return -1;
    }

    /**
     * Ponto sobre a camada. Sprites usam o pixel exato (só onde a textura é visível); texto e imagens
     * usam o retângulo.
     */
    public static boolean contains(Font font, DocumentPage page, DocumentLayer l, double px, double py) {
        float[] sz = size(font, page, l);
        double cx = originX(page, l) + l.x + sz[0] * l.scale / 2.0, cy = originY(page, l) + l.y + sz[1] * l.scale / 2.0;
        double a = Math.toRadians(-l.rotation);
        double dx = px - cx, dy = py - cy;
        double lx = (dx * Math.cos(a) - dy * Math.sin(a)) / l.scale, ly = (dx * Math.sin(a) + dy * Math.cos(a)) / l.scale;
        if (l.kind == DocumentLayer.Kind.SPRITE && l.sprite != null)
            return SpriteMasks.solid(l.sprite, lx + sz[0] / 2.0, ly + sz[1] / 2.0);
        if (l.kind == DocumentLayer.Kind.STAMP) {
            StampDesign d = l.stampDesign();
            int gx = (int) Math.floor((lx + sz[0] / 2.0) / StampDesign.UNIT), gy = (int) Math.floor((ly + sz[1] / 2.0) / StampDesign.UNIT);
            return StampDesign.validPixels(d.pixels()) && d.ink(gx, gy);
        }
        return Math.abs(lx) <= sz[0] / 2.0 + 1 && Math.abs(ly) <= sz[1] / 2.0 + 1;
    }

    /** Contorno da camada selecionada (no editor). */
    public static boolean isWatermark(DocumentLayer l) {
        return l.kind == DocumentLayer.Kind.IMAGE && l.watermark;
    }

    public static void outline(GuiGraphics g, Font font, DocumentPage page, DocumentLayer l, int color) {
        if (isWatermark(l)) return;
        float[] sz = size(font, page, l);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(originX(page, l) + l.x + sz[0] * l.scale / 2f, originY(page, l) + l.y + sz[1] * l.scale / 2f, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(l.rotation));
        pose.scale(l.scale, l.scale, 1);
        int w = Math.round(sz[0]), h = Math.round(sz[1]);
        int x0 = -w / 2 - 1, y0 = -h / 2 - 1, x1 = x0 + w + 2, y1 = y0 + h + 2;
        g.fill(x0, y0, x1, y0 + 1, color);
        g.fill(x0, y1 - 1, x1, y1, color);
        g.fill(x0, y0, x0 + 1, y1, color);
        g.fill(x1 - 1, y0, x1, y1, color);
        pose.popPose();
    }
}
