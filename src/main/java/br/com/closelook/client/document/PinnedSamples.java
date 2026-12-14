package br.com.closelook.client.document;

import br.com.closelook.client.lab.SampleArt;
import br.com.closelook.client.screen.CloseLookUi;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * Até três amostras presas a um papel, em leque: a escolhida fica por cima. Clicar numa de trás (ou nas setas) traz ela
 * para a frente; clicar na da frente solta.
 */
final class PinnedSamples {
    private static final float TILT = -20, FAN = 13;
    private int front;
    private float cx, cy, k = 1;

    /** A i-ésima a partir da frente: desvio (na escala da página) e inclinação. */
    private static float[] place(int back) {
        return new float[]{-back * 5f, -back * 15f, TILT + back * FAN};
    }

    void render(GuiGraphics g, Font font, List<CompoundTag> all, int[] page, int mx, int my, boolean canDetach) {
        int n = all.size();
        if (n == 0) return;
        if (front >= n) front = 0;
        k = page[2] / 192f;
        cx = page[0] + page[2] * 0.93f;
        cy = page[1] + page[3] * 0.83f;
        int hover = at(mx, my, n);
        for (int back = n - 1; back >= 0; back--) {
            int i = (front + back) % n;
            ItemStack s = ItemStack.of(all.get(i));
            if (s.isEmpty()) continue;
            float[] p = place(back);
            g.pose().pushPose();
            g.pose().translate(cx + p[0] * k, cy + p[1] * k, 120 - back * 10);
            g.pose().mulPose(Axis.ZP.rotationDegrees(p[2]));
            g.pose().scale(k, k, 1);
            SampleArt.draw(g, font, s);
            if (back == hover && (back > 0 || canDetach)) g.renderOutline(-SampleArt.W / 2 - 1, -SampleArt.H / 2 - 1, SampleArt.W + 2, SampleArt.H + 2, 0xFFE8C66A);
            g.pose().popPose();
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        if (n > 1) {
            String t = front + 1 + "/" + n;
            int[] b = selector();
            g.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], 0xE01B1613);
            g.renderOutline(b[0], b[1], b[2], b[3], 0xFF5A4A3C);
            g.drawString(font, "\u25C0", b[0] + 3, b[1] + 2, mx < b[0] + 14 && CloseLookUi.inside(mx, my, b[0], b[1], b[2], b[3]) ? 0xFFFFFFFF : 0xFFB8A890, false);
            g.drawString(font, "\u25B6", b[0] + b[2] - 9, b[1] + 2, mx >= b[0] + b[2] - 14 && CloseLookUi.inside(mx, my, b[0], b[1], b[2], b[3]) ? 0xFFFFFFFF : 0xFFB8A890, false);
            g.drawString(font, t, b[0] + (b[2] - font.width(t)) / 2, b[1] + 2, 0xFFFFF3D6, false);
        }
        if (hover >= 0 && (hover > 0 || canDetach))
            g.renderTooltip(font, Component.translatable(hover == 0 ? "closelook.sample.click_detach" : "closelook.sample.click_front"), mx, my);
        g.pose().popPose();
    }

    private int[] selector() {
        return new int[]{(int) cx - 24, (int) (cy + 30 * k), 48, 12};
    }

    /** Qual amostra (0 = a da frente) está neste ponto; -1 nenhuma. */
    private int at(double mx, double my, int n) {
        for (int back = 0; back < n; back++) {
            float[] p = place(back);
            double dx = (mx - cx - p[0] * k) / k, dy = (my - cy - p[1] * k) / k, a = Math.toRadians(-p[2]);
            double x = dx * Math.cos(a) - dy * Math.sin(a), y = dx * Math.sin(a) + dy * Math.cos(a);
            if (Math.abs(x) <= SampleArt.W / 2.0 && Math.abs(y) <= SampleArt.H / 2.0) return back;
        }
        return -1;
    }

    boolean click(double mx, double my, int n, boolean canDetach, IntConsumer detach) {
        if (n == 0) return false;
        if (n > 1) {
            int[] b = selector();
            if (CloseLookUi.inside(mx, my, b[0], b[1], b[2], b[3])) {
                front = Math.floorMod(front + (mx < b[0] + b[2] / 2.0 ? -1 : 1), n);
                return true;
            }
        }
        int hit = at(mx, my, n);
        if (hit < 0) return false;
        if (hit > 0) front = (front + hit) % n;
        else if (canDetach) detach.accept(front);
        return true;
    }
}
