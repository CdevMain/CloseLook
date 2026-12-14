package br.com.closelook.client.carry;

import br.com.closelook.CloseLook;
import br.com.closelook.carry.Carry;
import br.com.closelook.carry.CaseBlock;
import br.com.closelook.carry.CaseBlockEntity;
import br.com.closelook.carry.CaseItem;
import br.com.closelook.client.world.Detail;
import br.com.closelook.client.world.StaticMeshes;
import br.com.closelook.client.world.TablewareRender;
import br.com.closelook.client.world.WorldBatch;
import br.com.closelook.document.PaperIcon;
import br.com.closelook.money.Money;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Caixas e maletas: corpo, tampa (que abre devagar), desenho da maleta segura e o que está dentro. */
public final class CaseRenderer implements BlockEntityRenderer<CaseBlockEntity> {
    private static final Map<String, ResourceLocation> MODELS = new HashMap<>();
    private static final ResourceLocation PLAIN = CloseLook.id("textures/entity/drink_liquid.png");

    /** Modelos extras a carregar: corpo e tampa de cada um. */
    public static List<ResourceLocation> models() {
        List<ResourceLocation> out = new ArrayList<>();
        for (String id : Carry.CASES.keySet()) {
            out.add(CloseLook.id("block/" + id + "_body"));
            out.add(CloseLook.id("block/" + id + "_lid"));
        }
        for (String part : new String[]{"flap_f", "flap_b", "handle_f", "handle_b", "slider"}) out.add(CloseLook.id("block/duffel_bag_" + part));
        return out;
    }

    private static void model(String id, PoseStack pose, MultiBufferSource buffers, int color, int light) {
        var m = Minecraft.getInstance().getModelManager().getModel(MODELS.computeIfAbsent(id, x -> CloseLook.id("block/" + x)));
        TablewareRender.shaded(pose, buffers, m, ((color >> 16) & 255) / 255f, ((color >> 8) & 255) / 255f, (color & 255) / 255f, light);
    }

    @Override
    public int getViewDistance() {
        return 64;
    }

    @Override
    public void render(CaseBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        float to = be.open() ? 1 : 0;
        long now = net.minecraft.Util.getMillis();
        if (be.lid < 0) be.lid = to;
        float step = Math.min(1, (now - be.lidAt) / (be.kind == Carry.Kind.BAG ? 600f : 220f));
        be.lidAt = now;
        be.lid = to > be.lid ? Math.min(to, be.lid + step) : Math.max(to, be.lid - step);
        int key = (be.version * 31 + net.minecraft.world.level.block.Block.getId(be.getBlockState())) * 31 + be.color();
        if (be.lid != to) StaticMeshes.moving(be);
        else if (StaticMeshes.submit(pose, be, light, be, null, key, (p, b, l) -> draw(be, be.lid, p, b, l))) return;
        draw(be, be.lid, pose, buffers, light);
    }

