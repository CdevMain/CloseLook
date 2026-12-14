package br.com.bobeffects.client;

import br.com.bobeffects.Disease;
import br.com.bobeffects.Diseases;
import br.com.bobeffects.Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Criar e editar doenças: à esquerda a lista, no meio o desenho, à direita o que ela faz. */
public final class DiseaseScreen extends Screen {
    static final int AMBER = 0xFFE8B860, TEXT = 0xFFECE6DA, SOFT = 0xFF9A9288;
    private static final int W = 420, H = 232, LIST = 100, N = Disease.SIZE, CELL = 7;
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};
    /** Quantos efeitos aparecem de uma vez; o resto, com a roda do mouse. */
    private static final int ROWS = 6;
    private int x0, y0, slot, color = 5, painting = -1, scroll;
    private String name = "", minutes = "10";
    private byte[] icon = new byte[N * N];
    private final List<Disease.Part> parts = new ArrayList<>();
    private boolean progressive, dirty;
    private Disease.Span span = Disease.Span.TEMPORARY;
    private Disease.Sound sound = Disease.Sound.NORMAL;
    private ItemStack cure = ItemStack.EMPTY;
    private Button save;

    private DiseaseScreen() {
        super(Component.translatable("bobeffects.disease.title"));
        for (int i = Disease.SLOTS - 1; i >= 0; i--) if (Diseases.get(i) != null) slot = i;
        load(slot);
    }

    /** A lista mudou no servidor; {@code open}: veio do comando ou do painel. */
    public static void changed(boolean open) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof DiseaseScreen s) {
            if (!s.dirty) s.load(s.slot);
            s.rebuildWidgets();
        } else if (open) mc.setScreen(new DiseaseScreen());
    }

    private void load(int i) {
        slot = i;
        scroll = 0;
        Disease d = Diseases.get(i) == null ? Disease.blank() : Diseases.get(i);
        name = d.name();
        icon = d.icon().clone();
        parts.clear();
        parts.addAll(d.parts());
        progressive = d.progressive();
        span = d.span();
        minutes = Integer.toString(d.minutes());
        sound = d.sound();
        cure = d.cure();
        dirty = false;
    }

    private int number() {
        try {
            return Math.max(1, Math.min(Disease.MAX_MINUTES, Integer.parseInt(minutes.trim())));
        } catch (NumberFormatException e) {
            return 10;
        }
    }

    private static void send(Network.Op op, int slot, CompoundTag t, String who) {
        Network.CHANNEL.sendToServer(new Network.Request(op, slot, t, who));
    }

    private Button button(Component label, int x, int y, int w, String tip, Runnable run) {
        Button b = Button.builder(label, z -> run.run()).bounds(x, y, w, 16).build();
        if (tip != null) b.setTooltip(Tooltip.create(Component.translatable(tip)));
        return addRenderableWidget(b);
    }

    private Button change(Component label, int x, int y, int w, String tip, Runnable run) {
        return button(label, x, y, w, tip, () -> {
            run.run();
            dirty = true;
            rebuildWidgets();
        });
    }

    private static <E extends Enum<E>> Component label(String what, E e) {
        return Component.translatable("bobeffects.disease." + what + "." + e.name().toLowerCase(Locale.ROOT));
    }

    private int rx() {
        return x0 + LIST + 8 + N * CELL + 10;
    }

    private int rw() {
        return x0 + W - 8 - rx();
    }

    private int partY(int i) {
        return y0 + 56 + (i - scroll) * 13;
    }

    /** Quantos efeitos têm hora marcada, para o botão da linha do tempo. */
    private void timeline() {
        minecraft.setScreen(new TimelineScreen(this, name, parts, span == Disease.Span.TEMPORARY ? number() : 0, () -> dirty = true));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        int to = Math.max(0, Math.min(parts.size() - ROWS, scroll - (int) Math.signum(delta)));
        if (mx < rx() || my < y0 + 40 || my > y0 + 134 || to == scroll) return super.mouseScrolled(mx, my, delta);
        scroll = to;
        rebuildWidgets();
        return true;
    }

    @Override
    protected void init() {
        x0 = (width - W) / 2;
        y0 = (height - H) / 2;
        int mx = x0 + LIST + 8, rx = rx(), rw = rw();
        EditBox box = new EditBox(font, mx, y0 + 20, N * CELL, 16, Component.translatable("bobeffects.disease.name"));
        box.setMaxLength(32);
        box.setValue(name);
        box.setHint(Component.translatable("bobeffects.disease.name"));
        box.setResponder(v -> {
            dirty |= !v.equals(name);
            name = v;
        });
        addRenderableWidget(box);

        Button add = button(Component.translatable("bobeffects.disease.add"), rx, y0 + 20, 62, null, this::pickEffect);
        button(Component.translatable("bobeffects.timeline.button"), rx + 66, y0 + 20, rw - 66, "bobeffects.timeline.tip", this::timeline).active = !parts.isEmpty();
        scroll = Math.max(0, Math.min(scroll, parts.size() - ROWS));
        add.active = parts.size() < Disease.MAX_PARTS;
        for (int i = scroll; i < Math.min(parts.size(), scroll + ROWS); i++) {
            Disease.Part p = parts.get(i);
            int at = i, y = partY(i) - 2;
            Button lv = Button.builder(Component.literal(ROMAN[p.level()]), b -> {
                parts.set(at, p.level((p.level() + 1) % 5));
                dirty = true;
                rebuildWidgets();
            }).bounds(rx + rw - 42, y, 24, 12).build();
            lv.setTooltip(Tooltip.create(Component.translatable("bobeffects.disease.level")));
            addRenderableWidget(lv);
            Button when = Button.builder(p.when().brief(), b -> pickWhen(at)).bounds(rx + rw - 88, y, 44, 12).build();
            when.setTooltip(Tooltip.create(Component.translatable("bobeffects.disease.when", p.when().label())));
            addRenderableWidget(when);
            addRenderableWidget(Button.builder(Component.literal("✕"), b -> {
                parts.remove(at);
                dirty = true;
                rebuildWidgets();
            }).bounds(rx + rw - 16, y, 14, 12).build());
        }

        int y = y0 + 136, half = (rw - 4) / 2;
        change(label("span", span), rx, y, half, "bobeffects.disease.span.tip", () -> span = Disease.Span.values()[(span.ordinal() + 1) % 3]);
        EditBox min = new EditBox(font, rx + half + 4, y, 44, 16, Component.translatable("bobeffects.disease.minutes"));
        min.setFilter(v -> v.matches("\\d{0,6}"));
        min.setValue(minutes);
        min.setEditable(span == Disease.Span.TEMPORARY || progressive);
        min.setTooltip(Tooltip.create(Component.translatable(span == Disease.Span.TEMPORARY ? "bobeffects.disease.minutes.tip" : "bobeffects.disease.minutes.tip_peak")));
        min.setResponder(v -> {
            dirty |= !v.equals(minutes);
            minutes = v;
        });
        addRenderableWidget(min);
        change(Component.translatable(progressive ? "bobeffects.disease.progressive" : "bobeffects.disease.constant"), rx, y + 19, half, "bobeffects.disease.progressive.tip", () -> progressive = !progressive);
        change(label("sound", sound), rx + half + 4, y + 19, half, "bobeffects.disease.sound.tip", () -> sound = Disease.Sound.values()[(sound.ordinal() + 1) % 3]);
        change(Component.translatable("bobeffects.disease.cure.hand"), rx + rw - 76, y + 38, 58, "bobeffects.disease.cure.tip", () -> {
            ItemStack held = minecraft.player.getMainHandItem();
            if (!held.isEmpty()) cure = held.copyWithCount(1);
        }).active = span != Disease.Span.INCURABLE;
        change(Component.literal("✕"), rx + rw - 16, y + 38, 16, null, () -> cure = ItemStack.EMPTY).active = !cure.isEmpty();

        int by = y0 + H - 22;
        boolean exists = Diseases.get(slot) != null;
        save = button(Component.translatable("bobeffects.disease.save"), mx, by, 56, null, () -> {
            Disease d = new Disease(name, icon, parts, progressive, span, number(), sound, span == Disease.Span.INCURABLE ? ItemStack.EMPTY : cure);
            dirty = false;
            send(Network.Op.SAVE, slot, d.save(), "");
        });
        button(Component.translatable("bobeffects.disease.delete"), mx + 60, by, 52, null, () -> minecraft.setScreen(new ConfirmScreen(ok -> {
            minecraft.setScreen(this);
            if (!ok) return;
            dirty = false;
            send(Network.Op.DELETE, slot, new CompoundTag(), "");
        }, Component.translatable("bobeffects.disease.delete.ask", name), Component.translatable("bobeffects.disease.delete.note")))).active = exists;
        button(Component.translatable("bobeffects.disease.give"), rx, by, half, "bobeffects.disease.give.tip", () -> pickPlayer(Network.Op.GIVE)).active = exists && !dirty;
        button(Component.translatable("bobeffects.disease.cure"), rx + half + 4, by, half, "bobeffects.disease.cure.admin", () -> pickPlayer(Network.Op.CURE)).active = exists;
    }

    private void pickWhen(int at) {
        List<PickScreen.Choice> all = new ArrayList<>();
        for (br.com.bobeffects.When w : br.com.bobeffects.When.values()) all.add(new PickScreen.Choice(w.name(), w.label()));
        Disease.Part p = parts.get(at);
        minecraft.setScreen(new PickScreen(this, Component.translatable("bobeffects.disease.when.title"), all, id -> {
            parts.set(at, p.when(br.com.bobeffects.When.valueOf(id)));
            dirty = true;
            rebuildWidgets();
        }));
    }

    private void pickEffect() {
        List<PickScreen.Choice> all = new ArrayList<>();
        for (MobEffect e : ForgeRegistries.MOB_EFFECTS) {
            ResourceLocation id = ForgeRegistries.MOB_EFFECTS.getKey(e);
            if (Disease.allowed(e) && parts.stream().noneMatch(p -> p.effect().equals(id) && p.when() == br.com.bobeffects.When.ALWAYS && p.start() == 0)) all.add(new PickScreen.Choice(id.toString(), e.getDisplayName()));
        }
        all.sort(Comparator.comparing(c -> c.label().getString()));
        minecraft.setScreen(new PickScreen(this, Component.translatable("bobeffects.disease.add"), all, id -> {
            parts.add(new Disease.Part(new ResourceLocation(id), 0));
            scroll = parts.size();
            dirty = true;
            rebuildWidgets();
        }));
    }

    private void pickPlayer(Network.Op op) {
        List<PickScreen.Choice> all = new ArrayList<>();
        for (var p : minecraft.getConnection().getOnlinePlayers()) all.add(new PickScreen.Choice(p.getProfile().getName(), Component.literal(p.getProfile().getName())));
        minecraft.setScreen(new PickScreen(this, Component.translatable(op == Network.Op.GIVE ? "bobeffects.disease.give" : "bobeffects.disease.cure"), all,
                who -> send(op, slot, new CompoundTag(), who)));
    }

    // ------------------------------------------------------------------ desenho

    private int pixel(double mx, double my) {
        int x = (int) Math.floor((mx - x0 - LIST - 8) / CELL), y = (int) Math.floor((my - y0 - 42) / CELL);
        return x < 0 || y < 0 || x >= N || y >= N ? -1 : y * N + x;
    }

    private int swatch(double mx, double my) {
        int x = (int) Math.floor((mx - x0 - LIST - 8) / 14), y = (int) Math.floor((my - y0 - 42 - N * CELL - 4) / 14);
        return x < 0 || y < 0 || x >= 8 || y >= 2 ? -1 : y * 8 + x + 1;
    }

    private int row(double mx, double my) {
        int i = (int) Math.floor((my - y0 - 20) / 13);
        return mx < x0 + 6 || mx >= x0 + LIST || i < 0 || i >= Disease.SLOTS ? -1 : i;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        int i = row(mx, my);
        if (i >= 0 && i != slot) {
            if (dirty) minecraft.setScreen(new ConfirmScreen(ok -> {
                minecraft.setScreen(this);
                if (!ok) return;
                load(i);
                rebuildWidgets();
            }, Component.translatable("bobeffects.disease.leave"), Component.translatable("bobeffects.disease.leave.note")));
            else {
                load(i);
                rebuildWidgets();
            }
            return true;
        }
        int s = swatch(mx, my);
        if (s > 0) {
            color = s;
            return true;
        }
        int p = pixel(mx, my);
        if (p < 0) return false;
        if (button == 2) {
            if (icon[p] != 0) color = icon[p];
            return true;
        }
        painting = button == 1 ? 0 : color;
        icon[p] = (byte) painting;
        dirty = true;
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (painting < 0) return super.mouseDragged(mx, my, button, dx, dy);
        int n = (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)) / CELL * 2) + 1;
        for (int k = 0; k <= n; k++) {
            int p = pixel(mx - dx * k / n, my - dy * k / n);
            if (p >= 0) icon[p] = (byte) painting;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        painting = -1;
        return super.mouseReleased(mx, my, button);
    }

    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF0E0C0B);
        g.fill(x, y, x + w, y + h, 0xF22A2523);
        g.fill(x, y, x + w, y + 1, 0xFF5E544C);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF1A1615);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        panel(g, x0, y0, W, H);
        g.drawString(font, title, x0 + 8, y0 + 7, AMBER, false);
        int hover = row(mx, my);
        for (int i = 0; i < Disease.SLOTS; i++) {
            int y = y0 + 20 + i * 13;
            Disease d = Diseases.get(i);
            if (i == slot) g.fill(x0 + 6, y, x0 + LIST, y + 12, 0x60E8B860);
            else if (i == hover) g.fill(x0 + 6, y, x0 + LIST, y + 12, 0x30FFFFFF);
            if (d != null) DiseaseIcon.draw(g, d.icon(), x0 + 8, y + 1, 10, 255);
            g.drawString(font, d == null ? Component.translatable("bobeffects.disease.empty", i + 1).getString() : font.plainSubstrByWidth(d.name(), LIST - 24), x0 + 21, y + 2, d == null ? SOFT : TEXT, false);
        }
        int gx = x0 + LIST + 8, gy = y0 + 42;
        for (int i = 0; i < icon.length; i++) {
            int x = gx + i % N * CELL, y = gy + i / N * CELL;
            g.fill(x, y, x + CELL, y + CELL, icon[i] != 0 ? 0xFF000000 | Disease.COLORS[icon[i]] : (i % N + i / N) % 2 == 0 ? 0xFF3A3431 : 0xFF443D39);
        }
        int p = pixel(mx, my);
        if (p >= 0) g.renderOutline(gx + p % N * CELL, gy + p / N * CELL, CELL, CELL, 0xFFFFFFFF);
        for (int i = 1; i < Disease.COLORS.length; i++) {
            int x = gx + (i - 1) % 8 * 14, y = gy + N * CELL + 4 + (i - 1) / 8 * 14;
            g.fill(x, y, x + 13, y + 13, 0xFF000000 | Disease.COLORS[i]);
            if (i == color) {
                g.renderOutline(x, y, 13, 13, 0xFFFFFFFF);
                g.renderOutline(x + 1, y + 1, 11, 11, 0xFF000000);
            }
        }
        int rx = rx(), rw = rw();
        g.drawString(font, Component.translatable("bobeffects.disease.effects", parts.size(), Disease.MAX_PARTS), rx, y0 + 42, SOFT, false);
        if (parts.size() > ROWS) {
            g.fill(rx - 4, y0 + 54, rx - 2, y0 + 54 + ROWS * 13, 0x40FFFFFF);
            g.fill(rx - 4, y0 + 54 + scroll * ROWS * 13 / parts.size(), rx - 2, y0 + 54 + (scroll + ROWS) * ROWS * 13 / parts.size(), AMBER);
        }
        for (int i = scroll; i < Math.min(parts.size(), scroll + ROWS); i++) {
            MobEffect e = parts.get(i).get();
            String n = e == null ? parts.get(i).effect().toString() : e.getDisplayName().getString();
            g.drawString(font, font.plainSubstrByWidth(n, rw - 92), rx, partY(i), e == null ? 0xFFB05A4A : TEXT, false);
        }
        int half = (rw - 4) / 2, y = y0 + 136;
        g.drawString(font, Component.translatable("bobeffects.disease.minutes"), rx + half + 52, y + 4, SOFT, false);
        if (cure.isEmpty()) g.drawString(font, Component.translatable(span == Disease.Span.INCURABLE ? "bobeffects.disease.cure.never" : "bobeffects.disease.cure.none"), rx, y + 42, SOFT, false);
        else {
            g.renderItem(cure, rx, y + 38);
            g.drawString(font, font.plainSubstrByWidth(cure.getHoverName().getString(), rw - 98), rx + 19, y + 42, TEXT, false);
        }
        save.active = !name.isBlank() && dirty;
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
