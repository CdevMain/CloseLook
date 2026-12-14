package br.com.closelook.client.lab;

import br.com.closelook.client.screen.CloseLookButton;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.client.screen.ToolButton;
import br.com.closelook.item.SampleItem;
import br.com.closelook.lab.C2SLabOp;
import br.com.closelook.lab.MicroscopeBlockEntity;
import br.com.closelook.lab.Reaction;
import br.com.closelook.lab.SlideItem;
import br.com.closelook.lab.Traces;
import br.com.closelook.lab.Virus;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.world.Liquids;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Olhando no microscópio: campo redondo claro com sujeirinhas à deriva e, no meio, a química, o DNA ou o vírus da
 * lâmina em 3D (arrastar gira, a roda aproxima). Na aba do vírus dá para montar um com as cores da própria lâmina.
 */
public class MicroscopeScreen extends Screen {
    private enum View {CHEMISTRY, DNA, VIRUS}

    private static final int PANEL = 128;
    private final BlockPos pos;
    private View view = View.CHEMISTRY;
    private int layer;
    private float yaw = 0.5f, pitch = 0.35f, zoom = 1;
    private boolean dragging, spin = true;
    private int cx, cy, radius;
    private ItemStack seen = ItemStack.EMPTY;
    /** Vírus sendo montado (ainda não mandado), ou null. */
    private Virus draft;
    private EditBox name;

    private MicroscopeScreen(BlockPos pos) {
        super(Component.translatable("block.closelook.microscope"));
        this.pos = pos;
    }

    public static void open(MicroscopeBlockEntity be) {
        MicroscopeScreen s = new MicroscopeScreen(be.getBlockPos());
        s.view = SlideItem.virus(be.slide()) != null ? View.VIRUS : View.CHEMISTRY;
        SampleItem.Data d = SlideItem.sample(be.slide());
        if (d != null && (d.liquids().isEmpty() || d.blood() && !d.dnaName().isEmpty()) && s.view != View.VIRUS) s.view = View.DNA;
        Minecraft.getInstance().setScreen(s);
    }

    private ItemStack pile() {
        return minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof MicroscopeBlockEntity m ? m.slide() : ItemStack.EMPTY;
    }

    /** A lâmina em foco: a de baixo ou uma das empilhadas. */
    private ItemStack slide() {
        ItemStack base = pile();
        List<ItemStack> up = SlideItem.stacked(base);
        return layer <= 0 || layer > up.size() ? base : up.get(layer - 1);
    }

    private List<SlideItem.Drop> contacts() {
        return SlideItem.contacts(slide());
    }