    private static void draw(CaseBlockEntity be, float lid, PoseStack pose, MultiBufferSource buffers, int light) {
        BlockState s = be.getBlockState();
        String id = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(s.getBlock()).getPath();
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - s.getValue(CaseBlock.FACING).toYRot()));
        pose.translate(-0.5, 0, -0.5);
        if (s.getValue(CaseBlock.STANDING)) stand(pose);
        parts(id, be.kind, lid, be.color(), be.icon(), pose, buffers, light);
        if (lid > 0 && be.kind != Carry.Kind.BOX && Detail.within(be.getBlockPos(), 24)) {
            if (be.kind == Carry.Kind.BAG) {
                pose.translate(0.5, 2 / 16f, 0.53);
                pose.scale(0.72f, 0.72f, 0.72f);
                pose.translate(-0.5, 0, -0.5);
            }
            inside(be.items(), be.getBlockPos().asLong(), pose, buffers, light);
        }
        pose.popPose();
    }

    /** Deitada, a frente (com a alça) aponta para o norte; em pé, para cima, apoiada nas dobradiças. */
    private static void stand(PoseStack pose) {
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.translate(-0.5, -2 / 16f, -12.5f / 16f);
    }

    private static void parts(String id, Carry.Kind kind, float lid, int color, byte[] icon, PoseStack pose, MultiBufferSource buffers, int light) {
        model(id + "_body", pose, buffers, color, light);
        if (kind == Carry.Kind.BAG && lid > 0) {
            zipper(id, lid, pose, buffers, color, light);
            return;
        }
        pose.pushPose();
        if (lid > 0) {
            // todas giram na borda de trás, sem soltar do corpo
            float e = lid * lid * (3 - 2 * lid);
            if (kind == Carry.Kind.BOX) pivot(pose, 6.5f, 12.3f, e * 100);
            else pivot(pose, 2, 12.5f, e * 105);
        }
        model(id + "_lid", pose, buffers, color, light);
        if (icon.length > 0) icon(icon, pose, buffers, light);
        pose.popPose();
    }

    private static final int STRIPS = 8;

    /** O cursor corre e, atrás dele, o pano vai se abrindo em duas abas, uma para cada lado. */
    private static void zipper(String id, float lid, PoseStack pose, MultiBufferSource buffers, int color, int light) {
        float run = Math.min(1, lid / 0.7f);
        for (int i = 0; i < STRIPS; i++) {
            // a tira perto do cursor (do lado maior de x) abre primeiro
            float a = angle(i, lid);
            for (int side = 0; side < 2; side++) {
                pose.pushPose();
                pose.translate(1.5f * i / 16f, 0, 0);
                pivot(pose, 5.6f, side == 0 ? 4.8f : 11.2f, side == 0 ? -a : a);
                model(id + (side == 0 ? "_flap_f" : "_flap_b"), pose, buffers, color, light);
                pose.popPose();
            }
        }
        float a = (angle(2, lid) + angle(5, lid)) / 2;
        for (int side = 0; side < 2; side++) {
            pose.pushPose();
            pivot(pose, 5.6f, side == 0 ? 4.8f : 11.2f, side == 0 ? -a : a);
            model(id + (side == 0 ? "_handle_f" : "_handle_b"), pose, buffers, color, light);
            pose.popPose();
        }
        pose.pushPose();
        pose.translate(-run * 10.9f / 16f, 0, 0);
        model(id + "_slider", pose, buffers, color, light);
        pose.popPose();
    }

    private static float angle(int strip, float lid) {
        float at = (STRIPS - 1 - strip) / (float) STRIPS * 0.65f, t = net.minecraft.util.Mth.clamp((lid - at) / 0.35f, 0, 1);
        return t * t * (3 - 2 * t) * 112;
    }

    private static void pivot(PoseStack pose, float y, float z, float angle) {
        pose.translate(0, y / 16f, z / 16f);
        pose.mulPose(Axis.XP.rotationDegrees(angle));
        pose.translate(0, -y / 16f, -z / 16f);
    }

    /** O desenho do papelzinho, no meio da tampa. */
    private static void icon(byte[] px, PoseStack pose, MultiBufferSource buffers, int light) {
        VertexConsumer vc = WorldBatch.buffer(WorldBatch.OVER, buffers, RenderType.entityTranslucent(PLAIN));
        var m = pose.last().pose();
        var n = pose.last().normal();
        float size = 5.6f / 16 / PaperIcon.SIZE, x0 = 0.5f + 2.8f / 16, z0 = 8f / 16 + 2.8f / 16, y = 4.04f / 16;
        for (int i = 0; i < px.length; i++) {
            if (px[i] == 0) continue;
            int c = PaperIcon.COLORS[px[i]], col = i % PaperIcon.SIZE, row = i / PaperIcon.SIZE;
            // junta os pixels iguais da mesma linha
            int run = 1;
            while (col + run < PaperIcon.SIZE && px[i + run] == px[i]) run++;
            float xa = x0 - col * size, xb = xa - run * size, za = z0 - row * size, zb = za - size;
            float[][] v = {{xa, za}, {xb, za}, {xb, zb}, {xa, zb}};
            // visto de cima, de frente para a alça
            for (int k = 3; k >= 0; k--)
                vc.vertex(m, v[k][0], y, v[k][1]).color((c >> 16) & 255, (c >> 8) & 255, c & 255, 255).uv(0.5f, 0.5f).overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light).normal(n, 0, 1, 0).endVertex();
            i += run - 1;
        }
    }

    // ------------------------------------------------------------------ o que está dentro

    private static boolean paper(ItemStack s) {
        return s.getItem() instanceof br.com.closelook.item.DocumentItem || s.getItem() instanceof br.com.closelook.item.LetterItem
                || s.getItem() instanceof br.com.closelook.item.ArchiveFolderItem || s.is(Items.PAPER) || s.is(Items.MAP) || s.is(Items.FILLED_MAP);
    }

    /**
     * Só dinheiro: notas por todo o fundo. Com outras coisas, cada tipo fica do seu lado: papéis à esquerda, dinheiro à
     * direita e o resto no meio.
     */
    private static void inside(List<ItemStack> items, long seed, PoseStack pose, MultiBufferSource buffers, int light) {
        List<List<ItemStack>> groups = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for (ItemStack s : items) if (!s.isEmpty()) groups.get(paper(s) ? 0 : Money.is(s) ? 2 : 1).add(s);
        int kinds = (int) groups.stream().filter(x -> !x.isEmpty()).count();
        if (kinds == 0) return;
        float width = 11.4f / kinds, at = 13.7f;
        var r = net.minecraft.util.RandomSource.create(seed);
        var mc = Minecraft.getInstance();
        for (int g = 0; g < 3; g++) {
            List<ItemStack> list = groups.get(g);
            if (list.isEmpty()) continue;
            int cols = Math.max(1, Math.round(width / 2.9f)), cells = cols * 3, total = list.stream().mapToInt(ItemStack::getCount).sum();
            // dinheiro cobre o fundo todo e faz camadas; o resto, um por pilha
            int n = g == 2 ? Math.min(cells * 3, Math.max(Math.min(total, cells), total / 6)) : Math.min(cells * 2, list.size());
            float size = g == 1 ? 0.2f : 0.23f;
            for (int i = 0; i < n; i++) {
                int cell = i % cells;
                pose.pushPose();
                pose.translate((at - (cell % cols + 0.5f) * width / cols) / 16f, (0.75f + i / cells * 0.35f + cell % 2 * 0.05f) / 16f, (5.4f + cell / cols * 2.6f) / 16f);
                pose.mulPose(Axis.YP.rotationDegrees((g == 1 ? 0 : 90) + (r.nextFloat() - 0.5f) * (g == 2 ? 24 : 14)));
                pose.mulPose(Axis.XP.rotationDegrees(90));
                pose.scale(size, size, size);
                mc.getItemRenderer().renderStatic(list.get(i % list.size()), ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, mc.level, i);
                pose.popPose();
            }
            at -= width;
        }
    }

    // ------------------------------------------------------------------ como item (na mão e na prateleira)

    /** Fechada, com a frente para o norte e o canto do bloco na origem. */
    public static void item(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!(s.getItem() instanceof CaseItem c)) return;
        String id = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(c).getPath();
        var data = net.minecraft.world.item.BlockItem.getBlockEntityData(s);
        byte[] icon = data != null && PaperIcon.valid(data.getByteArray("Icon")) ? data.getByteArray("Icon") : new byte[0];
        parts(id, c.kind, 0, s.getItem() instanceof DyeableLeatherItem d ? d.getColor(s) : -1, icon, pose, buffers, light);
    }
}
