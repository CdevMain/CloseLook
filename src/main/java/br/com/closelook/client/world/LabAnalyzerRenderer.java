package br.com.closelook.client.world;

import br.com.closelook.block.LabAnalyzerBlock;
import br.com.closelook.block.LabAnalyzerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;

/** Escreve na telinha da frente do analisador a porcentagem da análise (ou "OK" quando o laudo está pronto). */
public class LabAnalyzerRenderer implements BlockEntityRenderer<LabAnalyzerBlockEntity> {
    private static final int GREEN = 0xFF50F08C, READY = 0xFF60C8FF;
    private final Font font;

    public LabAnalyzerRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    @Override
    public void render(LabAnalyzerBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        int pct = be.percent();
        if (pct < 0) return;
        Direction facing = be.getBlockState().hasProperty(LabAnalyzerBlock.FACING) ? be.getBlockState().getValue(LabAnalyzerBlock.FACING) : Direction.NORTH;
        int rot = switch (facing) {
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
        String text = pct >= 100 ? "OK" : pct + "%";
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-rot));
        // Centro da tela do modelo (x 3..9, y 4.5..8, frente em z 2.6, em pixels), um pouco à frente dela.
        pose.translate(6 / 16f - 0.5f, 6.25f / 16f, 2.58f / 16f - 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        float k = Math.min(2.4f / 16f / 8f, 5.4f / 16f / Math.max(1, font.width(text)));
        pose.scale(k, -k, k);
        font.drawInBatch(text, -font.width(text) / 2f, -4f, pct >= 100 ? READY : GREEN, false, pose.last().pose(), buffers,
                Font.DisplayMode.POLYGON_OFFSET, 0, 0xF000F0);
        pose.popPose();
    }
}
