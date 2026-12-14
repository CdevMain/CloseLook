package br.com.closelook.client.world;

import br.com.closelook.CloseLook;
import br.com.closelook.entity.PhotoFrameEntity;
import br.com.closelook.world.FrameLayout;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Moldura de madeira com fundo de feltro; as fotos são desenhadas pelo {@link PaperRender}, cada uma na sua célula. */
public class PhotoFrameRenderer extends EntityRenderer<PhotoFrameEntity> {
    public static final ResourceLocation WOOD = CloseLook.id("textures/entity/photo_frame_wood.png");
    public static final ResourceLocation BACK = CloseLook.id("textures/entity/photo_frame_back.png");

    public PhotoFrameRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(PhotoFrameEntity e, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!StaticMeshes.submit(pose, e, light, e.displays(), null, 0, (p, b, l) -> draw(e, p, b, l))) draw(e, pose, buffers, light);
        super.render(e, yaw, pt, pose, buffers, light);
    }

    private static void draw(PhotoFrameEntity e, PoseStack pose, MultiBufferSource buffers, int light) {
        boolean wall = e.isWall();
        pose.pushPose();
        pose.mulPoseMatrix(FrameLayout.frame(e.getYRot(), wall));
        CompoundTag[] photos = e.displays();
        if (wall) {
            float hw = FrameLayout.wallOuterW() / 2, hh = FrameLayout.wallOuterH() / 2, b = FrameLayout.WALL_BORDER, d = FrameLayout.WALL_DEPTH;
            drawFrame(pose, buffers, light, hw, hh, b, d);
            // divisórias finas entre as células
            VertexConsumer w = WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entitySolid(WOOD));
            box(pose, w, -0.012f, -hh + b, -d * 0.6f, 0.012f, hh - b, -0.004f, light);
            box(pose, w, -hw + b, -0.012f, -d * 0.6f, hw - b, 0.012f, -0.004f, light);
            for (int i = 0; i < photos.length; i++) {
                if (photos[i] == null) continue;
                float[] c = FrameLayout.wallCell(i);
                pose.pushPose();
                pose.translate(c[0], c[1], -0.006f);
                PaperRender.draw(pose, buffers, light, photos[i], e.getUUID(), FrameLayout.WALL_SCALE, false);
                pose.popPose();
            }
        } else {
            float hw = FrameLayout.deskOuterW() / 2, hh = FrameLayout.deskOuterH() / 2, b = FrameLayout.DESK_BORDER, d = FrameLayout.DESK_DEPTH;
            drawFrame(pose, buffers, light, hw, hh, b, d);
            // pé de apoio atrás
            pose.pushPose();
            pose.translate(0, -hh * 0.2f, d);
            pose.mulPose(Axis.XP.rotationDegrees(-22));
            box(pose, WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entitySolid(WOOD)), -0.03f, -hh * 0.85f, 0, 0.03f, 0, 0.012f, light);
            pose.popPose();
            if (photos.length > 0 && photos[0] != null) {
                pose.pushPose();
                pose.translate(0, 0, -0.004f);
                PaperRender.draw(pose, buffers, light, photos[0], e.getUUID(), FrameLayout.DESK_SCALE, false);
                pose.popPose();
            }
        }
        pose.popPose();
    }

    /** Fundo de feltro e as quatro réguas da moldura (a frente fica em z = -d). */
    private static void drawFrame(PoseStack pose, MultiBufferSource buffers, int light, float hw, float hh, float b, float d) {
        box(pose, WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entitySolid(BACK)), -hw + b, -hh + b, -0.001f, hw - b, hh - b, d * 0.5f, light);
        VertexConsumer w = WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entitySolid(WOOD));
        box(pose, w, -hw, hh - b, -d, hw, hh, d, light);
        box(pose, w, -hw, -hh, -d, hw, -hh + b, d, light);
        box(pose, w, -hw, -hh + b, -d, -hw + b, hh - b, d, light);
        box(pose, w, hw - b, -hh + b, -d, hw, hh - b, d, light);
    }

    static void box(PoseStack pose, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float u = Math.max(x1 - x0, 0.0001f) * 4, v = Math.max(y1 - y0, 0.0001f) * 4, w = Math.max(z1 - z0, 0.0001f) * 4;
        // frente (-Z) e trás (+Z)
        face(vc, m, n, light, 0, 0, -1, u, v, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0);
        face(vc, m, n, light, 0, 0, 1, u, v, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        // laterais
        face(vc, m, n, light, -1, 0, 0, w, v, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        face(vc, m, n, light, 1, 0, 0, w, v, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1);
        // cima e baixo
        face(vc, m, n, light, 0, 1, 0, u, w, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        face(vc, m, n, light, 0, -1, 0, u, w, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
    }

    private static void face(VertexConsumer vc, Matrix4f m, Matrix3f n, int light, float nx, float ny, float nz, float us, float vs,
                             float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
        us = Math.min(us, 1);
        vs = Math.min(vs, 1);
        put(vc, m, n, light, nx, ny, nz, ax, ay, az, 0, vs);
        put(vc, m, n, light, nx, ny, nz, bx, by, bz, us, vs);
        put(vc, m, n, light, nx, ny, nz, cx, cy, cz, us, 0);
        put(vc, m, n, light, nx, ny, nz, dx, dy, dz, 0, 0);
    }

    private static void put(VertexConsumer vc, Matrix4f m, Matrix3f n, int light, float nx, float ny, float nz, float x, float y, float z, float u, float v) {
        vc.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(PhotoFrameEntity e) {
        return WOOD;
    }
}
