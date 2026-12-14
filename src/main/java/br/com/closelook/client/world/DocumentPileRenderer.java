package br.com.closelook.client.world;

import br.com.closelook.entity.DocumentPileEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Random;

/**
 * Pilha de papéis deitados. Cada folha usa a própria semente para variar rotação, posição,
 * deslocamento e textura, como documentos espalhados numa mesa.
 */
public class DocumentPileRenderer extends EntityRenderer<DocumentPileEntity> {
    public DocumentPileRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(DocumentPileEntity e, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!StaticMeshes.submit(pose, e, light, e.display(), null, 0, (p, b, l) -> draw(e, p, b, l))) draw(e, pose, buffers, light);
        super.render(e, yaw, pt, pose, buffers, light);
    }

    private static void draw(DocumentPileEntity e, PoseStack pose, MultiBufferSource buffers, int light) {
        List<CompoundTag> sheets = e.display();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-e.getYRot()));
        for (int i = 0; i < sheets.size(); i++) {
            CompoundTag s = sheets.get(i);
            pose.pushPose();
            boolean book = br.com.closelook.world.PileLayout.isBook(s);
            // Livros ficam mais alinhados (giram menos) e têm volume; papéis ficam quase planos.
            float[] pl = e.place(i);
            pose.translate(pl[0], pl[3], pl[1]);
            pose.mulPose(Axis.YP.rotationDegrees(pl[2]));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            if (br.com.closelook.world.PileLayout.isLetter(s))
                PaperRender.drawLetterBox(pose, buffers, light, s, 0.8f, br.com.closelook.world.PileLayout.LETTER);
            else if (book) PaperRender.drawBook(pose, buffers, light, s, e.getUUID(), 0.8f, br.com.closelook.world.PileLayout.BOOK);
            else PaperRender.draw(pose, buffers, light, s, e.getUUID(), 0.8f, false);
            pose.popPose();
        }
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(DocumentPileEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
