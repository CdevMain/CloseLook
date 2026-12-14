package br.com.closelook.client.document;

import br.com.closelook.book.BookMark;
import br.com.closelook.client.book.BookPageRender;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.client.screen.ToolButton;
import br.com.closelook.core.DeskTools;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.PageStroke;
import br.com.closelook.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Lápis, caneta e marca-texto na tela de um papel: os botões das ferramentas que estão ao alcance, as tintas e o risco
 * sendo feito. Arrastar risca (com Shift, reto; o marca-texto é sempre reto e se alinha à linha de texto); o botão
 * direito apaga o risco sob o mouse.
 */
public final class StrokeTools {
    private BookMark.Tool tool;
    private int pen, ink;
    private int sx, sy;
    /** Pontos do risco em andamento, na página; nulo se não está riscando. */
    private List<float[]> drawing;

    private static ItemStack icon(BookMark.Tool t) {
        return new ItemStack(switch (t) {
            case PENCIL -> ModItems.PENCIL.get();
            case PEN -> ModItems.PEN.get();
            case HIGHLIGHTER -> ModItems.HIGHLIGHTER.get();
        });
    }

    /** As ferramentas ao alcance agora; serve para saber quando refazer os botões. */
    static String available() {
        StringBuilder b = new StringBuilder();
        for (BookMark.Tool t : BookMark.Tool.values()) b.append(DeskTools.hasTool(Minecraft.getInstance().player, t) ? '1' : '0');
        return b.toString();
    }

    /** Põe os botões a partir de (x, y) e devolve o y livre depois deles. */
    int init(int x, int y, Consumer<AbstractWidget> add, Runnable rebuild) {
        var p = Minecraft.getInstance().player;
        if (tool != null && !DeskTools.hasTool(p, tool)) tool = null;
        int at = x;
        for (BookMark.Tool t : BookMark.Tool.values()) {
            if (!DeskTools.hasTool(p, t)) continue;
            String key = "closelook.book.tool." + t.name().toLowerCase();
            add.accept(ToolButton.item(icon(t), Component.translatable(key), Component.translatable(key).append("\n").append(Component.translatable("closelook.stroke." + t.name().toLowerCase())),
                    false, tool == t, at, y, 24, 20, b -> {
                        tool = tool == t ? null : t;
                        rebuild.run();
                    }));
            at += 26;
        }
        if (at == x) return y;
        sx = x;
        sy = y + 23;
        return colors().length == 0 ? y + 24 : y + 40;
    }

    void none() {
        tool = null;
        drawing = null;
    }

    boolean active() {
        return tool != null;
    }

    private int[] colors() {
        return tool == BookMark.Tool.PEN ? BookMark.PEN_COLORS : tool == BookMark.Tool.HIGHLIGHTER ? BookMark.HIGHLIGHT_COLORS : new int[0];
    }

    private int color() {
        return tool == BookMark.Tool.PEN ? BookMark.PEN_COLORS[pen] : tool == BookMark.Tool.HIGHLIGHTER ? BookMark.HIGHLIGHT_COLORS[ink] : BookMark.PENCIL_COLOR;
    }

    /** As tintas da ferramenta escolhida. */
    void swatches(GuiGraphics g, int mx, int my) {
        int[] c = colors();
        for (int i = 0; i < c.length; i++) {
            int x = sx + i * 18;
            boolean on = i == (tool == BookMark.Tool.PEN ? pen : ink);
            g.fill(x, sy, x + 15, sy + 12, on ? 0xFFFFF3D6 : CloseLookUi.inside(mx, my, x, sy, 15, 12) ? 0xFFB8B0A0 : 0xFF3A362F);
            g.fill(x + 1, sy + 1, x + 14, sy + 11, 0xFF000000 | c[i]);
        }
    }

    boolean clickSwatch(double mx, double my) {
        for (int i = 0; i < colors().length; i++)
            if (CloseLookUi.inside(mx, my, sx + i * 18, sy, 15, 12)) {
                if (tool == BookMark.Tool.PEN) pen = i;
                else ink = i;
                return true;
            }
        return false;
    }

    // ------------------------------------------------------------------ riscar

    /** {@code px}, {@code py}: ponto na página. */
    boolean press(DocumentPage page, float px, float py, int button, IntConsumer erase) {
        if (tool == null) return false;
        if (button == 1) {
            int i = PageStroke.at(page.strokes, px, py);
            if (i >= 0) erase.accept(i);
            return true;
        }
        if (button != 0) return false;
        drawing = new ArrayList<>();
        drawing.add(new float[]{px, tool == BookMark.Tool.HIGHLIGHTER ? snap(page, px, py) : py});
        return true;
    }

