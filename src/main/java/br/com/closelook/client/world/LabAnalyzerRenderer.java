package br.com.closelook.client.world;

import br.com.closelook.block.LabAnalyzerBlock;
import br.com.closelook.block.LabAnalyzerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;

/** Escreve na telinha da frente do analisador a porcentagem da análise (ou "OK" quando o laudo está pronto). */
public class LabAnalyzerRenderer implements BlockEntityRenderer<LabAnalyzerBlockEntity> {
    public LabAnalyzerRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public int getViewDistance() {
        return 24;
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
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-rot));
        // Centro da tela do modelo (x 3..9, y 4.5..8, frente em z 2.6, em pixels), um pouco à frente dela.
        br.com.closelook.client.lab.LabScreenText.draw(pose, buffers, pct, 6f, 6.25f, 2.58f, 5.4f, 2.4f);
        pose.popPose();
    }
}
