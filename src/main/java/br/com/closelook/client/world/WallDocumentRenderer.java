package br.com.closelook.client.world;

import br.com.closelook.entity.WallDocumentEntity;
import br.com.closelook.world.WallLayout;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Papéis presos na parede: encostados na face do bloco, espalhados conforme {@link WallLayout}, com o título escrito. */
public class WallDocumentRenderer extends EntityRenderer<WallDocumentEntity> {
    public WallDocumentRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(WallDocumentEntity e, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        List<CompoundTag> sheets = e.displays();
        for (int i = 0; i < sheets.size(); i++) {
            CompoundTag sheet = sheets.get(i);
            if (!sheet.hasUUID("doc")) continue;
            pose.pushPose();
            pose.mulPoseMatrix(WallLayout.local(e.getYRot(), sheets, i));
            PaperRender.draw(pose, buffers, light, sheet, e.getUUID(), 1f, true);
            pose.popPose();
        }
        super.render(e, yaw, pt, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(WallDocumentEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
