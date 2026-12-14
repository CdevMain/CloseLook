package br.com.closelook.client.carry;

import br.com.closelook.carry.Carry;
import br.com.closelook.carry.CaseItem;
import br.com.closelook.carry.MetalShelfBlock;
import br.com.closelook.carry.MetalShelfBlockEntity;
import br.com.closelook.client.world.StaticMeshes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** O que está exposto na prateleira: as caixas inteiras; o resto em até três cópias, conforme a quantidade. */
public final class MetalShelfRenderer implements BlockEntityRenderer<MetalShelfBlockEntity> {
    @Override
    public int getViewDistance() {
        return 48;
    }

    @Override
    public void render(MetalShelfBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        boolean still = true, any = false;
        for (int i = 0; i < MetalShelfBlock.SLOTS; i++) {
            ItemStack s = be.item(i);
            any |= !s.isEmpty();
            still &= s.isEmpty() || s.getItem() instanceof CaseItem
                    || !s.hasFoil() && !Minecraft.getInstance().getItemRenderer().getModel(s, null, null, 0).isCustomRenderer();
        }
        if (!any) {
            StaticMeshes.moving(be);
            return;
        }
        int key = be.version * 31 + be.getBlockState().getValue(MetalShelfBlock.FACING).ordinal();
        if (!still) StaticMeshes.moving(be);
        else if (StaticMeshes.submit(pose, be, light, be, null, key, (p, b, l) -> draw(be, p, b, l))) return;
        draw(be, pose, buffers, light);
    }

    private static void draw(MetalShelfBlockEntity be, PoseStack pose, MultiBufferSource buffers, int light) {
        var mc = Minecraft.getInstance();
        boolean near = br.com.closelook.client.world.Detail.within(be.getBlockPos(), 20);
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - be.getBlockState().getValue(MetalShelfBlock.FACING).toYRot()));
        pose.translate(-0.5, 0, -0.5);
        for (int i = 0; i < MetalShelfBlock.SLOTS; i++) {
            ItemStack s = be.item(i);
            if (s.isEmpty()) continue;
            float x = 12.6f - i % MetalShelfBlock.COLUMNS * 4.6f, y = MetalShelfBlock.FLOOR[i / (MetalShelfBlock.COLUMNS * MetalShelfBlock.LEVELS)] + be.height(i);
            pose.pushPose();
            pose.translate(x / 16f, y / 16f, 0);
            if (s.getItem() instanceof CaseItem c) {
                // de ponta para a frente, compridas, como num depósito
                pose.translate(0, 0, 9.4f / 16f);
                if (c.kind.locks) pose.scale(0.4f, 0.4f, 0.62f);
                else pose.scale(0.43f, 0.43f, 0.7f);
                pose.mulPose(Axis.YP.rotationDegrees(90));
                pose.translate(-0.5, 0, -0.5);
                CaseRenderer.item(s, pose, buffers, light);
            } else {
                // uma fila para o fundo, conforme a quantidade
                int n = s.getCount() == 1 || !near ? 1 : s.getCount() <= 16 ? 2 : 3;
                boolean solid = mc.getItemRenderer().getModel(s, mc.level, null, 0).isGui3d();
                float k = solid ? 0.4f : 0.2f;
                for (int j = n - 1; j >= 0; j--) {
                    pose.pushPose();
                    // o modelo do item fica centrado: sobe metade da altura dele (blocos, na pose de moldura, têm meio bloco)
                    pose.translate(0, k * (solid ? 0.25f : 0.5f), (6.6f + j * 3.3f) / 16f);
                    if (!solid) pose.mulPose(Axis.XP.rotationDegrees(8));
                    pose.mulPose(Axis.YP.rotationDegrees(solid ? 180 : 0));
                    pose.scale(k, k, k);
                    mc.getItemRenderer().renderStatic(s, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, mc.level, i);
                    pose.popPose();
                }
            }
            pose.popPose();
        }
        pose.popPose();
    }
}