    /** Meio da linha de texto sob o ponto, para o marca-texto cobrir a linha certinho; sem texto ali, o próprio ponto. */
    private static float snap(DocumentPage page, float px, float py) {
        var font = Minecraft.getInstance().font;
        for (DocumentLayer l : page.layers) {
            if (l.kind != DocumentLayer.Kind.TEXT || l.rotation != 0) continue;
            float x = (px - DocumentRenderer.originX(page, l) - l.x) / l.scale, top = DocumentRenderer.originY(page, l) + l.y, y = (py - top) / l.scale;
            for (var line : DocumentRenderer.flow(font, page, l))
                if (!line.text().isBlank() && y >= line.y() - 1 && y < line.y() + DocumentRenderer.LINE_H && x >= line.x() - 8 && x <= line.x() + line.width())
                    return top + (line.y() + 4) * l.scale;
        }
        return py;
    }

    boolean drag(float px, float py) {
        if (drawing == null) return false;
        float[] first = drawing.get(0), last = drawing.get(drawing.size() - 1);
        boolean marker = tool == BookMark.Tool.HIGHLIGHTER;
        if (marker || Screen.hasShiftDown()) {
            // reto; quase na horizontal, fica na horizontal
            if (Math.abs(py - first[1]) < Math.max(marker ? 7 : 2, Math.abs(px - first[0]) * 0.12f)) py = first[1];
            drawing.subList(1, drawing.size()).clear();
            drawing.add(new float[]{px, py});
        } else if (Math.hypot(px - last[0], py - last[1]) > 0.8) drawing.add(new float[]{px, py});
        return true;
    }

    /** O risco pronto, ou nulo se foi só um toque. */
    PageStroke release() {
        if (drawing == null) return null;
        List<float[]> pts = drawing;
        drawing = null;
        if (pts.size() < 2 || pts.size() == 2 && Math.hypot(pts.get(1)[0] - pts.get(0)[0], pts.get(1)[1] - pts.get(0)[1]) < 1.5) return null;
        return stroke(pts);
    }

    private PageStroke stroke(List<float[]> pts) {
        // longo demais: guarda pontos espaçados por igual, sempre com o último
        int n = Math.min(pts.size(), PageStroke.MAX_POINTS);
        int[] out = new int[n * 2];
        for (int i = 0; i < n; i++) {
            float[] p = pts.get(n == 1 ? 0 : (int) ((long) i * (pts.size() - 1) / (n - 1)));
            out[i * 2] = Math.round(p[0] * PageStroke.UNIT);
            out[i * 2 + 1] = Math.round(p[1] * PageStroke.UNIT);
        }
        return new PageStroke(tool, color(), out);
    }

    /** Na escala da página: o risco em andamento e, com o botão direito à mão, qual seria apagado. */
    void preview(GuiGraphics g) {
        if (drawing != null && drawing.size() > 1) draw(g, stroke(drawing));
    }

    // ------------------------------------------------------------------ desenho

    public static void draw(GuiGraphics g, List<PageStroke> all) {
        for (PageStroke s : all) if (s.tool() == BookMark.Tool.HIGHLIGHTER) draw(g, s);
        for (PageStroke s : all) if (s.tool() != BookMark.Tool.HIGHLIGHTER) draw(g, s);
    }

    private static void draw(GuiGraphics g, PageStroke s) {
        boolean marker = s.tool() == BookMark.Tool.HIGHLIGHTER, pencil = s.tool() == BookMark.Tool.PENCIL;
        float half = s.width() / 2;
        for (int i = 1; i < s.size(); i++) {
            float x0 = s.x(i - 1), y0 = s.y(i - 1), dx = s.x(i) - x0, dy = s.y(i) - y0, len = (float) Math.hypot(dx, dy);
            if (len < 0.01f) continue;
            // a caneta e o lápis avançam um tiquinho para as emendas não abrirem; o marca-texto não, para não escurecer
            float over = marker ? 0 : half * 0.7f;
            int alpha = marker ? 0x8C : pencil ? 0x90 + i * 37 % 48 : 0xF0;
            g.pose().pushPose();
            g.pose().translate(x0, y0, 0);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotation((float) Math.atan2(dy, dx)));
            BookPageRender.rect(g, -over, -half, len + over, half, alpha << 24 | s.color());
            if (marker) BookPageRender.rect(g, -0.8f, -half + 0.8f, len + 0.8f, half - 0.8f, 0x30000000 | s.color());
            g.pose().popPose();
        }
    }

    void sound() {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.BRUSH_GENERIC, tool == BookMark.Tool.HIGHLIGHTER ? 1.3f : 1.8f, 0.35f));
    }
}
