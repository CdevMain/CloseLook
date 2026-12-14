package br.com.bobeffects.client;

import br.com.bobeffects.Disease;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;

import java.util.List;

/**
 * A linha do tempo da doença: cada efeito é uma barra que se arrasta para começar mais cedo ou mais tarde; a ponta
 * direita encurta. Os campos dizem o mesmo em minutos ou em dias do jogo (um dia são 20 minutos).
 */
final class TimelineScreen extends Screen {
    private static final int W = 420, NAME = 92, BAR = 166, ROW = 15, DAY = Disease.DAY;
    private static final int[] COLORS = {0xFFC05A48, 0xFFCF9440, 0xFF7FA650, 0xFF4F9AA8, 0xFF7C78C0, 0xFFB56A9C};
    private final Screen back;
    private final String name;
    private final List<Disease.Part> parts;
    private final int ends;
    private final Runnable changed;
    /** Em cada linha, se o começo e a duração são mostrados em dias. */
    private final boolean[][] days = new boolean[Disease.MAX_PARTS][2];
    private final EditBox[][] boxes = new EditBox[Disease.MAX_PARTS][2];
    private int x0, y0, h, dragged = -1, axis;
    private boolean edge, writing;
    private double grab;

    /** {@code ends}: em quantos minutos a doença passa sozinha (0: não passa). */
    TimelineScreen(Screen back, String name, List<Disease.Part> parts, int ends, Runnable changed) {
        super(Component.translatable("bobeffects.timeline.title"));
        this.back = back;
        this.name = name;
        this.parts = parts;
        this.ends = ends;
        this.changed = changed;
        for (int i = 0; i < parts.size(); i++) {
            days[i][0] = parts.get(i).start() % DAY == 0;
            days[i][1] = parts.get(i).lasts() % DAY == 0;
        }
        axis = span();
    }

    /** Quantos minutos cabem na régua. */
    private int span() {
        int max = Math.max(ends, DAY * 3);
        for (Disease.Part p : parts) max = Math.max(max, p.start() + Math.max(p.lasts(), DAY));
        return (max + DAY - 1) / DAY * DAY;
    }

    private int bx() {
        return x0 + 8 + NAME + 4;
    }

    private int rowY(int i) {
        return y0 + 48 + i * ROW;
    }

    private int px(double minutes) {
        return bx() + (int) Math.round(Math.max(0, Math.min(1, minutes / axis)) * BAR);
    }

