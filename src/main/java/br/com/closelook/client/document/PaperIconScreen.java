package br.com.closelook.client.document;

import br.com.closelook.client.screen.CloseLookButton;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.document.PaperIcon;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SPaperIcon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;

/** Desenho do ícone, 16×16 e 16 cores: esquerdo pinta, direito apaga, do meio pega a cor. Ctrl+Z desfaz. */
public class PaperIconScreen extends Screen {
    private static final int N = PaperIcon.SIZE;
    private final InteractionHand hand;
    private final byte[] px = new byte[PaperIcon.LENGTH];
    private final java.util.ArrayDeque<byte[]> undo = new java.util.ArrayDeque<>();
    private int color = 1, cell, gx, gy, sw, painting = -1;
    private Button save;
    private boolean fill;

    private PaperIconScreen(InteractionHand hand, byte[] now) {
        super(Component.translatable("closelook.icon.title"));
        this.hand = hand;
        if (now.length == px.length) System.arraycopy(now, 0, px, 0, px.length);
    }

    public static void open(InteractionHand hand, byte[] now) {
        Minecraft.getInstance().setScreen(new PaperIconScreen(hand, now));
    }

    @Override
    protected void init() {
        cell = Math.max(5, Math.min(13, (height - 76) / N));
        sw = cell * N / 8 - 2;
        gx = width / 2 - cell * N / 2 - 24;
        gy = 34;
        int x = width / 2 - 154, y = gy + cell * N + 8;
        addRenderableWidget(CloseLookButton.builder(Component.translatable(fill ? "closelook.icon.fill" : "closelook.icon.brush"), b -> {
            fill = !fill;
            rebuildWidgets();
        }).bounds(x, y, 74, 20).build());
        addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.stamp.clear"), b -> {
            remember();
            java.util.Arrays.fill(px, (byte) 0);
        }).bounds(x + 78, y, 74, 20).build());
        save = addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.button.save"), b -> {
            NetworkHandler.sendToServer(new C2SPaperIcon(hand, px.clone()));
            onClose();
        }).bounds(x + 156, y, 74, 20).build());
        addRenderableWidget(CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose()).bounds(x + 234, y, 74, 20).build());
    }

    private void remember() {
        undo.push(px.clone());
        if (undo.size() > 50) undo.removeLast();
    }

    private int index(double mx, double my) {
        int x = (int) Math.floor((mx - gx) / cell), y = (int) Math.floor((my - gy) / cell);
        return x < 0 || y < 0 || x >= N || y >= N ? -1 : y * N + x;
    }

    private int[] swatch(int i) {
        return new int[]{gx + cell * N + 12 + (i - 1) % 2 * (sw + 2), gy + (i - 1) / 2 * (sw + 2)};
    }

    private void flood(int at, byte to) {
        byte from = px[at];
        if (from == to) return;
        var todo = new java.util.ArrayDeque<Integer>();
        todo.push(at);
        while (!todo.isEmpty()) {
            int i = todo.pop();
            if (px[i] != from) continue;
            px[i] = to;
            if (i % N > 0) todo.push(i - 1);
            if (i % N < N - 1) todo.push(i + 1);
            if (i >= N) todo.push(i - N);
            if (i < px.length - N) todo.push(i + N);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        for (int i = 1; i < PaperIcon.COLORS.length; i++) {
            int[] s = swatch(i);
            if (CloseLookUi.inside(mx, my, s[0], s[1], sw, sw)) {
                color = i;
                return true;
            }
        }
        int at = index(mx, my);
        if (at < 0) return false;
        if (button == 2) {
            if (px[at] != 0) color = px[at];
            return true;
        }
        remember();
        byte to = (byte) (button == 1 ? 0 : color);
        if (fill) flood(at, to);
        else px[at] = (byte) (painting = to);
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (painting < 0) return super.mouseDragged(mx, my, button, dx, dy);
        // o mouse pode pular quadradinhos entre um quadro e outro: preenche o caminho
        int n = (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)) / cell * 2) + 1;
        for (int k = 0; k <= n; k++) {
            int at = index(mx - dx * k / n, my - dy * k / n);
            if (at >= 0) px[at] = (byte) painting;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        painting = -1;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 90 && hasControlDown()) {
            if (!undo.isEmpty()) System.arraycopy(undo.pop(), 0, px, 0, px.length);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        g.drawCenteredString(font, title, width / 2, 8, CloseLookUi.PAPER);
        g.drawCenteredString(font, Component.translatable("closelook.icon.hint"), width / 2, 20, CloseLookUi.MUTED);
        g.fill(gx - 2, gy - 2, gx + cell * N + 2, gy + cell * N + 2, 0xFF5A4A3A);
        for (int i = 0; i < px.length; i++) {
            int x = gx + i % N * cell, y = gy + i / N * cell;
            g.fill(x, y, x + cell, y + cell, px[i] != 0 ? 0xFF000000 | PaperIcon.COLORS[px[i]] : (i % N + i / N) % 2 == 0 ? 0xFFE6E0D2 : 0xFFF3EEE2);
        }
        int hover = index(mx, my);
        if (hover >= 0) g.renderOutline(gx + hover % N * cell, gy + hover / N * cell, cell, cell, 0xFFFFFFFF);
        for (int i = 1; i < PaperIcon.COLORS.length; i++) {
            int[] s = swatch(i);
            g.fill(s[0], s[1], s[0] + sw, s[1] + sw, 0xFF000000 | PaperIcon.COLORS[i]);
            g.renderOutline(s[0], s[1], sw, sw, i == color ? 0xFFFFE08A : 0xFF3A302A);
            if (i == color) g.renderOutline(s[0] + 1, s[1] + 1, sw - 2, sw - 2, 0xFF1B1613);
        }
        save.active = PaperIcon.valid(px);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
