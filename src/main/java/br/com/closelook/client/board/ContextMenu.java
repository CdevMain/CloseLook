package br.com.closelook.client.board;

import br.com.closelook.client.screen.CloseLookUi;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Menu contextual do quadro. Só recebe entradas que o jogador pode de fato executar. */
public final class ContextMenu {
    private static final int ROW_H = 14;
    private static final int PAD = 4;

    private record Entry(Component label, Runnable action) {
    }

    private final List<Entry> entries = new ArrayList<>();
    private int x, y, w, h;

    public ContextMenu add(Component label, Runnable action) {
        entries.add(new Entry(label, action));
        return this;
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /** Posiciona o menu no cursor, mantendo-o dentro da tela. */
    public void open(Font font, int mx, int my, int screenW, int screenH) {
        w = 0;
        for (Entry e : entries) w = Math.max(w, font.width(e.label()));
        w += PAD * 2 + 6;
        h = entries.size() * ROW_H + PAD;
        x = Math.min(mx, screenW - w - 2);
        y = Math.min(my, screenH - h - 2);
    }

    public void render(GuiGraphics g, Font font, int mx, int my) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(x + 2, y + 2, x + w + 2, y + h + 2, CloseLookUi.PAPER_SHADOW);
        g.fill(x, y, x + w, y + h, CloseLookUi.FOLDER_EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, CloseLookUi.PAPER);
        for (int i = 0; i < entries.size(); i++) {
            int ry = y + PAD / 2 + i * ROW_H;
            if (CloseLookUi.inside(mx, my, x, ry, w, ROW_H)) g.fill(x + 1, ry, x + w - 1, ry + ROW_H, CloseLookUi.PAPER_HOVER);
            if (CloseLookUi.inside(mx, my, x, ry, w, ROW_H)) g.fill(x + 1, ry, x + 3, ry + ROW_H, CloseLookUi.ACCENT);
            g.drawString(font, entries.get(i).label(), x + PAD + 3, ry + 3, CloseLookUi.INK, false);
        }
        g.pose().popPose();
    }

    public boolean contains(double mx, double my) {
        return CloseLookUi.inside(mx, my, x, y, w, h);
    }

    /** Executa a entrada sob o cursor; retorna true se alguma foi executada. */
    public boolean click(double mx, double my) {
        if (!contains(mx, my)) return false;
        int i = (int) ((my - y - PAD / 2.0) / ROW_H);
        if (i < 0 || i >= entries.size()) return false;
        entries.get(i).action().run();
        return true;
    }
}