    @Override
    protected void init() {
        h = 48 + Math.max(4, parts.size()) * ROW + 44;
        x0 = (width - W) / 2;
        y0 = Math.max(0, (height - h) / 2);
        int cx = bx() + BAR + 8;
        for (int i = 0; i < parts.size(); i++) for (int k = 0; k < 2; k++) {
            int at = i, what = k, x = cx + k * 72;
            EditBox b = new EditBox(font, x, rowY(i) + 1, 34, 12, Component.translatable(k == 0 ? "bobeffects.timeline.start" : "bobeffects.timeline.lasts"));
            b.setFilter(v -> v.matches("\\d{0,5}"));
            b.setMaxLength(5);
            b.setHint(Component.translatable(k == 0 ? "bobeffects.timeline.begin" : "bobeffects.timeline.end"));
            b.setTooltip(Tooltip.create(Component.translatable(k == 0 ? "bobeffects.timeline.start.tip" : "bobeffects.timeline.lasts.tip")));
            b.setResponder(v -> typed(at, what, v));
            boxes[i][k] = addRenderableWidget(b);
            Button u = Button.builder(Component.translatable(days[i][k] ? "bobeffects.timeline.days" : "bobeffects.timeline.min"), z -> {
                days[at][what] = !days[at][what];
                typed(at, what, boxes[at][what].getValue());
                rebuildWidgets();
            }).bounds(x + 36, rowY(i) + 1, 28, 12).build();
            u.setTooltip(Tooltip.create(Component.translatable("bobeffects.timeline.unit")));
            addRenderableWidget(u);
        }
        show();
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(x0 + W / 2 - 40, y0 + h - 22, 80, 16).build());
    }

    private void typed(int i, int what, String v) {
        if (writing) return;
        int n = v.isEmpty() ? 0 : Integer.parseInt(v) * (days[i][what] ? DAY : 1);
        set(i, what == 0 ? n : parts.get(i).start(), what == 1 ? n : parts.get(i).lasts());
        axis = span();
    }

    private void set(int i, int start, int lasts) {
        Disease.Part now = parts.get(i).time(start, lasts);
        if (now.equals(parts.get(i))) return;
        parts.set(i, now);
        changed.run();
    }

    /** Os campos acompanham a barra; um número que não dá dias inteiros aparece em minutos. */
    private void show() {
        writing = true;
        for (int i = 0; i < parts.size(); i++) for (int k = 0; k < 2; k++) {
            int v = k == 0 ? parts.get(i).start() : parts.get(i).lasts();
            boolean inDays = days[i][k] && v % DAY == 0;
            if (!inDays && days[i][k]) days[i][k] = false;
            boxes[i][k].setValue(v == 0 ? "" : Integer.toString(inDays ? v / DAY : v));
        }
        writing = false;
    }

    private int rowAt(double mx, double my) {
        int i = (int) Math.floor((my - y0 - 48) / ROW);
        return mx < bx() - 2 || mx > bx() + BAR + 3 || i < 0 || i >= parts.size() ? -1 : i;
    }

    private int endOf(Disease.Part p) {
        return p.lasts() == 0 ? axis : p.start() + p.lasts();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = rowAt(mx, my);
        if (i >= 0 && button == 0) {
            setFocused(null);
            Disease.Part p = parts.get(i);
            dragged = i;
            edge = Math.abs(mx - px(endOf(p))) <= 4 && px(endOf(p)) - px(p.start()) > 6;
            double at = (mx - bx()) / BAR * axis;
            // clicar fora da barra leva o começo dela para ali
            grab = !edge && at >= p.start() && at <= endOf(p) ? at - p.start() : 0;
            drag(mx);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    private void drag(double mx) {
        Disease.Part p = parts.get(dragged);
        int step = axis > DAY * 12 ? DAY : axis > DAY * 5 ? 5 : 1;
        int at = (int) Math.round(Math.max(0, Math.min(axis, (mx - bx()) / BAR * axis - (edge ? 0 : grab))) / step) * step;
        if (edge) set(dragged, p.start(), at >= axis ? 0 : Math.max(step, at - p.start()));
        else set(dragged, Math.min(at, axis - step), p.lasts());
        days[dragged][0] = parts.get(dragged).start() % DAY == 0;
        days[dragged][1] = parts.get(dragged).lasts() % DAY == 0;
        show();
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragged < 0) return super.mouseDragged(mx, my, button, dx, dy);
        drag(mx);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragged >= 0) {
            dragged = -1;
            axis = span();
            rebuildWidgets();
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    /** "dia 2" ou "dia 2, 5 min". */
    private static Component moment(int minutes) {
        return minutes % DAY == 0 ? Component.translatable("bobeffects.timeline.day", minutes / DAY + 1) : Component.translatable("bobeffects.timeline.day_min", minutes / DAY + 1, minutes % DAY);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        DiseaseScreen.panel(g, x0, y0, W, h);
        g.drawString(font, name.isBlank() ? title : Component.translatable("bobeffects.timeline.of", name), x0 + 8, y0 + 7, DiseaseScreen.AMBER, false);
        int top = rowY(0), bottom = rowY(Math.max(4, parts.size())), x = bx(), cx = x + BAR + 8;
        g.drawString(font, Component.translatable("bobeffects.timeline.start"), cx, y0 + 34, DiseaseScreen.SOFT, false);
        g.drawString(font, Component.translatable("bobeffects.timeline.lasts"), cx + 72, y0 + 34, DiseaseScreen.SOFT, false);
        g.fill(x, top - 2, x + BAR, bottom, 0xFF1C1817);
        int count = axis / DAY, every = Math.max(1, (int) Math.ceil(count / (BAR / 34.0)));
        for (int d = 0; d <= count; d++) {
            int dx = px(d * DAY);
            if (count <= 40 || d % every == 0) g.fill(dx, top - 2, dx + 1, bottom, d % every == 0 ? 0x50FFFFFF : 0x20FFFFFF);
            if (d % every == 0 && d < count) g.drawString(font, Component.translatable("bobeffects.timeline.day", d + 1), dx + 1, y0 + 34, DiseaseScreen.SOFT, false);
        }
        int hover = dragged >= 0 ? dragged : rowAt(mx, my);
        for (int i = 0; i < parts.size(); i++) {
            Disease.Part p = parts.get(i);
            int y = rowY(i), from = px(p.start()), to = Math.max(from + 3, px(endOf(p))), c = COLORS[i % COLORS.length];
            MobEffect e = p.get();
            String n = e == null ? p.effect().toString() : e.getDisplayName().getString();
            g.drawString(font, font.plainSubstrByWidth(n, NAME), x0 + 8, y + 3, e == null ? 0xFFB05A4A : DiseaseScreen.TEXT, false);
            boolean never = ends > 0 && p.start() >= ends;
            g.fill(from, y + 1, to, y + 12, never ? 0xFF4A4340 : c);
            g.fill(from, y + 1, to, y + 2, 0x50FFFFFF);
            if (i == hover) g.renderOutline(from, y + 1, to - from, 11, 0xFFFFFFFF);
            // até o fim: a barra se desfaz na borda
            if (p.lasts() == 0) for (int k = 0; k < 4; k++) g.fill(to - 8 + k * 2, y + 1, to - 7 + k * 2, y + 12, 0xFF1C1817);
            else g.fill(to - 2, y + 2, to - 1, y + 11, 0x90000000);
        }
        if (ends > 0) {
            int ex = px(ends);
            g.fill(ex - 1, top - 4, ex + 1, bottom, 0xFFE05A4A);
        }
        g.drawString(font, Component.translatable(ends > 0 ? "bobeffects.timeline.help_end" : "bobeffects.timeline.help"), x0 + 8, y0 + h - 34, DiseaseScreen.SOFT, false);
        super.render(g, mx, my, pt);
        if (hover >= 0) {
            Disease.Part p = parts.get(hover);
            Component text = p.lasts() == 0 ? Component.translatable("bobeffects.timeline.row_end", moment(p.start())) : Component.translatable("bobeffects.timeline.row", moment(p.start()), moment(p.start() + p.lasts()));
            g.renderTooltip(font, ends > 0 && p.start() >= ends ? Component.translatable("bobeffects.timeline.never") : text, mx, my);
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
