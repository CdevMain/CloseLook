package br.com.closelook.client.lab;

import br.com.closelook.item.SampleItem;
import br.com.closelook.lab.SlideItem;
import br.com.closelook.lab.StripTest;
import br.com.closelook.lab.TestStripItem;
import br.com.closelook.lab.Virus;
import br.com.closelook.world.Liquids;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

/** A amostra presa ao papel, desenhada em volta da origem (medidas da página de 192): saquinho com cotonete ou lâmina. */
public final class SampleArt {
    public static final int W = 84, H = 30;

    private SampleArt() {
    }

    public static void draw(GuiGraphics g, Font font, ItemStack s) {
        if (s.getItem() instanceof TestStripItem) {
            strip(g, s);
            return;
        }
        if (br.com.closelook.money.Money.is(s)) {
            // dinheiro ou cheque, com um clipe
            g.pose().pushPose();
            g.pose().scale(2.6f, 2.6f, 1);
            g.renderItem(s, -8, -8);
            br.com.closelook.client.money.MoneyClient.marks(g, s, -8, -8);
            g.pose().popPose();
            g.pose().pushPose();
            g.pose().translate(0, 0, 160);
            g.renderOutline(-3, -18, 6, 16, 0xFF8C949C);
            g.renderOutline(-1, -15, 3, 10, 0xFFB8C0C8);
            g.pose().popPose();
            return;
        }
        int x = -W / 2, y = -H / 2;
        g.fill(x + 2, y + 3, x + W + 2, y + H + 3, 0x50000000);
        boolean slide = s.getItem() instanceof SlideItem;
        SampleItem.Data d = slide ? SlideItem.sample(s) : SampleItem.read(s);
        if (slide) glass(g, x, y, d, SlideItem.virus(s));
        else bag(g, x, y, d);
        // etiqueta com o código
        int lx = slide ? x + 3 : x + 5, lw = slide ? 30 : 46;
        g.fill(lx, y + H - 13, lx + lw, y + H - 3, 0xFFF4EFE0);
        g.fill(lx, y + H - 13, lx + lw, y + H - 12, 0xFFB0322A);
        String code = d == null ? "?" : d.code();
        float k = Math.min(0.8f, (lw - 3) / (float) font.width(code));
        g.pose().pushPose();
        g.pose().translate(lx + lw / 2f, y + H - 7.2f, 1);
        g.pose().scale(k, k, 1);
        g.drawString(font, code, -font.width(code) / 2, -4, 0xFF2A2622, false);
        g.pose().popPose();
    }

    /** Tira de teste usada: papel com os três quadradinhos nas cores em que ficaram. */
    private static void strip(GuiGraphics g, ItemStack s) {
        int x = -W / 2, y = -10, h = 20;
        g.fill(x + 2, y + 3, x + W + 2, y + h + 3, 0x50000000);
        g.fill(x, y, x + W, y + h, 0xFFEEE8D6);
        g.renderOutline(x, y, W, h, 0xFFA89E84);
        for (int i = 0; i < StripTest.Kind.values().length; i++) {
            int px = x + 6 + i * 20;
            g.fill(px, y + 4, px + 14, y + h - 4, 0xFF000000 | TestStripItem.padColor(s, i));
            g.renderOutline(px, y + 4, 14, h - 8, 0x50000000);
        }
    }

