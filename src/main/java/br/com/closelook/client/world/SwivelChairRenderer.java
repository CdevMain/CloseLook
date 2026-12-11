package br.com.closelook.client.world;

import br.com.closelook.CloseLook;
import br.com.closelook.block.SwivelChairBlock;
import br.com.closelook.block.SwivelChairBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.model.data.ModelData;

/** Desenha o assento da cadeira (modelo {@code block/<cadeira>_seat}) girado em torno do centro do bloco. */
public class SwivelChairRenderer implements BlockEntityRenderer<SwivelChairBlockEntity> {
    public SwivelChairRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    public static ResourceLocation seatModel(SwivelChairBlock.Style style) {
        return CloseLook.id("block/" + style.id + "_seat");
    }

    @Override
    public void render(SwivelChairBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!(be.getBlockState().getBlock() instanceof SwivelChairBlock chair)) return;
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(seatModel(chair.style));
        float yaw = be.yaw();
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        // O assento do modelo olha para o norte (yaw 180).
        pose.mulPose(Axis.YP.rotationDegrees(180f - yaw));
        pose.translate(-0.5, 0, -0.5);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()),
                be.getBlockState(), model, 1f, 1f, 1f, light, overlay, ModelData.EMPTY, RenderType.cutout());
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(SwivelChairBlockEntity be) {
        return true;
    }
}
