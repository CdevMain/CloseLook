package br.com.closelook.client.world;

import br.com.closelook.CloseLook;
import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.item.CigarItem;
import br.com.closelook.item.TablewareItem;
import br.com.closelook.item.TablewareItem.Kind;
import br.com.closelook.world.Drink;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.model.data.ModelData;

/**
 * Louça na mesa: o modelo 3D de cada peça ({@code models/block/<id>.json}, editável no Blockbench) e o que está nela —
 * comida no prato/pote, resto seco, flor no vaso, suco na jarra (altura pelas doses), charutos na caixa, bitucas no
 * cinzeiro. O guardanapo é tingido pela cor dele.
 */
public final class TablewareRender {
    public static final String[] EXTRA_MODELS = {"cigar_lying", "cigar_butt_lying", "cigar_box_closed"};
    private static final ResourceLocation LIQUID = CloseLook.id("textures/entity/drink_liquid.png");

    private TablewareRender() {
    }

    public static String bottleModel(br.com.closelook.item.LiquorItem.Liquor l) {
        return l.id + "_bottle";
    }

    /** Caixa de líquido centrada (meia largura {@code half}, de {@code y0} a {@code y1}; tudo em 1/16 de bloco). */
    private static void box(PoseStack pose, MultiBufferSource buffers, int light, int color, float half, float y0, float y1, float alpha) {
        float a = 0.5f - half / 16f, b = 0.5f + half / 16f, lo = y0 / 16f, hi = y1 / 16f;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(LIQUID));
        var m = pose.last().pose();
        var n = pose.last().normal();
        int cr = (color >> 16) & 0xFF, cg = (color >> 8) & 0xFF, cb = color & 0xFF, ca = (int) (alpha * 255);
        float[][][] faces = {
                {{a, hi, a}, {a, hi, b}, {b, hi, b}, {b, hi, a}, {0, 1, 0}},
                {{a, lo, a}, {b, lo, a}, {b, lo, b}, {a, lo, b}, {0, -1, 0}},
                {{a, lo, a}, {a, hi, a}, {b, hi, a}, {b, lo, a}, {0, 0, -1}},
                {{b, lo, b}, {b, hi, b}, {a, hi, b}, {a, lo, b}, {0, 0, 1}},
                {{a, lo, b}, {a, hi, b}, {a, hi, a}, {a, lo, a}, {-1, 0, 0}},
                {{b, lo, a}, {b, hi, a}, {b, hi, b}, {b, lo, b}, {1, 0, 0}}};
        float[][] uv = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        for (float[][] f : faces)
            for (int i = 0; i < 4; i++)
                vc.vertex(m, f[i][0], f[i][1], f[i][2]).color(cr, cg, cb, ca).uv(uv[i][0], uv[i][1]).overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light).normal(n, f[4][0], f[4][1], f[4][2]).endVertex();
    }

    public static ResourceLocation model(String id) {
        return CloseLook.id("block/" + id);
    }

    private static void model(PoseStack pose, MultiBufferSource buffers, String id, int light, int rgb) {
        var mc = Minecraft.getInstance();
        var m = mc.getModelManager().getModel(model(id));
        float r = ((rgb >> 16) & 255) / 255f, g = ((rgb >> 8) & 255) / 255f, b = (rgb & 255) / 255f;
        shaded(pose, buffers.getBuffer(RenderType.translucent()), m, r, g, b, light);
    }

    private static final net.minecraft.util.RandomSource RANDOM = net.minecraft.util.RandomSource.create();

    /** Brilho de cada face, como nos blocos do mundo: topo claro, laterais e fundo mais escuros. */
    private static float shade(net.minecraft.core.Direction d) {
        return switch (d) {
            case UP -> 1.0f;
            case DOWN -> 0.5f;
            case NORTH, SOUTH -> 0.8f;
            case EAST, WEST -> 0.6f;
        };
    }

    /**
     * Desenha o modelo com as faces sombreadas (o {@code renderModel} do vanilla deixa todas com o mesmo brilho e o
     * objeto fica "chapado"). A cor só tinge as faces com tintindex (o guardanapo).
     */
    public static void shaded(PoseStack pose, VertexConsumer vc, net.minecraft.client.resources.model.BakedModel model,
                              float r, float g, float b, int light) {
        java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> quads = new java.util.ArrayList<>();
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            RANDOM.setSeed(42L);
            quads.addAll(model.getQuads(null, d, RANDOM, ModelData.EMPTY, RenderType.translucent()));
        }
        RANDOM.setSeed(42L);
        quads.addAll(model.getQuads(null, null, RANDOM, ModelData.EMPTY, RenderType.translucent()));
        for (var q : quads) {
            float s = q.isShade() ? shade(q.getDirection()) : 1f;
            float tr = q.isTinted() ? r : 1f, tg = q.isTinted() ? g : 1f, tb = q.isTinted() ? b : 1f;
            vc.putBulkData(pose.last(), q, tr * s, tg * s, tb * s, light, OverlayTexture.NO_OVERLAY);
        }
    }

    /** Disco (quadrado) de cor no centro: líquido ou resto. Medidas em 1/16 de bloco. */
    private static void disc(PoseStack pose, MultiBufferSource buffers, int light, int color, float half, float y, float alpha) {
        if (color == -1) return;
        float r = half / 16f, cy = y / 16f;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(LIQUID));
        var m = pose.last().pose();
        var n = pose.last().normal();
        int cr = (color >> 16) & 0xFF, cg = (color >> 8) & 0xFF, cb = color & 0xFF, ca = (int) (alpha * 255);
        float[][] v = {{0.5f - r, 0.5f - r, 0, 0}, {0.5f - r, 0.5f + r, 0, 1}, {0.5f + r, 0.5f + r, 1, 1}, {0.5f + r, 0.5f - r, 1, 0}};
        for (float[] p : v)
            vc.vertex(m, p[0], cy, p[1]).color(cr, cg, cb, ca).uv(p[2], p[3]).overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(light).normal(n, 0, 1, 0).endVertex();
    }

    public static void render(PlacedCassetteEntity e, PoseStack pose, MultiBufferSource buffers, int light) {
        ItemStack s = e.stack();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-e.getYRot()));
        pose.translate(-0.5, 0.002, -0.5);
        if (s.getItem() instanceof br.com.closelook.item.LiquorItem l) {
            // Garrafa: o líquido por dentro (altura pelas doses) e o vidro por cima.
            int n = br.com.closelook.item.LiquorItem.doses(s);
            if (n > 0) box(pose, buffers, light, l.liquor.color, l.liquor.half - 0.25f, 0.5f,
                    0.5f + (l.liquor.body - 0.8f) * n / l.liquor.servings, 0.9f);
            model(pose, buffers, bottleModel(l.liquor), light, 0xFFFFFF);
            pose.popPose();
            return;
        }
        if (s.getItem() instanceof CigarItem c) {
            model(pose, buffers, c.butt ? "cigar_butt_lying" : "cigar_lying", light, 0xFFFFFF);
            pose.popPose();
            return;
        }
        Kind k = ((TablewareItem) s.getItem()).kind;
        boolean closedBox = k == Kind.CIGAR_BOX && !TablewareItem.isOpen(s);
        model(pose, buffers, closedBox ? "cigar_box_closed" : k.id, light, k == Kind.NAPKIN ? TablewareItem.color(s) : 0xFFFFFF);
        if (closedBox) {
            pose.popPose();
            return;
        }
        switch (k) {
            case PLATE, BOWL -> {
                float y = k == Kind.PLATE ? 0.75f : 0.85f;
                if (Drink.filled(s)) food(pose, buffers, light, Drink.contents(s), y, k == Kind.PLATE ? 0.42f : 0.34f, e.getId());
                else disc(pose, buffers, light, DrinkColor.residue(s), k == Kind.PLATE ? 2.6f : 2.2f, y, 0.55f);
            }
            case CUTLERY -> {
                if (Drink.dirty(s)) disc(pose, buffers, light, DrinkColor.residue(s), 1.2f, 0.32f, 0.5f);
            }
            case GLASS_VASE, CERAMIC_VASE -> {
                if (k == Kind.GLASS_VASE) disc(pose, buffers, light, 0x6FA8DC, 1.6f, 4.5f, 0.45f);
                flower(pose, buffers, light, TablewareItem.flower(s), 7f);
            }
            case JUG -> {
                int n = TablewareItem.servings(s);
                if (n > 0) disc(pose, buffers, light, DrinkColor.liquid(s), 2.2f, 0.8f + 6.5f * n / TablewareItem.JUG_SERVINGS, 0.85f);
            }
            case CIGAR_BOX -> {
                int n = TablewareItem.count(s, TablewareItem.CIGARS);
                for (int i = 0; i < n; i++) {
                    pose.pushPose();
                    // duas camadas de 5, lado a lado dentro da caixa
                    pose.translate((i % 5 - 2) * 1.25f / 16f, (1.0f + (i / 5) * 0.9f) / 16f, -0.4f / 16f);
                    model(pose, buffers, "cigar_lying", light, 0xFFFFFF);
                    pose.popPose();
                }
            }
            case ASHTRAY -> {
                if (!TablewareItem.resting(s).isEmpty()) {
                    // apoiado na borda, com a ponta acesa para fora
                    pose.pushPose();
                    pose.translate(0, 1.0f / 16f, -2.5f / 16f);
                    model(pose, buffers, "cigar_lying", light, 0xFFFFFF);
                    pose.popPose();
                }
                int n = TablewareItem.count(s, TablewareItem.BUTTS);
                for (int i = 0; i < n; i++) {
                    pose.pushPose();
                    pose.translate(0.5, 0.5f / 16f, 0.5);
                    pose.mulPose(Axis.YP.rotationDegrees(i * 60 + 15));
                    pose.translate(-0.5 + 1.1f / 16f, 0, -0.5);
                    model(pose, buffers, "cigar_butt_lying", light, 0xFFFFFF);
                    pose.popPose();
                }
            }
            default -> {
            }
        }
        pose.popPose();
    }

    /** A comida deitada sobre o prato (o próprio modelo do item). */
    private static void food(PoseStack pose, MultiBufferSource buffers, int light, ItemStack food, float y, float scale, int seed) {
        pose.pushPose();
        pose.translate(0.5, y / 16f + 0.01, 0.5);
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.scale(scale, scale, scale);
        Minecraft.getInstance().getItemRenderer().renderStatic(food, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY,
                pose, buffers, Minecraft.getInstance().level, seed);
        pose.popPose();
    }

    /** A planta em pé saindo do vaso, como no vaso de flor do Minecraft. */
    private static void flower(PoseStack pose, MultiBufferSource buffers, int light, ItemStack flower, float top) {
        if (flower.isEmpty() || !(flower.getItem() instanceof BlockItem b)) return;
        float sc = 0.55f;
        pose.pushPose();
        pose.translate(0.5, top / 16f, 0.5);
        pose.scale(sc, sc, sc);
        pose.translate(-0.5, 0, -0.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(b.getBlock().defaultBlockState(), pose, buffers, light,
                OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        pose.popPose();
    }
}
