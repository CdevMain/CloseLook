package br.com.closelook.client.lab;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;

/** O número da tela dos aparelhos: a porcentagem do trabalho, ou "OK" quando está pronto. */
public final class LabScreenText {
    private static final int GREEN = 0xFF50F08C, READY = 0xFF60C8FF;

    private LabScreenText() {
    }

    /**
     * Desenha centrado em ({@code x}, {@code y}) na face da frente em {@code z}, cabendo em {@code w} x {@code h}; tudo em
     * 1/16 de bloco, com a origem no meio do bloco e o aparelho já virado para o lado dele. Nada se {@code percent} é negativo.
     */
    public static void draw(PoseStack pose, MultiBufferSource buffers, int percent, float x, float y, float z, float w, float h) {
        if (percent < 0) return;
        Font font = Minecraft.getInstance().font;
        String text = percent >= 100 ? "OK" : percent + "%";
        pose.pushPose();
        pose.translate(x / 16f - 0.5f, y / 16f, z / 16f - 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        float k = Math.min(h / 16f / 8f, w / 16f / Math.max(1, font.width(text)));
        pose.scale(k, -k, k);
        font.drawInBatch(text, -font.width(text) / 2f, -4f, percent >= 100 ? READY : GREEN, false, pose.last().pose(), buffers,
                Font.DisplayMode.POLYGON_OFFSET, 0, 0xF000F0);
        pose.popPose();
    }
}
