package br.com.closelook.client.board;

import br.com.closelook.board.BoardRules;
import br.com.closelook.client.screen.CloseLookUi;
import net.minecraft.client.gui.GuiGraphics;

/** Seletor de cor da paleta do quadro (desenhado e clicado pela tela que o contém). */
public final class ColorSwatches {
    private static final int SIZE = 12;
    private static final int GAP = 3;
    private final int x, y;
    private int color;
    private final boolean enabled;

    public ColorSwatches(int x, int y, int color, boolean enabled) {
        this.x = x;
        this.y = y;
        this.color = BoardRules.rgb(color);
        this.enabled = enabled;
    }

    public int color() {
        return color;
    }

    public static int width() {
        return BoardRules.PALETTE.length * (SIZE + GAP) - GAP;
    }

    public void render(GuiGraphics g, int mx, int my) {
        for (int i = 0; i < BoardRules.PALETTE.length; i++) {
            int sx = x + i * (SIZE + GAP);
            int c = BoardRules.PALETTE[i];
            boolean sel = c == color;
            boolean hover = enabled && CloseLookUi.inside(mx, my, sx, y, SIZE, SIZE);
            g.fill(sx - 1, y - 1, sx + SIZE + 1, y + SIZE + 1, sel ? 0xFFFFFFFF : hover ? CloseLookUi.LABEL : CloseLookUi.FOLDER_EDGE);
            g.fill(sx, y, sx + SIZE, y + SIZE, 0xFF000000 | c);
        }
    }

    public boolean click(double mx, double my) {
        if (!enabled) return false;
        for (int i = 0; i < BoardRules.PALETTE.length; i++) {
            int sx = x + i * (SIZE + GAP);
            if (CloseLookUi.inside(mx, my, sx, y, SIZE, SIZE)) {
                color = BoardRules.PALETTE[i];
                return true;
            }
        }
        return false;
    }
}
