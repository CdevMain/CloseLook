package br.com.closelook.client.screen;

import br.com.closelook.investigation.HistoryEntry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Histórico completo da investigação numa tela própria: dias separados, linhas inteiras (sem cortar o texto),
 * rolagem e filtro por pessoa ou ação.
 */
public class HistoryScreen extends Screen {
    private static final int LINE = 10;
    private final Screen parent;
    private final List<HistoryEntry> entries;
    private final String investigation;
    private EditBox filter;
    private String query = "";
    private int scroll;
    private int px, py, pw, ph;
    private List<Row> rows = List.of();

    private record Row(FormattedCharSequence text, int color, boolean header) {
    }

    public HistoryScreen(Screen parent, String investigation, List<HistoryEntry> entries) {
        super(Component.translatable("closelook.screen.history.title"));
        this.parent = parent;
        this.investigation = investigation;
        this.entries = entries;
    }

    @Override
    protected void init() {
        pw = Math.min(width - 20, 460);
        ph = height - 20;
        px = (width - pw) / 2;
        py = 10;
        filter = new EditBox(font, px + 10, py + 22, pw - 20, 16, Component.translatable("closelook.history.filter"));
        filter.setHint(Component.translatable("closelook.history.filter"));
        filter.setValue(query);
        filter.setResponder(s -> {
            query = s;
            scroll = 0;
            layout();
        });
        addRenderableWidget(filter);
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.back"), b -> onClose())
                .bounds(px + pw - 80, py + ph - 26, 70, 20).build());
        layout();
    }

    private void layout() {
        String q = query.trim().toLowerCase(Locale.ROOT);
        SimpleDateFormat day = new SimpleDateFormat("dd/MM/yyyy"), hour = new SimpleDateFormat("HH:mm");
        List<Row> out = new ArrayList<>();
        String lastDay = "";
        int w = pw - 24;
        for (HistoryEntry h : entries) {
            String action = Component.translatable("closelook.history." + h.action(), h.detail()).getString();
            String text = h.actorName() + ": " + action;
            if (!q.isEmpty() && !text.toLowerCase(Locale.ROOT).contains(q)) continue;
            String d = day.format(new Date(h.time()));
            if (!d.equals(lastDay)) {
                out.add(new Row(Component.literal(d).getVisualOrderText(), CloseLookUi.ACCENT, true));
                lastDay = d;
            }
            boolean first = true;
            for (FormattedCharSequence seq : font.split(Component.literal(hour.format(new Date(h.time())) + "  " + text), w)) {
                out.add(new Row(seq, first ? CloseLookUi.PAPER : CloseLookUi.MUTED, false));
                first = false;
            }
        }
        rows = out;
    }

    private int listTop() {
        return py + 44;
    }

    private int listHeight() {
        return ph - 44 - 32;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, CloseLookUi.ellipsize(font, getTitle().getString() + " · " + investigation, pw - 20), px + 10, py + 8,
                CloseLookUi.PAPER, false);
        int top = listTop(), h = listHeight();
        g.enableScissor(px + 6, top, px + pw - 6, top + h);
        int y = top - scroll;
        for (Row r : rows) {
            if (y + LINE >= top && y <= top + h) {
                if (r.header()) g.fill(px + 10, y + LINE - 2, px + pw - 10, y + LINE - 1, 0x40FFFFFF);
                g.drawString(font, r.text(), px + (r.header() ? 10 : 14), y, r.color(), false);
            }
            y += LINE + (r.header() ? 2 : 0);
        }
        g.disableScissor();
        if (rows.isEmpty()) g.drawString(font, Component.translatable("closelook.history.empty"), px + 12, top + 4, CloseLookUi.MUTED, false);
        g.drawString(font, Component.translatable("closelook.history.count", entries.size()), px + 10, py + ph - 20, CloseLookUi.MUTED, false);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        int content = 0;
        for (Row r : rows) content += LINE + (r.header() ? 2 : 0);
        scroll = (int) Math.max(0, Math.min(Math.max(0, content - listHeight()), scroll - delta * 20));
        return true;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
