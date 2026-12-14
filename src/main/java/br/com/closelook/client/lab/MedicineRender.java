package br.com.closelook.client.lab;

import br.com.closelook.client.world.DrinkColor;
import br.com.closelook.client.world.TablewareRender;
import br.com.closelook.client.world.WorldBatch;
import br.com.closelook.lab.MedicineItem;
import br.com.closelook.lab.PillItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Frasco, caixinha e xarope na mesa: o que falta tomar aparece pelo vidro, e o rótulo se lê de perto. */
public final class MedicineRender {
    private MedicineRender() {
    }

    /** Como o rótulo se lê, linha por linha. */
    static List<Component> lines(MedicineItem.Label l) {
        List<Component> out = new ArrayList<>();
        if (!l.patient().isEmpty()) out.add(Component.literal(l.patient()));
        if (!l.medicine().isEmpty()) out.add(Component.literal(l.medicine()));
        if (!l.dose().isEmpty()) out.add(Component.literal(l.dose()));
        if (l.perDay() > 0) out.add(Component.translatable(l.perDay() == 1 ? "closelook.medicine.once" : "closelook.medicine.times", l.perDay()));
        return out;
    }

    /** Cor do que está dentro, para o item na mão: a mesma do desenho na mesa. */
    public static int inside(ItemStack s) {
        int c = MedicineItem.count(s) == 0 ? -1 : color(s);
        return c == -1 ? 0xF2F0E8 : ((MedicineItem) s.getItem()).kind == MedicineItem.Kind.BOTTLE ? PixelCanvas.mix(0xF2F0E8, c, 0.7f) : c;
    }

    private static int color(ItemStack s) {
        ItemStack in = MedicineItem.pill(s);
        int c = PillItem.dye(in);
        return c != -1 ? c : DrinkColor.liquid(in);
    }

    /** Canto do bloco na origem; a frente (o rótulo) olha para +Z. */
    public static void draw(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light) {
        MedicineItem m = (MedicineItem) s.getItem();
        int n = WorldBatch.read(s, "count", MedicineItem::count);
        float full = n / (float) m.kind.room;
        int c = n == 0 ? -1 : WorldBatch.read(s, "color", MedicineRender::color);
        if (c != -1 && m.kind == MedicineItem.Kind.BOTTLE) TablewareRender.column(pose, buffers, light, PixelCanvas.mix(0xF2F0E8, c, 0.7f), 1.45f, 0.25f, 0.7f + 2.9f * full);
        if (c != -1 && m.kind == MedicineItem.Kind.SYRUP) TablewareRender.column(pose, buffers, light, c, 1.35f, 0.25f, 0.5f + 3.6f * full);
        switch (m.kind) {
            case BOTTLE -> TablewareRender.model(pose, buffers, "pill_bottle", light, m.getColor(s));
            case SYRUP -> TablewareRender.model(pose, buffers, "syrup_bottle", light, m.getColor(s));
            case BOX -> TablewareRender.model(pose, buffers, "medicine_box", light, m.getColor(s));
        }
        MedicineItem.Label l = WorldBatch.read(s, "label", MedicineItem::label);
        if (l.isBlank()) return;
        switch (m.kind) {
            case BOTTLE -> text(l, pose, buffers, light, 3.4f, 9.98f, 2.9f, 2.4f);
            case SYRUP -> text(l, pose, buffers, light, 3.6f, 9.88f, 2.7f, 2.6f);
            case BOX -> text(l, pose, buffers, light, 2.8f, 9.02f, 5.4f, 2f);
        }
    }

    private static void text(MedicineItem.Label l, PoseStack pose, MultiBufferSource buffers, int light, float top, float z, float w, float h) {
        Font font = Minecraft.getInstance().font;
        List<Component> lines = lines(l);
        float row = Math.min(0.8f, h / Math.max(1, lines.size()));
        for (int i = 0; i < lines.size(); i++) {
            var line = lines.get(i).getVisualOrderText();
            float k = Math.min(row / 16f / 9.5f, w / 16f / Math.max(1, font.width(line)));
            pose.pushPose();
            pose.translate(0.5f, (top - row * (i + 0.5f)) / 16f, z / 16f);
            pose.scale(k, -k, k);
            font.drawInBatch(line, -font.width(line) / 2f, -4, i == 1 ? 0xFF9A3A12 : 0xFF2A2622, false, pose.last().pose(), WorldBatch.layer(WorldBatch.TEXT, buffers), Font.DisplayMode.POLYGON_OFFSET, 0, light);
            pose.popPose();
        }
    }
}
