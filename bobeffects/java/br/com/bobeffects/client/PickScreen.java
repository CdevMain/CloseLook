package br.com.bobeffects.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Escolher um nome numa lista comprida, com busca. */
final class PickScreen extends Screen {
    record Choice(String id, Component label) {
    }

    private static final int ROW = 13;
    private final Screen back;
    private final List<Choice> all;
    private final Consumer<String> picked;
    private EditBox search;
    private String text = "";
    private int scroll, px, py, pw, ph;

    PickScreen(Screen back, Component title, List<Choice> all, Consumer<String> picked) {
        super(title);
        this.back = back;
        this.all = all;
        this.picked = picked;
    }

    @Override
    protected void init() {
        pw = Math.min(width - 20, 240);
        ph = Math.min(height - 20, 220);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        search = new EditBox(font, px + 8, py + 20, pw - 16, 16, title);
        search.setValue(text);
        search.setHint(Component.translatable("bobeffects.disease.search"));
        search.setResponder(v -> {
            text = v;
            scroll = 0;
        });
        addRenderableWidget(search);
        setInitialFocus(search);
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose()).bounds(px + pw / 2 - 40, py + ph - 22, 80, 18).build());
    }

    private List<Choice> found() {
        String q = text.toLowerCase(Locale.ROOT).trim();
        return all.stream().filter(c -> c.id.contains(q) || c.label.getString().toLowerCase(Locale.ROOT).contains(q)).toList();
    }

    private int rows() {
        return (ph - 66) / ROW;
    }

    private int at(double mx, double my) {
        int top = py + 40;
        if (mx < px + 8 || mx >= px + pw - 8 || my < top || my >= top + rows() * ROW) return -1;
        int i = scroll + (int) ((my - top) / ROW);
        return i < found().size() ? i : -1;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = at(mx, my);
        if (i >= 0) {
            String id = found().get(i).id;
            minecraft.setScreen(back);
            picked.accept(id);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        scroll = Math.max(0, Math.min(Math.max(0, found().size() - rows()), scroll - (int) Math.signum(delta) * 3));
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        DiseaseScreen.panel(g, px, py, pw, ph);
        g.drawString(font, title, px + 8, py + 7, DiseaseScreen.AMBER, false);
        List<Choice> list = found();
        int hover = at(mx, my);
        for (int r = 0; r < rows() && scroll + r < list.size(); r++) {
            Choice c = list.get(scroll + r);
            int y = py + 40 + r * ROW;
            if (scroll + r == hover) g.fill(px + 8, y, px + pw - 8, y + ROW, 0x40FFFFFF);
            g.drawString(font, font.plainSubstrByWidth(c.label.getString(), pw - 24), px + 12, y + 3, DiseaseScreen.TEXT, false);
        }
        if (list.isEmpty()) g.drawString(font, Component.translatable("bobeffects.disease.nothing"), px + 12, py + 43, DiseaseScreen.SOFT, false);
        super.render(g, mx, my, pt);
        if (hover >= 0) g.renderTooltip(font, Component.literal(list.get(hover).id), mx, my);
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
