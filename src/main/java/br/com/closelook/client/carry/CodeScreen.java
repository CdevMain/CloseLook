package br.com.closelook.client.carry;

import br.com.closelook.carry.C2SCaseCode;
import br.com.closelook.carry.CaseBlockEntity;
import br.com.closelook.client.screen.CloseLookButton;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.network.NetworkHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * Segredo de quatro rodinhas, de 0 a 9 em laço. Gira com a roda do mouse, arrastando, clicando em cima ou embaixo, ou
 * pelo teclado; cada número dá um tique. O fecho tenta abrir (ou grava a senha nova).
 */
public class CodeScreen extends Screen {
    private static final int W = 26, H = 64, GAP = 6, STEP = 20;
    private final BlockPos pos;
    private final boolean set;
    private final int[] digit = new int[4];
    /** Quanto falta para a rodinha chegar no número, em números. */
    private final float[] slip = new float[4];
    private int dragging = -1, chosen;
    private double pulled;
    private long last = net.minecraft.Util.getMillis();

    private CodeScreen(BlockPos pos, boolean set) {
        super(Component.translatable(set ? "closelook.case.code.new" : "closelook.case.code.title"));
        this.pos = pos;
        this.set = set;
    }

    public static void open(BlockPos pos, boolean set) {
        Minecraft.getInstance().setScreen(new CodeScreen(pos, set));
    }

    private int left(int i) {
        return width / 2 - (4 * W + 3 * GAP) / 2 + i * (W + GAP);
    }

    private int top() {
        return height / 2 - H / 2 - 8;
    }

    @Override
    protected void init() {
        int y = top() + H + 16;
        if (set) {
            addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.case.code.save"), b -> send(code())).bounds(width / 2 - 82, y, 80, 20).build());
            addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.case.code.remove"), b -> send("")).bounds(width / 2 + 2, y, 80, 20).build());
        } else addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.case.code.latch"), b -> send(code())).bounds(width / 2 - 40, y, 80, 20).build());
    }

    private String code() {
        StringBuilder b = new StringBuilder();
        for (int d : digit) b.append(d);
        return b.toString();
    }

    private void send(String code) {
        NetworkHandler.sendToServer(new C2SCaseCode(pos, set, code));
        if (set) onClose();
    }

    private void turn(int i, int by) {
        digit[i] = Math.floorMod(digit[i] + by, 10);
        slip[i] = net.minecraft.util.Mth.clamp(slip[i] + by, -3, 3);
        chosen = i;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.COMPARATOR_CLICK, 1.7f + digit[i] * 0.02f, 0.35f));
    }

    private int wheel(double mx, double my) {
        for (int i = 0; i < 4; i++) if (CloseLookUi.inside(mx, my, left(i), top(), W, H)) return i;
        return -1;
    }

    @Override
    public void tick() {
        // a maleta abriu, foi levada ou ficou longe
        if (minecraft.level == null || minecraft.player == null || !(minecraft.level.getBlockEntity(pos) instanceof CaseBlockEntity be)
                || !set && be.open() || minecraft.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64) onClose();
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double by) {
        int i = wheel(mx, my);
        if (i < 0) return super.mouseScrolled(mx, my, by);
        turn(i, by > 0 ? 1 : -1);
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = wheel(mx, my);
        if (i < 0) return super.mouseClicked(mx, my, button);
        dragging = chosen = i;
        pulled = 0;
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging < 0) return super.mouseDragged(mx, my, button, dx, dy);
        pulled += dy;
        while (Math.abs(pulled) >= 12) {
            turn(dragging, pulled > 0 ? 1 : -1);
            pulled -= Math.signum(pulled) * 12;
            moved = true;
        }
        return true;
    }

    private boolean moved;

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragging >= 0 && !moved && wheel(mx, my) == dragging) {
            double y = my - top();
            if (y < H / 3.0) turn(dragging, 1);
            else if (y > H * 2 / 3.0) turn(dragging, -1);
        }
        dragging = -1;
        moved = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (c < '0' || c > '9') return super.charTyped(c, mods);
        int i = chosen, by = c - '0' - digit[i];
        if (by != 0) turn(i, by);
        chosen = Math.min(3, i + 1);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        switch (key) {
            case 263 -> chosen = Math.floorMod(chosen - 1, 4);
            case 262 -> chosen = Math.floorMod(chosen + 1, 4);
            case 265 -> turn(chosen, 1);
            case 264 -> turn(chosen, -1);
            case 257, 335 -> send(code());
            default -> {
                return super.keyPressed(key, scan, mods);
            }
        }
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        long now = net.minecraft.Util.getMillis();
        float ease = (float) Math.exp(-(now - last) / 55.0);
        last = now;
        int x0 = left(0) - 12, x1 = left(3) + W + 12, y0 = top() - 12, y1 = top() + H + 12;
        g.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, 0xFF14110F);
        g.fill(x0, y0, x1, y1, 0xFFB9A468);
        g.fill(x0, y0, x1, y0 + 2, 0xFFE2D199);
        g.fill(x0, y1 - 2, x1, y1, 0xFF7E6D3F);
        for (int[] s : new int[][]{{x0 + 4, y0 + 4}, {x1 - 7, y0 + 4}, {x0 + 4, y1 - 7}, {x1 - 7, y1 - 7}}) {
            g.fill(s[0], s[1], s[0] + 3, s[1] + 3, 0xFF6B5C34);
            g.fill(s[0], s[1] + 1, s[0] + 3, s[1] + 2, 0xFF3C331C);
        }
        for (int i = 0; i < 4; i++) {
            int x = left(i), y = top();
            slip[i] *= ease;
            if (Math.abs(slip[i]) < 0.01f) slip[i] = 0;
            g.fill(x - 2, y - 2, x + W + 2, y + H + 2, chosen == i ? 0xFF5A1F1A : 0xFF3C331C);
            // rodinha: clara no meio, escura nas bordas
            for (int row = 0; row < H; row++) {
                double k = Math.sin(Math.PI * (row + 0.5) / H);
                int c = (int) (40 + 190 * k);
                g.fill(x, y + row, x + W, y + row + 1, 0xFF000000 | c << 16 | (int) (c * 0.97) << 8 | (int) (c * 0.9));
            }
            g.enableScissor(x, y, x + W, y + H);
            for (int d = -3; d <= 3; d++) {
                float at = (d + slip[i]) * STEP;
                if (Math.abs(at) > H) continue;
                String t = String.valueOf(Math.floorMod(digit[i] - d, 10));
                var pose = g.pose();
                pose.pushPose();
                pose.translate(x + W / 2f, y + H / 2f + at, 0);
                float flat = (float) Math.max(0.2, Math.cos(at / H * Math.PI * 0.9));
                pose.scale(2, 2 * flat, 1);
                g.drawString(font, t, -font.width(t) / 2, -4, (int) (255 * Math.max(0.25, flat)) << 24 | 0x1E1B1A, false);
                pose.popPose();
            }
            g.disableScissor();
            g.fill(x, y + H / 2 - 11, x + W, y + H / 2 - 10, 0x60B0322A);
            g.fill(x, y + H / 2 + 10, x + W, y + H / 2 + 11, 0x60B0322A);
        }
        g.drawCenteredString(font, title, width / 2, y0 - 14, CloseLookUi.PAPER);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