    @Override
    protected void init() {
        radius = Math.max(50, Math.min(height - 16, width - 2 * PANEL - 12) / 2);
        cx = width / 2;
        cy = height / 2;
        seen = pile().copy();
        int x = 6, y = height - 6 - 18, w = PANEL - 8;
        addRenderableWidget(CloseLookButton.builder(Component.translatable("gui.done"), b -> onClose()).bounds(x + 44, y, w - 44, 18).build());
        ToolButton shot = ToolButton.icon(ToolButton.Icon.CAMERA, Component.translatable("closelook.microscope.photo"), false, false, x + 22, y, 20, 18, b -> photo());
        shot.active = !sending && !nothing(SlideItem.sample(slide()), shown());
        addRenderableWidget(shot);
        addRenderableWidget(ToolButton.icon(spin ? ToolButton.Icon.PAUSE : ToolButton.Icon.PLAY,
                Component.translatable(spin ? "closelook.microscope.stop" : "closelook.microscope.spin"), false, false, x, y, 20, 18, b -> {
                    spin = !spin;
                    rebuildWidgets();
                }));
        int layers = SlideItem.stacked(pile()).size() + 1;
        if (layer >= layers) layer = 0;
        if (layers > 1) {
            y -= 20;
            addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.microscope.layer", layer + 1, layers), b -> {
                layer = (layer + 1) % layers;
                draft = null;
                rebuildWidgets();
            }).bounds(x, y, w, 18).build());
        }
        ToolButton.Icon[] icons = {ToolButton.Icon.CHEMISTRY, ToolButton.Icon.DNA, ToolButton.Icon.VIRUS};
        int each = (w - 4) / 3;
        for (View v : View.values())
            addRenderableWidget(ToolButton.icon(icons[v.ordinal()], Component.translatable("closelook.microscope.view." + v.name().toLowerCase()), false,
                    v == view, x + v.ordinal() * (each + 2), 6, each, 20, b -> {
                        view = v;
                        rebuildWidgets();
                    }));
        if (view == View.CHEMISTRY) initCompare();
        name = null;
        if (view == View.VIRUS && layer == 0) initBuilder();
        if (view == View.DNA) initExam();
        addRenderableWidget(CloseLookButton.builder(Component.literal("?"), b -> MedicalGuideScreen.open(this, view == View.VIRUS ? "virus" : view == View.DNA ? "blood" : "microscope"))
                .bounds(cx + radius - 14 > width - PANEL - 18 ? width - PANEL - 18 : cx + radius - 14, 6, 16, 16).build()).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("closelook.microscope.help")));
    }

    // ------------------------------------------------------------------ exame de sangue

    private static final long EXAM_MS = 3200;
    private long examAt;
    /** Código da amostra já examinada nesta visita. */
    private String examined = "";

    private void initExam() {
        SampleItem.Data d = SlideItem.sample(slide());
        if (d == null || !d.blood() || d.dnaName().isEmpty() || examined.equals(d.code())) return;
        var b = addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.exam"), x -> {
            examAt = net.minecraft.Util.getMillis();
            rebuildWidgets();
        }).bounds(width - PANEL + 2, 6, PANEL - 8, 20).build());
        b.active = examAt == 0;
    }

    private void tickExam() {
        if (examAt == 0 || net.minecraft.Util.getMillis() - examAt < EXAM_MS) return;
        examAt = 0;
        SampleItem.Data d = SlideItem.sample(slide());
        if (d == null) return;
        examined = d.code();
        CompoundTag t = new CompoundTag();
        t.putInt("exam", layer);
        NetworkHandler.sendToServer(new C2SLabOp(pos, t));
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f));
        rebuildWidgets();
    }

    /** O laudo ao lado: tipo de sangue, doença, vírus e o que mais há nele. */
    private void exam(GuiGraphics g, SampleItem.Data d) {
        if (d == null || !d.blood() || d.dnaName().isEmpty()) return;
        int x = width - PANEL + 2, y = 34;
        if (examAt != 0) {
            float k = Math.min(1, (net.minecraft.Util.getMillis() - examAt) / (float) EXAM_MS);
            g.drawString(font, Component.translatable("closelook.exam.running"), x, y, CloseLookUi.LABEL, false);
            g.fill(x, y + 11, x + INNER, y + 15, 0xFF241E19);
            g.fill(x, y + 11, x + (int) (INNER * k), y + 15, 0xFFC03A30);
            return;
        }
        if (!examined.equals(d.code())) {
            for (var l : font.split(Component.translatable("closelook.exam.help"), INNER)) {
                g.drawString(font, l, x, y, CloseLookUi.MUTED, false);
                y += 10;
            }
            return;
        }
        y = 10;
        y = put(g, x, y, Component.translatable("closelook.exam.type"), CloseLookUi.MUTED);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(2, 2, 1);
        g.drawString(font, br.com.closelook.lab.BloodType.of(d.dnaName()).name(), 0, 0, 0xFFE05048, false);
        g.pose().popPose();
        y += 22;
        int others = 0;
        boolean ill = false;
        for (var e : br.com.closelook.lab.MicroscopeBlockEntity.symptoms(slide())) {
            Component name = br.com.closelook.api.LabExtras.disease(e);
            if (name == null) {
                others++;
                continue;
            }
            if (!ill) y = put(g, x, y, Component.translatable("closelook.exam.disease"), CloseLookUi.MUTED);
            ill = true;
            y = put(g, x, y, name, 0xFFE8756A) + 2;
        }
        if (ill) y = put(g, x, y, Component.translatable("closelook.exam.tell"), CloseLookUi.LABEL) + 4;
        Virus v = SlideItem.virus(slide());
        if (v != null) y = put(g, x, y, Component.translatable("closelook.exam.virus", v.name().isEmpty() ? Component.translatable("closelook.virus.unnamed") : Component.literal(v.name())), 0xFFD08AE0) + 4;
        if (others > 0) y = put(g, x, y, Component.translatable("closelook.exam.others", others), 0xFFE8C66A) + 4;
        if (!ill && v == null && others == 0) put(g, x, y, Component.translatable("closelook.exam.clean"), 0xFF8FD08A);
    }

    private int put(GuiGraphics g, int x, int y, Component c, int color) {
        for (var l : font.split(c, INNER)) {
            g.drawString(font, l, x, y, color, false);
            y += 10;
        }
        return y;
    }

    // ------------------------------------------------------------------ comparar

    /** Item do inventário comparado com a lâmina; -1 nenhum. */
    private int otherSlot = -1;

    private ItemStack other() {
        return otherSlot < 0 ? ItemStack.EMPTY : minecraft.player.getInventory().getItem(otherSlot);
    }

    private void initCompare() {
        if (Traces.of(slide()).isEmpty()) return;
        if (Traces.of(other()).isEmpty()) otherSlot = -1;
        int x = width - PANEL + 2, w = PANEL - 8;
        addRenderableWidget(CloseLookButton.builder(Component.translatable(otherSlot < 0 ? "closelook.microscope.compare" : "closelook.microscope.compare.change"), b ->
                minecraft.setScreen(new br.com.closelook.client.document.SlotPickScreen(this, Component.translatable("closelook.microscope.compare"),
                        Component.translatable("closelook.microscope.compare.hint"), s -> !Traces.of(s).isEmpty(), slot -> {
                    otherSlot = slot;
                    rebuildWidgets();
                }))).bounds(x, 6, w, 20).build());
        if (otherSlot >= 0) addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.microscope.note"), b -> {
            CompoundTag t = new CompoundTag();
            t.putInt("note", otherSlot);
            t.putInt("layer", layer);
            NetworkHandler.sendToServer(new C2SLabOp(pos, t));
            say("closelook.microscope.note.done");
        }).bounds(x, height - 24, w, 18).build());
    }

    /** Uma fileira de cores; as que ainda não se veem ficam apagadas, e o par igual ganha um número. */
    private int trace(GuiGraphics g, int x, int y, Traces.Trace t, int pair, boolean square) {
        if (pair > 0) {
            g.fill(x - 2, y - 2, x + INNER, y + 10, 0xFF3A4A2C);
            g.fill(x - 2, y - 2, x - 1, y + 10, 0xFF9AD06A);
            String n = String.valueOf(pair);
            g.drawString(font, n, x + INNER - 4 - font.width(n), y, 0xFFC8F0A0, false);
        }
        int in = t.compound() ? 8 : 0;
        if (t.compound()) g.fill(x + 2, y + 3, x + 6, y + 4, 0xFF6B6255);
        for (int i = 0; i < t.code().length; i++) {
            int cx = x + in + i * 10;
            if (t.code()[i] >= 0) chip(g, cx, y, 8, Liquids.PALETTE[t.code()[i]], square);
            else {
                g.renderOutline(cx, y, 8, 8, 0xFF4A4036);
                g.fill(cx + 3, y + 3, cx + 5, y + 5, 0xFF4A4036);
            }
        }
        return y + 13;
    }

    private void comparison(GuiGraphics g) {
        ItemStack o = other();
        List<Traces.Trace> mine = Traces.of(slide());
        int x = width - PANEL + 2, y = 32;
        if (mine.isEmpty()) return;
        if (otherSlot < 0 || Traces.of(o).isEmpty()) {
            for (var l : font.split(Component.translatable("closelook.microscope.compare.help"), INNER)) {
                g.drawString(font, l, x, y, CloseLookUi.MUTED, false);
                y += 10;
            }
            return;
        }
        List<Traces.Trace> theirs = Traces.of(o);
        int[] pairs = Traces.pairs(mine, theirs), back = Traces.pairsOf(theirs, mine, pairs);
        int same = 0;
        for (int p : pairs) if (p > 0) same++;
        g.renderItem(o, x, y - 2);
        g.drawString(font, CloseLookUi.ellipsize(font, Traces.nameOf(o).getString(), INNER - 20), x + 20, y + 2, 0xFFFFFFFF, false);
        y += 19;
        boolean square = o.getItem() instanceof SampleItem ? SampleItem.read(o).source().solid() : br.com.closelook.item.TablewareItem.isFood(o);
        for (int i = 0; i < theirs.size() && y < height - 70; i++) y = trace(g, x, y, theirs.get(i), back[i], square && i == 0);
        y += 3;
        for (var l : font.split(same == 0 ? Component.translatable("closelook.microscope.compare.none") : Component.translatable("closelook.microscope.compare.same", same, mine.size()), INNER)) {
            g.drawString(font, l, x, y, same == 0 ? 0xFFE8A86A : 0xFF9AD06A, false);
            y += 10;
        }
    }

    // ------------------------------------------------------------------ montagem

    private List<Integer> palette() {
        return new ArrayList<>(MicroscopeBlockEntity.palette(pile()));
    }

    private void initBuilder() {
        List<Integer> colors = palette();
        if (colors.isEmpty()) return;
        Virus saved = SlideItem.virus(pile());
        if (draft == null) draft = saved != null ? saved : new Virus("", Virus.Shape.CUBE, colors.get(0), colors.get(colors.size() > 1 ? 1 : 0),
                colors.get(colors.size() - 1), 8, 2, donor());
        int x = width - PANEL + 2, y = 8, w = PANEL - 8;
        name = new EditBox(font, x, y + 10, w, 16, Component.translatable("closelook.virus.name"));
        name.setMaxLength(Virus.MAX_NAME);
        name.setValue(draft.name());
        name.setResponder(s -> draft = with(s, draft.shape(), draft.body(), draft.spots(), draft.spikes(), draft.count(), draft.length()));
        addRenderableWidget(name);
        y += 32;
        Virus.Shape[] shapes = Virus.Shape.values();
        for (int d = -1; d <= 1; d += 2) {
            int step = d;
            addRenderableWidget(ToolButton.icon(d < 0 ? ToolButton.Icon.LEFT : ToolButton.Icon.RIGHT, Component.translatable("closelook.virus.shape.change"), false, false,
                    d < 0 ? x : x + w - 18, y, 18, 18, b -> {
                        draft = with(draft.name(), shapes[Math.floorMod(draft.shape().ordinal() + step, shapes.length)], draft.body(), draft.spots(), draft.spikes(),
                                draft.count(), draft.length());
                        rebuildWidgets();
                    }));
        }
        values.clear();
        values.add(new Value(Component.translatable("closelook.virus.shape." + draft.shape().name().toLowerCase()), y));
        y += 22 + 3 * SWATCH_ROW;
        stepper(x, y, w, "closelook.virus.count", draft.count(), d -> with(draft.name(), draft.shape(), draft.body(), draft.spots(), draft.spikes(), draft.count() + d, draft.length()));
        y += 20;
        stepper(x, y, w, "closelook.virus.length", draft.length(), d -> with(draft.name(), draft.shape(), draft.body(), draft.spots(), draft.spikes(), draft.count(), draft.length() + d));
        y += 24;
        addRenderableWidget(CloseLookButton.builder(Component.translatable(saved == null ? "closelook.virus.build" : "closelook.virus.rebuild"), b -> {
            CompoundTag t = draft.save();
            t.remove("donor");
            NetworkHandler.sendToServer(new C2SLabOp(pos, t));
        }).bounds(x, y, w, 18).build());
        if (saved != null) addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.virus.undo"), b -> {
            draft = null;
            NetworkHandler.sendToServer(new C2SLabOp(pos, new CompoundTag()));
        }).bounds(x, y + 20, w, 18).build());
        if (saved != null) addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.virus.collect"), b -> {
            CompoundTag t = new CompoundTag();
            t.putBoolean("collect", true);
            NetworkHandler.sendToServer(new C2SLabOp(pos, t));
        }).bounds(x, y + 40, w, 18).build()).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("closelook.virus.collect.hint")));
    }

    /** Quem vai assinar o vírus: o DNA da lâmina ou, sem ele, quem está montando. */
    private String donor() {
        SampleItem.Data d = SlideItem.sample(pile());
        return d != null && !d.dnaName().isEmpty() ? d.dnaName() : minecraft.player.getName().getString();
    }

    private Virus with(String n, Virus.Shape s, int body, int spots, int spikes, int count, int length) {
        return new Virus(n, s, body, spots, spikes, count, length, draft.donor());
    }

    private void stepper(int x, int y, int w, String key, int value, java.util.function.IntFunction<Virus> change) {
        for (int d = -1; d <= 1; d += 2) {
            int step = d;
            addRenderableWidget(ToolButton.icon(d < 0 ? ToolButton.Icon.MINUS : ToolButton.Icon.PLUS, Component.translatable(key, value + d), false, false,
                    d < 0 ? x : x + w - 18, y, 18, 18, b -> {
                        draft = change.apply(step);
                        rebuildWidgets();
                    }));
        }
        values.add(new Value(Component.translatable(key, value), y));
    }

    /** Texto entre as setas de um ajuste. */
    private record Value(Component text, int y) {
    }

    private final List<Value> values = new ArrayList<>();

    private void values(GuiGraphics g) {
        int x = width - PANEL + 2 + 19, w = PANEL - 8 - 38;
        for (Value v : values) {
            g.fill(x, v.y, x + w, v.y + 18, 0xFF0D0B09);
            g.renderOutline(x, v.y, w, 18, 0xFF3A2F27);
            g.drawString(font, v.text, x + (w - font.width(v.text)) / 2, v.y + 5, CloseLookUi.LABEL, false);
        }
    }

    private static final int SWATCH = 12, SWATCH_ROW = 24, SWATCH_TOP = 8 + 32 + 20;

    private void swatches(GuiGraphics g, int mx, int my) {
        List<Integer> colors = palette();
        int x = width - PANEL + 2;
        String[] keys = {"closelook.virus.body", "closelook.virus.spots", "closelook.virus.spikes"};
        int[] chosen = {draft.body(), draft.spots(), draft.spikes()};
        for (int r = 0; r < 3; r++) {
            int y = SWATCH_TOP + r * SWATCH_ROW;
            g.drawString(font, Component.translatable(keys[r]), x, y, CloseLookUi.LABEL, false);
            for (int i = 0; i < colors.size(); i++) {
                int sx = x + i * (SWATCH + 2), sy = y + 9;
                boolean hover = CloseLookUi.inside(mx, my, sx, sy, SWATCH, SWATCH);
                g.fill(sx, sy, sx + SWATCH, sy + SWATCH, colors.get(i) == chosen[r] ? 0xFFFFF3D6 : hover ? 0xFFB8B0A0 : 0xFF3A362F);
                chip(g, sx + 1, sy + 1, SWATCH - 2, Liquids.PALETTE[colors.get(i)], true);
                if (colors.get(i) == chosen[r]) g.fill(sx + 2, sy + SWATCH + 1, sx + SWATCH - 2, sy + SWATCH + 2, 0xFFD0483C);
            }
        }
    }

    private boolean clickSwatch(double mx, double my) {
        if (draft == null || view != View.VIRUS || layer != 0) return false;
        List<Integer> colors = palette();
        for (int r = 0; r < 3; r++)
            for (int i = 0; i < colors.size(); i++) {
                if (!CloseLookUi.inside(mx, my, width - PANEL + 2 + i * (SWATCH + 2), SWATCH_TOP + r * SWATCH_ROW + 9, SWATCH, SWATCH)) continue;
                int c = colors.get(i);
                draft = with(draft.name(), draft.shape(), r == 0 ? c : draft.body(), r == 1 ? c : draft.spots(), r == 2 ? c : draft.spikes(), draft.count(), draft.length());
                return true;
            }
        return false;
    }

    // ------------------------------------------------------------------ interação

    @Override
    public void tick() {
        ItemStack now = pile();
        if (now.isEmpty() || minecraft.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64) {
            onClose();
            return;
        }
        if (!ItemStack.matches(now, seen)) {
            // Outra pessoa mexeu na lâmina, ou o servidor aceitou a montagem.
            if (SlideItem.virus(now) == null ? SlideItem.virus(seen) != null : !SlideItem.virus(now).equals(SlideItem.virus(seen))) draft = null;
            rebuildWidgets();
        }
        if (name != null) name.tick();
        tickExam();
        if (spin && !dragging) yaw += 0.02f;
    }

    private boolean inField(double mx, double my) {
        return (mx - cx) * (mx - cx) + (my - cy) * (my - cy) < (double) radius * radius;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && clickSwatch(mx, my)) return true;
        if (super.mouseClicked(mx, my, button)) return true;
        if (button != 0 || !inField(mx, my)) return false;
        dragging = true;
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!dragging) return super.mouseDragged(mx, my, button, dx, dy);
        yaw += (float) dx * 0.015f;
        pitch = Math.max(-1.5f, Math.min(1.5f, pitch + (float) dy * 0.015f));
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (!inField(mx, my)) return super.mouseScrolled(mx, my, delta);
        zoom = (float) Math.max(0.5, Math.min(3, zoom * Math.pow(1.12, delta)));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ desenho

    /** O quadro em pixels e a textura dele; refeitos quando a janela muda de tamanho. */
    private PixelCanvas canvas;
    private DynamicTexture texture;
    private ResourceLocation textureId;
    private long painted;

    @Override
    public void removed() {
        release();
        super.removed();
    }

    private void release() {
        if (textureId != null) minecraft.getTextureManager().release(textureId);
        texture = null;
        textureId = null;
        canvas = null;
    }

    /**
     * Pixels do quadro sempre iguais e inteiros na tela: cada um ocupa {@code n} pixels do monitor, com n divisor ou
     * múltiplo da escala da interface, e o campo fica com uns 300 a 600 pixels de lado.
     */
    private int canvasSize() {
        int gui = Math.max(1, (int) minecraft.getWindow().getGuiScale()), real = radius * 2 * gui, best = 1;
        for (int n = 1; n <= 8; n++) if ((gui % n == 0 || n % gui == 0) && real / n >= 300) best = n;
        return real / best;
    }

    private void paint(float pt) {
        int size = canvasSize();
        if (canvas == null || canvas.size != size) {
            release();
            canvas = new PixelCanvas(size);
            texture = new DynamicTexture(size, size, false);
            textureId = minecraft.getTextureManager().register("closelook_microscope", texture);
            painted = 0;
        }
        // 40 quadros por segundo bastam; o resto do tempo mostra o último
        long ms = net.minecraft.Util.getMillis();
        if (ms - painted < 25) return;
        painted = ms;
        ItemStack s = slide();
        SampleItem.Data d = SlideItem.sample(s);
        long now = minecraft.level.getGameTime();
        float clock = now % 1_000_000 + pt;
        Virus v = shown();
        canvas.begin(spin && !dragging ? yaw + 0.02f * pt : yaw, pitch, size / 2f / 6.3f * zoom);
        debris(clock);
        List<SlideItem.Drop> touching = contacts();
        switch (view) {
            case CHEMISTRY -> {
                if (d != null && !d.liquids().isEmpty()) LabScene.molecules(canvas, d, touching, now, clock);
            }
            case DNA -> {
                if (d != null && !d.dnaName().isEmpty()) LabScene.helix(canvas, Liquids.dna(d.dnaName()));
            }
            case VIRUS -> {
                if (v != null) LabScene.virus(canvas, v, touching, now, clock);
            }
        }
        canvas.finish();
        NativeImage img = texture.getPixels();
        if (img == null) return;
        for (int y = 0, i = 0; y < size; y++)
            for (int x = 0; x < size; x++, i++) {
                int c = canvas.rgb[i];
                img.setPixelRGBA(x, y, 0xFF000000 | (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255);
            }
        texture.upload();
    }

    private boolean sending;
    private long flashAt;
    private Component notice;
    private long noticeAt;

    /** Fotografa exatamente o que está no campo; a foto vira um papel de fotografia no inventário. */
    private void photo() {
        if (canvas == null || texture == null || texture.getPixels() == null) return;
        byte[] png;
        try {
            png = texture.getPixels().asByteArray();
        } catch (java.io.IOException e) {
            say("closelook.image.io");
            return;
        }
        SampleItem.Data d = SlideItem.sample(slide());
        Virus v = shown();
        String what = v != null ? (v.name().isEmpty() ? Component.translatable("closelook.virus.unnamed").getString() : v.name())
                : Component.translatable("closelook.microscope.view." + view.name().toLowerCase()).getString() + (d == null ? "" : " " + d.code());
        sending = true;
        flashAt = net.minecraft.Util.getMillis();
        rebuildWidgets();
        br.com.closelook.client.document.ClientImages.upload(png, r -> {
            sending = false;
            if (r.ok()) {
                CompoundTag t = new CompoundTag();
                t.putString("photo", r.hash());
                t.putString("title", what);
                NetworkHandler.sendToServer(new C2SLabOp(pos, t));
                say("closelook.microscope.photo.done");
            } else say(r.errorKey());
            if (minecraft != null && minecraft.screen == this) rebuildWidgets();
        });
    }

    private void say(String key) {
        notice = Component.translatable(key);
        noticeAt = net.minecraft.Util.getMillis();
    }

    /** Clarão do disparo e o aviso embaixo do campo. */
    private void feedback(GuiGraphics g) {
        long now = net.minecraft.Util.getMillis();
        float f = 1 - (now - flashAt) / 260f;
        if (f > 0) for (int y = -radius; y < radius; y++) {
            int half = (int) Math.sqrt(radius * radius - y * y);
            g.fill(cx - half, cy + y, cx + half, cy + y + 1, (int) (f * f * 235) << 24 | 0xFFFDF2);
        }
        if (notice == null || now - noticeAt > 2600) return;
        int w = font.width(notice);
        g.fill(cx - w / 2 - 5, height - 24, cx + w / 2 + 5, height - 9, 0xD014100C);
        g.drawString(font, notice, cx - w / 2, height - 20, 0xFFFFF3D6, false);
    }

    private Virus shown() {
        return view != View.VIRUS ? null : layer == 0 && draft != null ? draft : SlideItem.virus(slide());
    }

    private boolean nothing(SampleItem.Data d, Virus v) {
        return switch (view) {
            case CHEMISTRY -> d == null || d.liquids().isEmpty();
            case DNA -> d == null || d.dnaName().isEmpty();
            case VIRUS -> v == null;
        };
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xFF000000 | PixelCanvas.DARK);
        paint(pt);
        g.blit(textureId, cx - radius, cy - radius, radius * 2, radius * 2, 0, 0, canvas.size, canvas.size, canvas.size, canvas.size);
        SampleItem.Data d = SlideItem.sample(slide());
        Virus v = shown();
        if (nothing(d, v)) {
            var lines = font.split(Component.translatable("closelook.microscope.none." + view.name().toLowerCase()), (int) (radius * 1.2f));
            for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), cx - font.width(lines.get(i)) / 2, cy - lines.size() * 5 + i * 10, 0xFF5A5343, false);
        }
        info(g, d, v, contacts(), minecraft.level.getGameTime());
        if (view == View.VIRUS && layer == 0 && draft != null) {
            g.drawString(font, Component.translatable("closelook.virus.name"), width - PANEL + 2, 8, CloseLookUi.LABEL, false);
            swatches(g, mx, my);
            values(g);
        }
        if (view == View.CHEMISTRY) comparison(g);
        if (view == View.DNA) exam(g, d);
        feedback(g);
        super.render(g, mx, my, pt);
    }

    /** Sujeirinhas da lâmina bem apagadas, à deriva, sempre alinhadas à grade de pixels. */
    private void debris(float clock) {
        Random r = new Random(pos.asLong());
        String[][] shapes = {PixelCanvas.RING, PixelCanvas.SQUARE, PixelCanvas.DOT, PixelCanvas.SPECK, PixelCanvas.ROD, PixelCanvas.SPECK};
        for (int i = 0; i < 60; i++) {
            double a = r.nextDouble() * Math.PI * 2, dist = Math.sqrt(r.nextDouble()) * 0.9, slow = 0.004 + r.nextDouble() * 0.006;
            double x = Math.cos(a) * dist + Math.sin(clock * slow + i) * 0.04, y = Math.sin(a) * dist + Math.cos(clock * slow * 0.8 + i * 2) * 0.04;
            int kind = r.nextInt(shapes.length + 2);
            String[] shape = kind < shapes.length ? shapes[kind] : PixelCanvas.glyph(Liquids.LETTERS.charAt(r.nextInt(4)));
            canvas.speck((int) Math.round(x * canvas.size / 2), (int) Math.round(y * canvas.size / 2), shape, 0.2f + r.nextFloat() * 0.22f);
        }
    }

    // ------------------------------------------------------------------ ficha ao lado

    private static final int INNER = PANEL - 8;

    private int line(GuiGraphics g, Component c, int y, int color) {
        for (var l : font.split(c, INNER)) {
            g.drawString(font, l, 6, y, color, false);
            y += 10;
        }
        return y;
    }

    /** Cor da química: redonda para líquido, quadrada para comida, com luz em cima e sombra embaixo. */
    private static void chip(GuiGraphics g, int x, int y, int side, int rgb, boolean square) {
        int cut = square ? 0 : 1, lit = 0xFF000000 | PixelCanvas.mix(rgb, 0xFFF8E0, 0.4f), low = 0xFF000000 | PixelCanvas.mix(rgb, 0x241A3E, 0.4f), c = 0xFF000000 | rgb;
        g.fill(x + cut, y, x + side - cut, y + 1, lit);
        g.fill(x, y + 1, x + side, y + side - 1, c);
        g.fill(x + cut, y + side - 1, x + side - cut, y + side, low);
    }

    private static int chips(GuiGraphics g, int y, int[] code, boolean square) {
        for (int i = 0; i < code.length; i++) chip(g, 6 + i * 10, y, 8, Liquids.PALETTE[Math.floorMod(code[i], Liquids.PALETTE.length)], square);
        return y + 12;
    }

    /** As doze letras em quadradinhos, de quatro em quatro; as que não se sabe ficam apagadas. */
    private int letters(GuiGraphics g, int y, String dna, int known) {
        for (int i = 0; i < dna.length(); i++) {
            int x = 6 + i * 9 + i / 4 * 4;
            boolean show = i < known;
            int rgb = show ? Liquids.LETTER_COLORS[Math.max(0, Liquids.LETTERS.indexOf(dna.charAt(i)))] : 0x2E2822;
            g.fill(x, y, x + 8, y + 11, 0xFF000000 | rgb);
            g.fill(x, y + 10, x + 8, y + 11, 0xFF000000 | PixelCanvas.mix(rgb, 0x120C1C, 0.45f));
            String t = show ? String.valueOf(dna.charAt(i)) : "?";
            g.drawString(font, t, x + (9 - font.width(t)) / 2 + 1, y + 2, show ? 0xFF17130F : 0xFF6B6255, false);
        }
        return y + 15;
    }

    private int bar(GuiGraphics g, int y, Component label, int percent, int color) {
        String t = percent + "%";
        g.drawString(font, label, 6, y, CloseLookUi.LABEL, false);
        g.drawString(font, t, 6 + INNER - font.width(t), y, 0xFFFFF3D6, false);
        g.fill(6, y + 10, 6 + INNER, y + 13, 0xFF241E19);
        g.fill(6, y + 10, 6 + INNER * percent / 100, y + 13, color);
        return y + 17;
    }

    private int status(GuiGraphics g, int[] code, List<SlideItem.Drop> touching, long now, int y) {
        if (touching.isEmpty()) return y;
        List<int[]> all = new ArrayList<>();
        float progress = 1;
        for (SlideItem.Drop r : touching) {
            int[] rc = Liquids.colorCode(r.key());
            all.add(rc);
            if (Reaction.outcome(code, List.of(rc)) != Reaction.Outcome.STABLE) progress = Math.min(progress, Reaction.progress(r.time(), now));
        }
        Reaction.Outcome o = Reaction.outcome(code, all);
        if (o == Reaction.Outcome.STABLE) return line(g, Component.translatable("closelook.reaction.stable"), y, 0xFF8FD08A);
        if (progress < 1) return bar(g, y, Component.translatable("closelook.reaction.running"), (int) (progress * 100), 0xFFE8C66A);
        return line(g, Component.translatable("closelook.reaction." + o.name().toLowerCase()), y, o == Reaction.Outcome.DESTROYED ? 0xFFE8756A : 0xFFE8A86A);
    }

    private void info(GuiGraphics g, SampleItem.Data d, Virus v, List<SlideItem.Drop> touching, long now) {
        int y = 32;
        g.drawString(font, Component.translatable("closelook.microscope.view." + view.name().toLowerCase()), 6, y, CloseLookUi.MUTED, false);
        g.fill(6, y + 10, 6 + INNER, y + 11, 0xFF3A2F27);
        y += 15;
        if (view == View.VIRUS) {
            if (v == null) return;
            y = line(g, v.name().isEmpty() ? Component.translatable("closelook.virus.unnamed") : Component.literal(v.name()), y, 0xFFFFFFFF) + 1;
            y = chips(g, y, v.code(), true) + 1;
            y = letters(g, y, v.dna(), v.count() / 2);
            Component[] does = {Component.translatable("closelook.virus.does.stability", br.com.closelook.lab.Infection.minutes(v)),
                    Component.translatable("closelook.virus.does.grip", Component.translatable("enchantment.level." + (br.com.closelook.lab.Infection.force(v) + 1))),
                    Component.translatable("closelook.virus.does.density", br.com.closelook.lab.Infection.incubation(v)),
                    Component.translatable("closelook.virus.does.variation", br.com.closelook.lab.Infection.doses(v))};
            int[] t = v.traits(), tone = {0xFF7FB77A, 0xFFD0825A, 0xFF6E93C8, 0xFFC9A94E};
            for (int i = 0; i < does.length; i++) y = bar(g, y, does[i], t[i], tone[i]);
            int n = br.com.closelook.lab.MicroscopeBlockEntity.symptoms(slide()).size();
            y = line(g, n == 0 ? Component.translatable("closelook.virus.harmless") : Component.translatable("closelook.virus.symptoms", n), y, n == 0 ? 0xFF8FD08A : 0xFFE8756A);
            y = status(g, v.code(), touching, now, y);
        } else if (d != null) {
            y = line(g, Component.literal(d.code()), y, 0xFFFFFFFF) + 1;
            if (view == View.DNA && !d.dnaName().isEmpty()) y = letters(g, y, Liquids.dna(d.dnaName()), 12);
            if (view == View.CHEMISTRY)
            {
                List<Traces.Trace> rows = Traces.of(slide());
                int[] pairs = Traces.pairs(rows, Traces.of(other()));
                y += 2;
                for (int i = 0; i < rows.size() && y < height - 70; i++) {
                    y = trace(g, 6, y, rows.get(i), pairs[i], i == 0 && d.source().solid());
                    if (rows.get(i).whole()) y = status(g, rows.get(i).code(), touching, now, y);
                }
                if (rows.stream().anyMatch(t -> !t.whole()) && y < height - 80) y = line(g, Component.translatable("closelook.microscope.raw"), y + 1, CloseLookUi.MUTED);
            }
        }
        if (view == View.DNA || touching.isEmpty()) return;
        y = line(g, Component.translatable("closelook.microscope.contacts"), y + 2, CloseLookUi.MUTED);
        for (SlideItem.Drop r : touching) {
            if (y > height - 70) return;
            y = line(g, Component.literal(CloseLookUi.ellipsize(font, r.name(), INNER)), y, CloseLookUi.LABEL);
            y = chips(g, y, Liquids.colorCode(r.key()), false);
        }
    }
}
