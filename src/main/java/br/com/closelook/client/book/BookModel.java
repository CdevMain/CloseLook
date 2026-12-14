package br.com.closelook.client.book;

import br.com.closelook.CloseLook;
import br.com.closelook.client.document.ClientImages;
import br.com.closelook.client.world.WorldBatch;
import br.com.closelook.item.RealBookItem;
import br.com.closelook.world.ShelfBooks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * O livro em 3D, montado na hora: duas capas duras (a da frente com a imagem verdadeira), lombada com o título, miolo com
 * a espessura de acordo com o número de folhas e a ponta das fitas dos marcadores.
 */
public final class BookModel {
    private static final ResourceLocation LEATHER = CloseLook.id("textures/entity/book/leather.png"), PAGES = CloseLook.id("textures/entity/book/pages.png");
    private static final float BOARD = 0.35f / 16f, IN = 0.35f / 16f;
    /** Altura do livro, em blocos. */
    public static final float HEIGHT = 0.5f;
    private static BlockEntityWithoutLevelRenderer renderer;

    private BookModel() {
    }

    public static BlockEntityWithoutLevelRenderer itemRenderer() {
        if (renderer == null) {
            Minecraft mc = Minecraft.getInstance();
            renderer = new BlockEntityWithoutLevelRenderer(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels()) {
                @Override
                public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
                    pose.pushPose();
                    pose.translate(0.5, 0.5, 0.5);
                    pose.scale(1.6f, 1.6f, 1.6f);
                    draw(stack, pose, buffers, light, overlay);
                    pose.popPose();
                }
            };
        }
        return renderer;
    }

    public static float thickness(ItemStack s) {
        if (!(s.getItem() instanceof RealBookItem)) return ShelfBooks.thickness(s) / ShelfBooks.height(s) * HEIGHT;
        return Math.max(1.0f, Math.min(2.6f, 0.9f + RealBookItem.pages(s) / 330f)) / 16f;
    }

    /** Deitado na mesa, com a capa para cima e o título virado para quem o colocou. */
    public static void lying(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(0, thickness(s) / 2 + 0.001f, 0);
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        draw(s, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    /** Livro em pé, centrado na origem, capa para +Z e lombada em -X. */
    public static void draw(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        draw(s, pose, buffers, light, overlay, true);
    }

    private static void draw(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light, int overlay, boolean face) {
        body(s, pose, buffers, light, overlay);
        pages(s, pose, buffers, light, overlay);
        if (face) front(s, pose, buffers, light, overlay);
        spine(s, pose, buffers, light);
    }

    /** Capas, lombada e a ponta das fitas dos marcadores. */
    static void body(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        float h = HEIGHT / 2, w = HEIGHT * ShelfBooks.aspect(s) / 2, d = thickness(s) / 2;
        int color = BookLook.color(s);
        Quads q = new Quads(pose, WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entityCutoutNoCull(LEATHER)), light, overlay);
        q.box(-w, -h, d - BOARD, w, h, d, color, 1f);
        q.box(-w, -h, -d, w, h, -d + BOARD, color, 1f);
        q.box(-w - BOARD * 0.6f, -h, -d, -w + BOARD * 0.6f, h, d, color, 1f);
        int n = Math.min(5, RealBookItem.bookmarks(s));
        int[] ribbon = {0xB03030, 0x2F6FA8, 0x3E8E4A, 0xC08A2E, 0x7A4AA0};
        // muitas fitas: ficam mais juntas, para caberem na largura do livro
        float gap = Math.min(1f, (w * 32 - 2.8f) / Math.max(1, n - 1));
        for (int i = 0; i < n; i++) {
            float x = w - (2.2f + i * gap) / 16f, z = (i - n / 2f) * d * 0.3f;
            q.box(x, h - IN, z, x + 0.6f / 16f, h + 0.5f / 16f, z + 0.1f / 16f, ribbon[i], 1.1f);
        }
    }

    /** De longe: um bloco só, da cor da capa. */
    static void block(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        float h = HEIGHT / 2, w = HEIGHT * ShelfBooks.aspect(s) / 2, d = thickness(s) / 2;
        new Quads(pose, WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entityCutoutNoCull(LEATHER)), light, overlay).box(-w - BOARD * 0.6f, -h, -d, w, h, d, BookLook.color(s), 1f, FRONT | BACK | SPINE | TOP);
    }

    static void pages(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        float h = HEIGHT / 2, w = HEIGHT * ShelfBooks.aspect(s) / 2, d = thickness(s) / 2;
        new Quads(pose, WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entityCutoutNoCull(PAGES)), light, overlay)
                .box(-w + BOARD * 0.5f, -h + IN, -d + BOARD, w - IN, h - IN, d - BOARD, 0xFFFFFF, 1f);
    }

    /** A capa da frente: a imagem verdadeira, o friso do livro em branco ou, sem imagem, o título. */
    static void front(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        float h = HEIGHT / 2, w = HEIGHT * ShelfBooks.aspect(s) / 2, d = thickness(s) / 2;
        String cover = RealBookItem.cover(s);
        ClientImages.Entry e = cover.isEmpty() ? null : ClientImages.get(cover, null);
        if (e != null && e.state == ClientImages.State.READY && e.texture != null) {
            new Quads(pose, WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entityCutoutNoCull(e.texture)), light, overlay).face(-w, -h, w, h, d + 0.0008f);
        } else if (RealBookItem.isBlank(s)) {
            Quads c = new Quads(pose, WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entityCutoutNoCull(LEATHER)), light, overlay);
            float m = 0.8f / 16f, t = 0.12f / 16f, z = d + 0.0008f;
            c.box(-w + m, h - m - t, d, w - m, h - m, z, 0xD9B56A, 1.2f);
            c.box(-w + m, -h + m, d, w - m, -h + m + t, z, 0xD9B56A, 1.2f);
            c.box(-w + m, -h + m, d, -w + m + t, h - m, z, 0xD9B56A, 1.2f);
            c.box(w - m - t, -h + m, d, w - m, h - m, z, 0xD9B56A, 1.2f);
        } else if (s.getItem() instanceof RealBookItem) {
            title(s, pose, buffers, light, w * 2 - 1.2f / 16f, 0, h * 0.35f, d + 0.001f, false);
        }
    }

    static void spine(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light) {
        float w = HEIGHT * ShelfBooks.aspect(s) / 2;
        float x = -w - BOARD * 0.6f;
        boolean real = s.getItem() instanceof RealBookItem;
        if (!real) {
            // fichário: etiqueta branca e o furo de puxar; os outros, dois frisos (dourados se encantado)
            Quads q = new Quads(pose, WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entityCutoutNoCull(LEATHER)), light, OverlayTexture.NO_OVERLAY);
            float d = thickness(s) / 2, h = HEIGHT / 2, u = 1 / 16f, out = x - 0.0006f;
            if (ShelfBooks.isBinder(s)) {
                q.box(out, -h * 0.3f, -d * 0.7f, x, h * 0.85f, d * 0.7f, 0xF4EFE2, 1f, SPINE);
                q.box(out, -h * 0.72f, -d * 0.42f, x, -h * 0.72f + d * 0.84f, d * 0.42f, 0xB9BEC4, 1.1f, SPINE);
                q.box(out - 0.0004f, -h * 0.72f + d * 0.2f, -d * 0.22f, x, -h * 0.72f + d * 0.64f, d * 0.22f, 0x1E1B18, 1f, SPINE);
                title(s, pose, buffers, light, h * 1.1f, out - 0.001f, h * 0.275f, 0, true);
                return;
            }
            int band = s.hasFoil() ? 0xE8C35A : BookLook.lighter(BookLook.color(s));
            for (int i = -1; i <= 1; i += 2) q.box(out, i * h * 0.76f - 0.18f * u, -d, x, i * h * 0.76f + 0.18f * u, d, band, 1f, SPINE);
            title(s, pose, buffers, light, h * 1.36f, out - 0.001f, 0, 0, true);
            return;
        }
        if (!RealBookItem.isBlank(s)) title(s, pose, buffers, light, HEIGHT - 1.2f / 16f, x - 0.001f, 0, 0, true);
    }

    /** Título gravado em dourado: na lombada (de lado) ou na capa sem imagem. */
    private static void title(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light, float room, float x, float y, float z, boolean spine) {
        Font font = Minecraft.getInstance().font;
        buffers = WorldBatch.layer(WorldBatch.TEXT, buffers);
        float per = spine ? thickness(s) * 0.55f / 9f : 0.0042f;
        String t = WorldBatch.read(s, spine ? "spine" : "front", i -> font.plainSubstrByWidth(i.getHoverName().getString(), (int) (room / per)));
        pose.pushPose();
        pose.translate(x, y, z);
        if (spine) {
            pose.mulPose(Axis.YP.rotationDegrees(-90));
            pose.mulPose(Axis.ZP.rotationDegrees(-90));
        }
        pose.scale(per, -per, per);
        // letra escura em capa clara, dourada em capa escura
        int c = ShelfBooks.isBinder(s) ? 0xFFFFFF : BookLook.color(s), bright = (c >> 16 & 255) * 3 + (c >> 8 & 255) * 6 + (c & 255);
        font.drawInBatch(t, -font.width(t) / 2f, -4f, bright > 1300 ? 0xFF4A3018 : 0xFFE8C878, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        pose.popPose();
    }

    /** Faces de uma caixa, para não mandar à placa de vídeo o que fica escondido. */
    private static final int FRONT = 1, BACK = 2, EDGE = 4, SPINE = 8, TOP = 16, BOTTOM = 32, ALL = 63;

    /** Na estante, encostado nos vizinhos: só lombada, topo e as capas (aparecem na folga entre dois livros). */
    static void shelvedBody(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        float h = HEIGHT / 2, w = HEIGHT * ShelfBooks.aspect(s) / 2, d = thickness(s) / 2;
        int color = BookLook.color(s);
        Quads q = new Quads(pose, WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entityCutoutNoCull(LEATHER)), light, overlay);
        q.box(-w, -h, d - BOARD, w, h, d, color, 1f, FRONT | TOP);
        q.box(-w, -h, -d, w, h, -d + BOARD, color, 1f, BACK | TOP);
        q.box(-w - BOARD * 0.6f, -h, -d, -w + BOARD * 0.6f, h, d, color, 1f, SPINE | TOP | FRONT | BACK);
    }

    static void shelvedPages(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        float h = HEIGHT / 2, w = HEIGHT * ShelfBooks.aspect(s) / 2, d = thickness(s) / 2;
        new Quads(pose, WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entityCutoutNoCull(PAGES)), light, overlay)
                .box(-w + BOARD * 0.5f, -h + IN, -d + BOARD, w - IN, h - IN, d - BOARD, 0xFFFFFF, 1f, TOP);
    }

    private static final class Quads {
        private final VertexConsumer vc;
        private final org.joml.Matrix4f m;
        private final org.joml.Matrix3f n;
        private final int light, overlay;

        Quads(PoseStack pose, VertexConsumer vc, int light, int overlay) {
            this.vc = vc;
            m = pose.last().pose();
            n = pose.last().normal();
            this.light = light;
            this.overlay = overlay;
        }

        /** Quatro cantos (x, y, z, u, v) de uma face de normal {@code n}. */
        private void quad(int rgb, float k, float nx, float ny, float nz, float... p) {
            float r = Math.min(1, (rgb >> 16 & 255) * k / 255f), g = Math.min(1, (rgb >> 8 & 255) * k / 255f), b = Math.min(1, (rgb & 255) * k / 255f);
            float x = n.m00() * nx + n.m10() * ny + n.m20() * nz, y = n.m01() * nx + n.m11() * ny + n.m21() * nz, z = n.m02() * nx + n.m12() * ny + n.m22() * nz;
            for (int i = 0; i < 20; i += 5)
                vc.vertex(m.m00() * p[i] + m.m10() * p[i + 1] + m.m20() * p[i + 2] + m.m30(), m.m01() * p[i] + m.m11() * p[i + 1] + m.m21() * p[i + 2] + m.m31(),
                        m.m02() * p[i] + m.m12() * p[i + 1] + m.m22() * p[i + 2] + m.m32(), r, g, b, 1, p[i + 3], p[i + 4], overlay, light, x, y, z);
        }

        void face(float x0, float y0, float x1, float y1, float z) {
            quad(0xFFFFFF, 1, 0, 0, 1, x0, y0, z, 0, 1, x1, y0, z, 1, 1, x1, y1, z, 1, 0, x0, y1, z, 0, 0);
        }

        void box(float x0, float y0, float z0, float x1, float y1, float z1, int c, float k) {
            box(x0, y0, z0, x1, y1, z1, c, k, ALL);
        }

        void box(float x0, float y0, float z0, float x1, float y1, float z1, int c, float k, int faces) {
            if ((faces & FRONT) != 0) quad(c, k, 0, 0, 1, x0, y0, z1, 0, 1, x1, y0, z1, 1, 1, x1, y1, z1, 1, 0, x0, y1, z1, 0, 0);
            if ((faces & BACK) != 0) quad(c, k * 0.9f, 0, 0, -1, x1, y0, z0, 0, 1, x0, y0, z0, 1, 1, x0, y1, z0, 1, 0, x1, y1, z0, 0, 0);
            // lados: u acompanha a espessura (as folhas do miolo são riscos verticais na textura)
            if ((faces & EDGE) != 0) quad(c, k * 0.85f, 1, 0, 0, x1, y0, z1, 0, 1, x1, y0, z0, 1, 1, x1, y1, z0, 1, 0, x1, y1, z1, 0, 0);
            if ((faces & SPINE) != 0) quad(c, k * 0.85f, -1, 0, 0, x0, y0, z0, 0, 1, x0, y0, z1, 1, 1, x0, y1, z1, 1, 0, x0, y1, z0, 0, 0);
            if ((faces & TOP) != 0) quad(c, k * 0.95f, 0, 1, 0, x0, y1, z1, 0, 1, x1, y1, z1, 0, 0, x1, y1, z0, 1, 0, x0, y1, z0, 1, 1);
            if ((faces & BOTTOM) != 0) quad(c, k * 0.7f, 0, -1, 0, x0, y0, z0, 0, 1, x1, y0, z0, 0, 0, x1, y0, z1, 1, 0, x0, y0, z1, 1, 1);
        }
    }
}
