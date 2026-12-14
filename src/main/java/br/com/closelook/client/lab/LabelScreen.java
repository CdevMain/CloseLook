package br.com.closelook.client.lab;

import br.com.closelook.client.screen.CloseLookButton;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.lab.C2SMedicineLabel;
import br.com.closelook.lab.MedicineItem;
import br.com.closelook.network.NetworkHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import java.util.function.Consumer;

/** Escrever o rótulo do remédio: à esquerda os campos, à direita o rótulo como vai ficar. */
public final class LabelScreen extends Screen {
    private static final int W = 324, H = 206, LEFT = 150, ORANGE = 0xFFD9701E;
    private final InteractionHand hand;
    private final int serial;
    private String patient, medicine, dose, doctor, note;
    private int perDay, x0, y0;

    private LabelScreen(InteractionHand hand, ItemStack s) {
        super(Component.translatable("closelook.medicine.title"));
        this.hand = hand;
        MedicineItem.Label l = MedicineItem.label(s);
        patient = l.patient();
        medicine = l.medicine();
        dose = l.dose();
        doctor = l.doctor();
        note = l.note();
        perDay = l.perDay();
        serial = l.serial();
    }

    public static void open(InteractionHand hand, ItemStack s) {
        Minecraft.getInstance().setScreen(new LabelScreen(hand, s));
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("closelook.medicine." + key, args);
    }

    private void field(int row, String key, String value, int max, Consumer<String> set) {
        EditBox b = new EditBox(font, x0 + 10, y0 + 31 + row * 26, LEFT, 14, text(key));
        b.setMaxLength(max);
        b.setValue(value);
        b.setHint(text(key + ".hint").copy().withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        b.moveCursorToStart();
        b.setResponder(set);
        addRenderableWidget(b);
    }

    @Override
    protected void init() {
        x0 = (width - W) / 2;
        y0 = (height - H) / 2;
        field(0, "patient", patient, MedicineItem.Label.LINE, v -> patient = v);
        field(1, "medicine", medicine, MedicineItem.Label.LINE, v -> medicine = v);
        field(2, "dose", dose, MedicineItem.Label.LINE, v -> dose = v);
        field(3, "doctor", doctor, MedicineItem.Label.LINE, v -> doctor = v);
        field(4, "note", note, MedicineItem.Label.NOTE, v -> note = v);
        int y = y0 + 31 + 5 * 26 - 8;
        day(x0 + 10 + LEFT - 44, y, "−", -1);
        day(x0 + 10 + LEFT - 20, y, "+", 1);
        addRenderableWidget(CloseLookButton.builder(text("save"), b -> {
            NetworkHandler.sendToServer(new C2SMedicineLabel(hand, label().save()));
            onClose();
        }).bounds(x0 + 10, y0 + H - 26, 73, 18).build());
        addRenderableWidget(CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose()).bounds(x0 + 87, y0 + H - 26, 73, 18).build());
    }

    private void day(int x, int y, String sign, int by) {
        Button b = CloseLookButton.builder(Component.literal(sign), z -> {
            perDay = Math.max(0, Math.min(MedicineItem.Label.MAX_DAY, perDay + by));
        }).bounds(x, y, 20, 16).build();
        addRenderableWidget(b);
    }

    private MedicineItem.Label label() {
        return new MedicineItem.Label(patient, medicine, dose, perDay, doctor, note, serial);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.fill(x0 - 1, y0 - 1, x0 + W + 1, y0 + H + 1, CloseLookUi.FOLDER_EDGE);
        g.fill(x0, y0, x0 + W, y0 + H, CloseLookUi.FOLDER);
        g.drawString(font, title, x0 + 10, y0 + 7, CloseLookUi.PAPER, false);
        String[] names = {"patient", "medicine", "dose", "doctor", "note"};
        for (int i = 0; i < names.length; i++) g.drawString(font, text(names[i]), x0 + 10, y0 + 21 + i * 26, CloseLookUi.MUTED, false);
        g.drawString(font, perDay == 0 ? text("day_any") : text(perDay == 1 ? "once" : "times", perDay), x0 + 10, y0 + 31 + 5 * 26 - 4, CloseLookUi.LABEL, false);
        preview(g, x0 + LEFT + 22, y0 + 21, W - LEFT - 32, H - 31);
        super.render(g, mx, my, pt);
    }

    private int wrapped(GuiGraphics g, Component c, int x, int y, int w, int color, int max) {
        for (var line : font.split(c, w)) {
            if (y + 9 > max) break;
            g.drawString(font, line, x, y, color, false);
            y += 10;
        }
        return y;
    }

    private void preview(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 2, y + 2, x + w + 2, y + h + 2, CloseLookUi.PAPER_SHADOW);
        g.fill(x, y, x + w, y + h, 0xFFFAF8F0);
        g.fill(x, y, x + w, y + 16, ORANGE);
        g.drawString(font, text("pharmacy"), x + 6, y + 4, 0xFFFFFFFF, false);
        Component rx = serial == 0 ? Component.literal("Rx") : Component.literal("Rx " + serial);
        g.drawString(font, rx, x + w - 6 - font.width(rx), y + 4, 0xFFFFE6CC, false);
        MedicineItem.Label l = label();
        int at = y + 23, end = y + h - 14;
        at = wrapped(g, patient.isBlank() ? text("patient") : Component.literal(patient.strip()).withStyle(net.minecraft.ChatFormatting.BOLD), x + 6, at, w - 12, patient.isBlank() ? 0xFFB8B2A4 : CloseLookUi.INK, end) + 5;
        g.fill(x + 6, at - 4, x + w - 6, at - 3, 0xFFD8D2C4);
        at = wrapped(g, medicine.isBlank() ? text("medicine") : Component.literal(medicine.strip()).withStyle(net.minecraft.ChatFormatting.BOLD), x + 6, at + 2, w - 12, medicine.isBlank() ? 0xFFB8B2A4 : 0xFF9A3A12, end) + 4;
        Component usage = l.usage();
        if (!usage.getString().isEmpty()) at = wrapped(g, text("take", usage), x + 6, at, w - 12, CloseLookUi.INK, end) + 4;
        if (!note.isBlank()) wrapped(g, Component.literal(note.strip()).withStyle(net.minecraft.ChatFormatting.ITALIC), x + 6, at, w - 12, CloseLookUi.INK_SOFT, end);
        if (!doctor.isBlank()) g.drawString(font, font.plainSubstrByWidth(text("by", doctor.strip()).getString(), w - 12), x + 6, y + h - 12, CloseLookUi.INK_SOFT, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
