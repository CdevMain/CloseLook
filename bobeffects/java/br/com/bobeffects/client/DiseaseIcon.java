package br.com.bobeffects.client;

import br.com.bobeffects.Disease;
import br.com.bobeffects.Diseases;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.client.extensions.common.IClientMobEffectExtensions;

/** O desenho da doença no lugar do ícone do efeito. */
public record DiseaseIcon(int slot) implements IClientMobEffectExtensions {
    /** Desenha os 16×16 pixels num quadrado de {@code size}. */
    public static void draw(GuiGraphics g, byte[] px, int x, int y, float size, int alpha) {
        float k = size / Disease.SIZE;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1);
        for (int i = 0; i < px.length; i++) {
            if (px[i] == 0) continue;
            int col = i % Disease.SIZE, row = i / Disease.SIZE, run = 1;
            while (col + run < Disease.SIZE && px[i + run] == px[i]) run++;
            g.fill(col, row, col + run, row + 1, alpha << 24 | Disease.COLORS[px[i]]);
            i += run - 1;
        }
        g.pose().popPose();
    }

    /** Enquanto não há diagnóstico: um ponto de interrogação numa plaquinha de papel. */
    public static final byte[] UNKNOWN = unknown(
            "................", "..222222222222..", ".23333333333332.", ".23344444444332.", ".23411111114332.", ".23411444114332.", ".23444444114332.", ".23444441114332.",
            ".23444411144332.", ".23444411444332.", ".23444444444332.", ".23444411444332.", ".23344411443332.", ".23333333333332.", "..222222222222..", "................");

    private static byte[] unknown(String... rows) {
        byte[] out = new byte[Disease.SIZE * Disease.SIZE];
        for (int i = 0; i < out.length; i++) {
            char c = rows[i / Disease.SIZE].charAt(i % Disease.SIZE);
            out[i] = (byte) (c == '.' ? 0 : c - '0');
        }
        return out;
    }

    private boolean drawn(GuiGraphics g, int x, int y, int alpha) {
        Disease d = Diseases.get(slot);
        if (d != null && !br.com.bobeffects.Diagnosis.shown(slot)) {
            draw(g, UNKNOWN, x, y, 18, alpha);
            return true;
        }
        boolean any = false;
        if (d != null) for (byte b : d.icon()) any |= b != 0;
        // sem desenho, fica o ícone padrão
        if (any) draw(g, d.icon(), x, y, 18, alpha);
        return any;
    }

    @Override
    public boolean renderInventoryIcon(MobEffectInstance i, EffectRenderingInventoryScreen<?> screen, GuiGraphics g, int x, int y, int z) {
        return drawn(g, x, y + 7, 255);
    }

    @Override
    public boolean renderGuiIcon(MobEffectInstance i, Gui gui, GuiGraphics g, int x, int y, float z, float alpha) {
        return drawn(g, x + 3, y + 3, Math.max(8, Math.min(255, (int) (alpha * 255))));
    }
}
