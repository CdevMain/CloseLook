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
import net.minecraft.client.renderer.block.model.BakedQuad;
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
    public static final String[] EXTRA_MODELS = {"cigar_lying", "cigar_butt_lying", "cigar_box_closed", "pencil_cup", "ink_pad", "wood_coaster", "quartz_coaster",
            "stone_coaster", "stamp_standing", "signature_stamp_standing", "pencil_tool", "pen_tool", "highlighter_tool", "bookmark_tool", "magnifier_lying", "glass_slide", "centrifuge_lid", "test_strip", "test_strip_pad",
            "centrifuge_rotor", "centrifuge_rotor_full", "seasoning_vial", "test_tube",
            "test_tube_rack", "medical_guide", "gas_canister", "gas_hose", "syringe", "syringe_plunger", "dropper", "pill", "pill_half", "pill_bottle", "syrup_bottle", "medicine_box", "pill_press_head", "stirrer_bar"};
    private static final ResourceLocation LIQUID = CloseLook.id("textures/entity/drink_liquid.png");

    private TablewareRender() {
    }

    public static String bottleModel(br.com.closelook.item.LiquorItem.Liquor l) {
        return l.id + "_bottle";
    }

    /** Caixa de líquido centrada (meia largura {@code half}, de {@code y0} a {@code y1}; tudo em 1/16 de bloco). */
    private static void box(PoseStack pose, MultiBufferSource buffers, int light, int color, float half, float y0, float y1, float alpha) {
        float a = 0.5f - half / 16f, b = 0.5f + half / 16f, lo = y0 / 16f, hi = y1 / 16f;
        VertexConsumer vc = WorldBatch.buffer(WorldBatch.INSIDE, buffers, RenderType.entityTranslucent(LIQUID));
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

    /** Tubo ou frasco em pé, com o líquido ({@code color}; -1 vazio) por dentro do vidro. Canto do bloco na origem. */
    public static void vessel(PoseStack pose, MultiBufferSource buffers, int light, boolean vial, int color) {
        if (color != -1) box(pose, buffers, light, color, vial ? 1f : 0.42f, 0.3f, vial ? 2.9f : 4.3f, 0.95f);
        model(pose, buffers, vial ? "seasoning_vial" : "test_tube", light, 0xFFFFFF);
    }

    /** Coluna de líquido dentro da seringa ou do conta-gotas. */
    public static void column(PoseStack pose, MultiBufferSource buffers, int light, int color, float half, float y0, float y1) {
        if (color != -1) box(pose, buffers, light, color, half, y0, y1, 0.95f);
    }

    public static ResourceLocation model(String id) {
        return CloseLook.id("block/" + id);
    }

    private static final java.util.Map<String, ResourceLocation> IDS = new java.util.HashMap<>();

    /** Charuto, cigarro ou bituca deitados, com o modelo de cada um. */
    private static void smoke(PoseStack pose, MultiBufferSource buffers, ItemStack s, int light) {
        if (s.getItem() instanceof CigarItem c) shaded(pose, buffers, Minecraft.getInstance().getModelManager().getModel(c.lying(s)), 1, 1, 1, light);
    }

    public static void model(PoseStack pose, MultiBufferSource buffers, String id, int light, int rgb) {
        var m = Minecraft.getInstance().getModelManager().getModel(IDS.computeIfAbsent(id, TablewareRender::model));
        shaded(pose, buffers, m, ((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, light);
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
    public static void shaded(PoseStack pose, MultiBufferSource buffers, net.minecraft.client.resources.model.BakedModel model,
                              float r, float g, float b, int light) {
        Faces f = FACES.computeIfAbsent(model, TablewareRender::faces);
        put(f.solid, WorldBatch.OPAQUE, RenderType.cutoutMipped(), pose, buffers, r, g, b, light);
        put(f.glass, WorldBatch.GLASS, RenderType.translucent(), pose, buffers, r, g, b, light);
    }

    private static void put(Face[] faces, int layer, RenderType type, PoseStack pose, MultiBufferSource buffers, float r, float g, float b, int light) {
        if (faces.length == 0) return;
        VertexConsumer vc = WorldBatch.buffer(layer, buffers, type);
        var m = pose.last().pose();
        var n = pose.last().normal();
        for (Face f : faces) {
            float tr = f.tinted ? r * f.shade : f.shade, tg = f.tinted ? g * f.shade : f.shade, tb = f.tinted ? b * f.shade : f.shade;
            float nx = n.m00() * f.nx + n.m10() * f.ny + n.m20() * f.nz, ny = n.m01() * f.nx + n.m11() * f.ny + n.m21() * f.nz,
                    nz = n.m02() * f.nx + n.m12() * f.ny + n.m22() * f.nz;
            float[] p = f.points;
            for (int i = 0; i < 20; i += 5)
                vc.vertex(m.m00() * p[i] + m.m10() * p[i + 1] + m.m20() * p[i + 2] + m.m30(), m.m01() * p[i] + m.m11() * p[i + 1] + m.m21() * p[i + 2] + m.m31(),
                        m.m02() * p[i] + m.m12() * p[i + 1] + m.m22() * p[i + 2] + m.m32(), tr, tg, tb, 1, p[i + 3], p[i + 4], OverlayTexture.NO_OVERLAY, light, nx, ny, nz);
        }
    }

    /** Face pronta para desenhar: quatro cantos (x, y, z, u, v), normal e brilho. */
    private record Face(float[] points, float nx, float ny, float nz, float shade, boolean tinted) {
        static Face of(BakedQuad q) {
            int[] data = q.getVertices();
            int size = data.length / 4;
            float[] p = new float[20];
            for (int i = 0; i < 4; i++)
                for (int k = 0; k < 5; k++) p[i * 5 + k] = Float.intBitsToFloat(data[i * size + (k < 3 ? k : k + 1)]);
            var d = q.getDirection().getNormal();
            return new Face(p, d.getX(), d.getY(), d.getZ(), q.isShade() ? TablewareRender.shade(q.getDirection()) : 1f, q.isTinted());
        }
    }

    /** Faces de um modelo: só as de vidro precisam do desenho transparente, que é bem mais caro. */
    private record Faces(Face[] solid, Face[] glass) {
    }

    /** Fraco: depois de recarregar os recursos, os modelos antigos saem sozinhos. */
    private static final java.util.Map<net.minecraft.client.resources.model.BakedModel, Faces> FACES = new java.util.WeakHashMap<>();

    private static Faces faces(net.minecraft.client.resources.model.BakedModel model) {
        java.util.List<Face> solid = new java.util.ArrayList<>(), glass = new java.util.ArrayList<>();
        for (int i = 0; i < 7; i++) {
            RANDOM.setSeed(42L);
            var d = i < 6 ? net.minecraft.core.Direction.values()[i] : null;
            for (BakedQuad q : model.getQuads(null, d, RANDOM, ModelData.EMPTY, RenderType.translucent())) (seeThrough(q) ? glass : solid).add(Face.of(q));
        }
        return new Faces(solid.toArray(new Face[0]), glass.toArray(new Face[0]));
    }

    /** A parte da textura usada pela face tem algum ponto meio transparente? */
    private static boolean seeThrough(BakedQuad q) {
        var sprite = q.getSprite();
        int w = sprite.contents().width(), h = sprite.contents().height();
        float u0 = 1, u1 = 0, v0 = 1, v1 = 0;
        int[] data = q.getVertices();
        for (int i = 0; i < 4; i++) {
            int at = i * data.length / 4 + 4;
            float u = Float.intBitsToFloat(data[at]), v = Float.intBitsToFloat(data[at + 1]);
            u0 = Math.min(u0, u);
            u1 = Math.max(u1, u);
            v0 = Math.min(v0, v);
            v1 = Math.max(v1, v);
        }
        float su = sprite.getU1() - sprite.getU0(), sv = sprite.getV1() - sprite.getV0();
        int x0 = (int) Math.floor((u0 - sprite.getU0()) / su * w + 0.01), x1 = (int) Math.ceil((u1 - sprite.getU0()) / su * w - 0.01);
        int y0 = (int) Math.floor((v0 - sprite.getV0()) / sv * h + 0.01), y1 = (int) Math.ceil((v1 - sprite.getV0()) / sv * h - 0.01);
        for (int y = Math.max(0, y0); y < Math.min(h, Math.max(y1, y0 + 1)); y++)
            for (int x = Math.max(0, x0); x < Math.min(w, Math.max(x1, x0 + 1)); x++) {
                int a = sprite.getPixelRGBA(0, x, y) >>> 24;
                if (a > 0 && a < 255) return true;
            }
        return false;
    }

    /** Disco (quadrado) de cor no centro: líquido ou resto. Medidas em 1/16 de bloco. */
    public static void disc(PoseStack pose, MultiBufferSource buffers, int light, int color, float half, float y, float alpha) {
        if (color == -1) return;
        float r = half / 16f, cy = y / 16f;
        VertexConsumer vc = WorldBatch.buffer(WorldBatch.OVER, buffers, RenderType.entityTranslucent(LIQUID));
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
        if (s.getItem() instanceof CigarItem) {
            smoke(pose, buffers, s, light);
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
                if (k == Kind.PLATE && TablewareItem.hasSet(s)) placeSetting(s, pose, buffers, light);
                ItemStack in = WorldBatch.read(s, "food", Drink::contents);
                if (!in.isEmpty() || Drink.isCoffee(s)) food(pose, buffers, light, in, y, k == Kind.PLATE ? 0.42f : 0.34f, e.getId());
                else disc(pose, buffers, light, WorldBatch.read(s, "residue", DrinkColor::residue), k == Kind.PLATE ? 2.6f : 2.2f, y, 0.55f);
            }
            case CUTLERY -> {
                if (Drink.dirty(s)) disc(pose, buffers, light, stain(s), 1.2f, 0.32f, 0.5f);
            }
            case GLASS_VASE, CERAMIC_VASE -> {
                if (k == Kind.GLASS_VASE) disc(pose, buffers, light, 0x6FA8DC, 1.6f, 4.5f, 0.45f);
                flower(pose, buffers, light, WorldBatch.read(s, "flower", TablewareItem::flower), 7f);
            }
            case JUG -> {
                int n = TablewareItem.servings(s);
                if (n > 0) disc(pose, buffers, light, WorldBatch.read(s, "liquid", DrinkColor::liquid), 2.2f, 0.8f + 6.5f * n / TablewareItem.JUG_SERVINGS, 0.85f);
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
                ItemStack resting = WorldBatch.read(s, "resting", TablewareItem::resting);
                if (!resting.isEmpty()) {
                    // apoiado na borda, com a ponta acesa para fora
                    pose.pushPose();
                    pose.translate(0, 1.0f / 16f, -2.5f / 16f);
                    smoke(pose, buffers, resting, light);
                    pose.popPose();
                }
                int n = TablewareItem.count(s, TablewareItem.BUTTS);
                for (int i = 0; i < n; i++) {
                    pose.pushPose();
                    pose.translate(0.5, 0.5f / 16f, 0.5);
                    pose.mulPose(Axis.YP.rotationDegrees(i * 60 + 15));
                    pose.translate(-0.5 + 1.1f / 16f, 0, -0.5);
                    int which = i;
                    smoke(pose, buffers, WorldBatch.read(s, "butt" + i, x -> TablewareItem.butt(x, which)), light);
                    pose.popPose();
                }
            }
            case NAPKIN -> {
                if (Drink.dirty(s)) napkinStain(pose, buffers, light, s);
            }
            default -> {
            }
        }
        pose.popPose();
    }

    private static int stain(ItemStack s) {
        int c = WorldBatch.read(s, "residue", DrinkColor::residue);
        return c == -1 ? 0x8A5A32 : c;
    }

    private static void napkinStain(PoseStack pose, MultiBufferSource buffers, int light, ItemStack s) {
        pose.pushPose();
        pose.translate(0.06, 0, 0.1);
        disc(pose, buffers, light, stain(s), 1.3f, 0.45f, 0.5f);
        pose.translate(-0.15, 0, -0.18);
        disc(pose, buffers, light, stain(s), 0.8f, 0.75f, 0.4f);
        pose.popPose();
    }

    /** Guardanapo por baixo e talheres por cima, dentro do prato; com comida (ou usado), um de cada lado dele. */
    private static void placeSetting(ItemStack plate, PoseStack pose, MultiBufferSource buffers, int light) {
        ItemStack cutlery = WorldBatch.read(plate, "cutlery", x -> TablewareItem.setPart(x, TablewareItem.SET_CUTLERY)),
                napkin = WorldBatch.read(plate, "napkin", x -> TablewareItem.setPart(x, TablewareItem.SET_NAPKIN));
        boolean beside = WorldBatch.read(plate, "beside", TablewareItem::setBeside);
        if (!napkin.isEmpty()) {
            pose.pushPose();
            if (beside) pose.translate(-7.6f / 16f, 0, 0);
            else pose.translate(0, 0.52f / 16f, 0);
            around(pose, beside ? 0.75f : 0.72f);
            model(pose, buffers, "napkin", light, TablewareItem.color(napkin));
            if (Drink.dirty(napkin)) napkinStain(pose, buffers, light, napkin);
            pose.popPose();
        }
        if (!cutlery.isEmpty()) {
            pose.pushPose();
            if (beside) pose.translate(7.2f / 16f, 0, 0);
            else pose.translate(0, (napkin.isEmpty() ? 0.55f : 1.05f) / 16f, 0);
            around(pose, beside ? 0.95f : 0.68f);
            model(pose, buffers, "cutlery", light, 0xFFFFFF);
            if (Drink.dirty(cutlery)) disc(pose, buffers, light, stain(cutlery), 1.2f, 0.32f, 0.5f);
            pose.popPose();
        }
    }

    private static void around(PoseStack pose, float k) {
        pose.translate(0.5, 0, 0.5);
        pose.scale(k, k, k);
        pose.translate(-0.5, 0, -0.5);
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
