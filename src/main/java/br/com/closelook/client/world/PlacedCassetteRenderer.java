package br.com.closelook.client.world;

import br.com.closelook.entity.PlacedCassetteEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;

/** Fita deitada: o próprio modelo do item (com as cores do tingimento e do rolo), plano sobre a superfície. */
public class PlacedCassetteRenderer extends EntityRenderer<PlacedCassetteEntity> {
    public PlacedCassetteRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(PlacedCassetteEntity e, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        if (e.stack().isEmpty()) {
            StaticMeshes.moving(e);
            return;
        }
        // a comida de outro mod com desenho próprio pode se mexer: fica no jeito comum
        if (animated(e.stack())) StaticMeshes.moving(e);
        else if (StaticMeshes.submit(pose, e, light, e.stack(), e.stack().getTag(), 0, (p, b, l) -> draw(e, p, b, l))) {
            super.render(e, yaw, pt, pose, buffers, light);
            return;
        }
        draw(e, pose, buffers, light);
        super.render(e, yaw, pt, pose, buffers, light);
    }

    private static boolean animated(net.minecraft.world.item.ItemStack s) {
        if (!(s.getItem() instanceof br.com.closelook.item.TablewareItem)) return false;
        return WorldBatch.read(s, "animated", x -> {
            var in = br.com.closelook.world.Drink.contents(x);
            return !in.isEmpty() && Minecraft.getInstance().getItemRenderer().getModel(in, null, null, 0).isCustomRenderer();
        });
    }

    private void draw(PlacedCassetteEntity e, PoseStack pose, MultiBufferSource buffers, int light) {
        if (e.stack().getItem() instanceof br.com.closelook.item.TablewareItem || e.stack().getItem() instanceof br.com.closelook.item.CigarItem
                || e.stack().getItem() instanceof br.com.closelook.item.LiquorItem) {
            TablewareRender.render(e, pose, buffers, light);
            return;
        }
        if (br.com.closelook.money.Money.piles(e.stack())) {
            br.com.closelook.client.money.MoneyClient.pile(e, pose, buffers, light);
            return;
        }
        if (DeskRender.handles(e.stack())) {
            DeskRender.render(e, pose, buffers, light);
            return;
        }
        if (e.stack().getItem() instanceof br.com.closelook.item.DrinkwareItem cup) {
            renderDrinkware(e, cup.kind, pose, buffers, light);
            return;
        }
        pose.pushPose();
        pose.translate(0, 0.02, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-e.getYRot()));
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.scale(0.5f, 0.5f, 0.5f);
        Minecraft.getInstance().getItemRenderer().renderStatic(e.stack(), ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY,
                pose, buffers, e.level(), e.getId());
        pose.popPose();
    }

    private static final java.util.Map<br.com.closelook.item.DrinkwareItem.Kind, ResourceLocation> MODELS = new java.util.EnumMap<>(br.com.closelook.item.DrinkwareItem.Kind.class);

    public static ResourceLocation worldModel(br.com.closelook.item.DrinkwareItem.Kind k) {
        return br.com.closelook.CloseLook.id("block/" + k.id);
    }

    /** Raio interno, fundo e altura do líquido (em 1/16 de bloco) de cada recipiente. */
    private static float[] liquidShape(br.com.closelook.item.DrinkwareItem.Kind k) {
        return switch (k) {
            case GLASS -> new float[]{1.25f, 0.6f, 4.2f};
            case MUG -> new float[]{1.6f, 0.6f, 3.9f};
            case WINE -> new float[]{1.3f, 4.2f, 6.3f};
            case ESPRESSO -> new float[]{1.0f, 1.0f, 2.6f};
            case WHISKY -> new float[]{1.85f, 1.2f, 2.6f};
        };
    }

    private static final ResourceLocation LIQUID = br.com.closelook.CloseLook.id("textures/entity/drink_liquid.png");

    /** Copo/xícara/taça na mesa: o modelo 3D e, por dentro, o líquido (ou o resto seco) com a cor da bebida. */
    private void renderDrinkware(PlacedCassetteEntity e, br.com.closelook.item.DrinkwareItem.Kind kind, PoseStack pose,
                                 MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-e.getYRot()));
        pose.translate(-0.5, 0.002, -0.5);
        var mc = Minecraft.getInstance();
        var model = mc.getModelManager().getModel(MODELS.computeIfAbsent(kind, PlacedCassetteRenderer::worldModel));
        TablewareRender.shaded(pose, buffers, model, 1f, 1f, 1f, light);
        int color = WorldBatch.read(e.stack(), "liquid", DrinkColor::liquid);
        float[] sh = liquidShape(kind);
        float y, alpha;
        if (color != -1) {
            y = sh[2];
            alpha = 0.9f;
        } else {
            color = WorldBatch.read(e.stack(), "residue", DrinkColor::residue);
            y = sh[1] + 0.15f;
            alpha = 0.55f;
        }
        if (color != -1) {
            float r = sh[0] / 16f, cy = y / 16f;
            var vc = WorldBatch.buffer(WorldBatch.INSIDE, buffers, net.minecraft.client.renderer.RenderType.entityTranslucent(LIQUID));
            var m = pose.last().pose();
            var n = pose.last().normal();
            int cr = (color >> 16) & 0xFF, cg = (color >> 8) & 0xFF, cb = color & 0xFF, ca = (int) (alpha * 255);
            float[][] v = {{0.5f - r, 0.5f - r, 0, 0}, {0.5f - r, 0.5f + r, 0, 1}, {0.5f + r, 0.5f + r, 1, 1}, {0.5f + r, 0.5f - r, 1, 0}};
            for (float[] p : v)
                vc.vertex(m, p[0], cy, p[1]).color(cr, cg, cb, ca).uv(p[2], p[3]).overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light).normal(n, 0, 1, 0).endVertex();
        }
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(PlacedCassetteEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
