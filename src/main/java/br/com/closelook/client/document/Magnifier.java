package br.com.closelook.client.document;

import br.com.closelook.item.MagnifierItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/**
 * Lente da lupa: um círculo que acompanha o cursor e mostra o conteúdo ampliado. O círculo é feito com faixas
 * horizontais de recorte (a página é desenhada uma vez por faixa); dentro dele, os carimbos aparecem com as
 * variações de tom realçadas. Enquanto a lente está sobre a página, o cursor do sistema some.
 */
public final class Magnifier {
    public static final int RADIUS = 46;
    public static final float ZOOM = 2.5f;
    private static final int STRIP = 3;
    private static boolean hidden;

    private Magnifier() {
    }

    public static boolean available() {
        return MagnifierItem.has(Minecraft.getInstance().player);
    }

    /** Esconde/mostra o cursor do sistema (a lente o substitui). */
    public static void cursor(boolean hide) {
        if (hide == hidden) return;
        hidden = hide;
        GLFW.glfwSetInputMode(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_CURSOR,
                hide ? GLFW.GLFW_CURSOR_HIDDEN : GLFW.GLFW_CURSOR_NORMAL);
    }

    /**
     * Desenha a lente em (mx, my), recortada ao retângulo {@code clip} (x, y, w, h). {@code content} desenha o
     * conteúdo normal (sem ampliação); a lente aplica a ampliação em volta do cursor.
     */
    public static void lens(GuiGraphics g, int mx, int my, int[] clip, Runnable content) {
        int r = RADIUS;
        boolean prev = DocumentRenderer.magnified;
        DocumentRenderer.magnified = true;
        try {
            for (int y = -r; y < r; y += STRIP) {
                double yc = y + STRIP / 2.0;
                int half = (int) Math.floor(Math.sqrt(Math.max(0, r * r - yc * yc)));
                if (half <= 0) continue;
                int x0 = Math.max(clip[0], mx - half), x1 = Math.min(clip[0] + clip[2], mx + half);
                int y0 = Math.max(clip[1], my + y), y1 = Math.min(clip[1] + clip[3], my + y + STRIP);
                if (x0 >= x1 || y0 >= y1) continue;
                g.enableScissor(x0, y0, x1, y1);
                g.fill(x0, y0, x1, y1, 0xFF141210);
                g.pose().pushPose();
                g.pose().translate(mx, my, 0);
                g.pose().scale(ZOOM, ZOOM, 1);
                g.pose().translate(-mx, -my, 0);
                br.com.closelook.client.book.BookPageRender.visibleTop = y0;
                br.com.closelook.client.book.BookPageRender.visibleBottom = y1;
                content.run();
                g.pose().popPose();
                g.disableScissor();
            }
        } finally {
            DocumentRenderer.magnified = prev;
            br.com.closelook.client.book.BookPageRender.visibleTop = Float.NEGATIVE_INFINITY;
            br.com.closelook.client.book.BookPageRender.visibleBottom = Float.POSITIVE_INFINITY;
        }
        ring(g, mx, my, r);
    }

    private static void ring(GuiGraphics g, int mx, int my, int r) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        for (int y = -r - 2; y <= r + 2; y++) {
            double outer = Math.sqrt(Math.max(0, (r + 2.5) * (r + 2.5) - y * y));
            double inner = Math.sqrt(Math.max(0, (r - 0.5) * (r - 0.5) - y * y));
            int o = (int) Math.round(outer), i = (int) Math.round(inner);
            if (o <= 0) continue;
            int c = 0xFF6B4A2A;
            if (Math.abs(y) >= r) g.fill(mx - o, my + y, mx + o, my + y + 1, c);
            else {
                g.fill(mx - o, my + y, mx - i, my + y + 1, c);
                g.fill(mx + i, my + y, mx + o, my + y + 1, c);
            }
        }
        // cabo
        for (int k = 0; k < 22; k++) {
            int hx = mx + (int) ((r + 2) * 0.707) + k, hy = my + (int) ((r + 2) * 0.707) + k;
            g.fill(hx - 2, hy - 2, hx + 3, hy + 3, 0xFF3A2614);
        }
        g.pose().popPose();
    }
}