    /** Saquinho de provas com fecho: por dentro, o tubinho (líquido), as migalhas (comida) ou o cotonete (digital e DNA). */
    private static void bag(GuiGraphics g, int x, int y, SampleItem.Data d) {
        g.fill(x, y, x + W, y + H, 0xD8E4ECEC);
        g.fill(x + 1, y + 1, x + W - 1, y + 2, 0xFFF8FCFC);
        g.fill(x + 1, y + H - 2, x + W - 1, y + H - 1, 0xFFB4C4C8);
        g.renderOutline(x, y, W, H, 0xFF7F9398);
        // fecho e faixa de provas
        g.fill(x + W - 9, y + 1, x + W - 7, y + H - 1, 0xFFD6503F);
        g.fill(x + W - 7, y + 1, x + W - 6, y + H - 1, 0xFF9A3228);
        for (int i = 0; i < 5; i++) g.fill(x + W - 5, y + 3 + i * 5, x + W - 2, y + 5 + i * 5, 0xFFE8B93C);
        int rgb = d != null && d.blood() ? LabBenchRenderer.BLOOD : d == null || d.liquids().isEmpty() ? 0xC98A86 : Liquids.PALETTE[Liquids.colorCode(d.liquids().get(0).key())[0]];
        int main = 0xFF000000 | rgb, lit = 0xFF000000 | PixelCanvas.mix(rgb, 0xFFFFFF, 0.45f), low = 0xFF000000 | PixelCanvas.mix(rgb, 0x201408, 0.35f);
        if (d == null || d.liquids().isEmpty()) {
            g.fill(x + 12, y + 8, x + 64, y + 10, 0xFFE9DDBE);
            g.fill(x + 12, y + 10, x + 64, y + 11, 0xFFB9AA84);
            g.fill(x + 6, y + 6, x + 15, y + 12, 0xFFFFFFFF);
            g.fill(x + 6, y + 8, x + 10, y + 11, main);
        } else if (d.source().solid()) {
            int[][] crumbs = {{8, 8, 9, 6}, {19, 6, 7, 8}, {28, 9, 10, 5}, {41, 7, 6, 6}, {50, 9, 8, 5}, {61, 7, 5, 5}};
            for (int[] c : crumbs) {
                g.fill(x + c[0], y + c[1], x + c[0] + c[2], y + c[1] + c[3], main);
                g.fill(x + c[0], y + c[1], x + c[0] + c[2] - 1, y + c[1] + 1, lit);
                g.fill(x + c[0] + 1, y + c[1] + c[3] - 1, x + c[0] + c[2], y + c[1] + c[3], low);
            }
        } else {
            g.fill(x + 8, y + 5, x + 62, y + 14, 0xFFC4D6DC);
            g.fill(x + 9, y + 6, x + 61, y + 13, 0xFFF2F8FA);
            g.fill(x + 9, y + 8, x + 44, y + 13, main);
            g.fill(x + 9, y + 8, x + 44, y + 9, lit);
            g.fill(x + 9, y + 12, x + 44, y + 13, low);
            g.fill(x + 62, y + 4, x + 69, y + 15, 0xFF3C4650);
            g.fill(x + 63, y + 5, x + 65, y + 14, 0xFF66727E);
        }
        g.fill(x + 3, y + 3, x + 30, y + 4, 0x90FFFFFF);
        g.fill(x + 3, y + 3, x + 4, y + 13, 0x90FFFFFF);
    }

    private static void glass(GuiGraphics g, int x, int y, SampleItem.Data d, Virus v) {
        g.fill(x, y, x + W, y + H, 0xD8D3E8EC);
        g.renderOutline(x, y, W, H, 0xFF8CB0B8);
        g.fill(x, y, x + 36, y + H, 0x60FFFFFF);
        // lamínula com a mancha nas cores do que está nela
        int px = x + 44, py = y + 5;
        g.fill(px, py, px + 32, py + 20, 0x80FFFFFF);
        g.renderOutline(px, py, 32, 20, 0xA07F9EA5);
        int[] code = v != null ? v.code() : d != null && !d.liquids().isEmpty() ? Liquids.colorCode(d.liquids().get(0).key()) : null;
        for (int i = 0; i < 6; i++) {
            int c = v == null && d != null && d.blood() ? i % 2 == 0 ? LabBenchRenderer.BLOOD : 0xB83028 : code == null ? 0xC98A86 : Liquids.PALETTE[code[i]];
            int bx = px + 5 + i % 3 * 8, by = py + 4 + i / 3 * 7;
            g.fill(bx, by, bx + 6, by + 5, 0xC0000000 | c);
        }
        g.fill(x + 2, y + 2, x + W - 2, y + 3, 0xA0FFFFFF);
    }
}
