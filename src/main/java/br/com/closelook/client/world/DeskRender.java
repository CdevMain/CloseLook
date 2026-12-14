package br.com.closelook.client.world;

import br.com.closelook.client.book.BookModel;
import br.com.closelook.client.lab.LabBenchRenderer;
import br.com.closelook.document.StampDesign;
import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.item.DeskItem;
import br.com.closelook.item.LiquidVesselItem;
import br.com.closelook.item.MagnifierItem;
import br.com.closelook.item.PencilItem;
import br.com.closelook.item.RealBookItem;
import br.com.closelook.item.StampItem;
import br.com.closelook.item.WritingToolItem;
import br.com.closelook.lab.DropperItem;
import br.com.closelook.lab.PillItem;
import br.com.closelook.lab.SlideItem;
import br.com.closelook.lab.SyringeItem;
import br.com.closelook.lab.TubeRackItem;
import br.com.closelook.lab.StripTest;
import br.com.closelook.lab.TestStripItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/** Objetos de escritório na mesa: livro, porta-lápis com as ferramentas dentro, almofada com o carimbo, porta-copos, lupa e lâminas. */
public final class DeskRender {
    private DeskRender() {
    }

    public static boolean handles(ItemStack s) {
        return s.getItem() instanceof RealBookItem || s.getItem() instanceof DeskItem || s.getItem() instanceof WritingToolItem
                || s.getItem() instanceof MagnifierItem || s.getItem() instanceof StampItem || s.getItem() instanceof SlideItem
                || s.getItem() instanceof TestStripItem || s.getItem() instanceof LiquidVesselItem || s.getItem() instanceof TubeRackItem
                || s.getItem() instanceof SyringeItem || s.getItem() instanceof DropperItem || s.getItem() instanceof PillItem
                || s.getItem() instanceof br.com.closelook.lab.MedicineItem || s.getItem() instanceof br.com.closelook.lab.MedicalGuideItem
                || s.getItem() instanceof br.com.closelook.lab.GasCanisterItem;
    }

    private static String id(ItemStack s) {
        var k = ForgeRegistries.ITEMS.getKey(s.getItem());
        return k == null ? "" : k.getPath();
    }

    /** Lugar de cada ferramenta dentro do porta-lápis: x, z (em 1/16), inclinação e giro. */
    private static final float[][] SLOTS = {{-0.8f, -0.8f, 7, 45}, {0.8f, 0.8f, 8, 225}, {0.8f, -0.8f, 6, 315}, {-0.8f, 0.8f, 9, 135},
            {0, -1f, 8, 0}, {0, 1f, 7, 180}, {1f, 0, 9, 270}, {-1f, 0, 6, 90}};

    public static void render(PlacedCassetteEntity e, PoseStack pose, MultiBufferSource buffers, int light) {
        ItemStack s = e.stack();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-e.getYRot()));
        pose.translate(0, 0.002, 0);
        if (s.getItem() instanceof RealBookItem) {
            pose.mulPose(Axis.YP.rotationDegrees(180));
            BookModel.lying(s, pose, buffers, light);
            pose.popPose();
            return;
        }
        pose.translate(-0.5, 0, -0.5);
        int liquid = WorldBatch.read(s, "liquid", DrinkColor::liquid);
        if (s.getItem() instanceof LiquidVesselItem v) {
            if (!v.vial) lay(pose, 0.62f, 3f);
            TablewareRender.vessel(pose, buffers, light, v.vial, liquid);
        } else if (s.getItem() instanceof TubeRackItem) {
            TablewareRender.model(pose, buffers, "test_tube_rack", light, 0xFFFFFF);
            var tubes = WorldBatch.read(s, "tubes", TubeRackItem::tubes);
            for (int i = 0; i < tubes.size(); i++) {
                ItemStack t = tubes.get(i);
                if (t.isEmpty()) continue;
                pose.pushPose();
                pose.translate((TubeRackItem.holeX(i) - 8) / 16f, 0.6f / 16f, 0);
                TablewareRender.vessel(pose, buffers, light, false, WorldBatch.read(t, "liquid", DrinkColor::liquid));
                pose.popPose();
            }
        } else if (s.getItem() instanceof SyringeItem) {
            lay(pose, 0.8f, 3.4f);
            br.com.closelook.client.lab.SyringePose.draw(pose, buffers, light, liquid, liquid == -1 ? 0 : 1);
        } else if (s.getItem() instanceof DropperItem) {
            lay(pose, 0.62f, 3f);
            TablewareRender.column(pose, buffers, light, liquid, 0.26f, 1.3f, 3.9f);
            TablewareRender.model(pose, buffers, "dropper", light, 0xFFFFFF);
        } else if (s.getItem() instanceof PillItem) {
            pill(s, pose, buffers, light);
        } else if (s.getItem() instanceof br.com.closelook.lab.MedicineItem) {
            br.com.closelook.client.lab.MedicineRender.draw(s, pose, buffers, light);
        } else if (s.getItem() instanceof br.com.closelook.lab.MedicalGuideItem) TablewareRender.model(pose, buffers, "medical_guide", light, 0xFFFFFF);
        else if (s.getItem() instanceof br.com.closelook.lab.GasCanisterItem) TablewareRender.model(pose, buffers, "gas_canister", light, 0xFFFFFF);
        else if (s.getItem() instanceof SlideItem) LabBenchRenderer.slides(s, pose, buffers, light);
        else if (s.getItem() instanceof TestStripItem) {
            TablewareRender.model(pose, buffers, "test_strip", light, 0xFFFFFF);
            for (int i = 0; i < StripTest.Kind.values().length; i++) {
                final int pad = i;
                pose.pushPose();
                pose.translate(0, 0, (i * 1.5f - 2f) / 16f);
                TablewareRender.model(pose, buffers, "test_strip_pad", light, WorldBatch.read(s, "pad" + i, x -> TestStripItem.padColor(x, pad)));
                pose.popPose();
            }
        } else if (s.getItem() instanceof DeskItem d) {
            List<ItemStack> in = WorldBatch.read(s, "contents", DeskItem::contents);
            TablewareRender.model(pose, buffers, d.kind.id, light, 0xFFFFFF);
            if (d.kind == DeskItem.Kind.INK_PAD && !in.isEmpty()) {
                // o comum atrás, o de assinatura na frente
                for (ItemStack stamp : in) {
                    pose.pushPose();
                    pose.translate(0, 1.55f / 16f, (((StampItem) stamp.getItem()).shape() == StampDesign.Shape.STAMP ? 1.5f : -2.2f) / 16f);
                    TablewareRender.model(pose, buffers, id(stamp) + "_standing", light, 0xFFFFFF);
                    pose.popPose();
                }
            } else for (int i = 0; i < in.size() && i < SLOTS.length; i++) {
                float[] at = SLOTS[i];
                pose.pushPose();
                pose.translate(0.5 + at[0] / 16f, 0.6f / 16f, 0.5 + at[1] / 16f);
                pose.mulPose(Axis.YP.rotationDegrees(at[3]));
                pose.mulPose(Axis.XP.rotationDegrees(-at[2]));
                pose.translate(-0.5, 0, -0.5);
                TablewareRender.model(pose, buffers, tool(in.get(i)), light, 0xFFFFFF);
                pose.popPose();
            }
        } else if (s.getItem() instanceof StampItem) TablewareRender.model(pose, buffers, id(s) + "_standing", light, 0xFFFFFF);
        else if (s.getItem() instanceof MagnifierItem) TablewareRender.model(pose, buffers, "magnifier_lying", light, 0xFFFFFF);
        else {
            // Ferramenta deitada: o mesmo modelo em pé do porta-lápis, tombado no meio.
            pose.translate(0.5, 0.45f / 16f, 0.5);
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.translate(-0.5, -3.5f / 16f, -0.5);
            TablewareRender.model(pose, buffers, tool(s), light, 0xFFFFFF);
        }
        pose.popPose();
    }

    /** Comprimido de duas metades: a branca e a da cor do corante (ou do produto). */
    public static void pill(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light) {
        int c = PillItem.dye(s);
        if (c == -1) c = WorldBatch.read(s, "liquid", DrinkColor::liquid);
        TablewareRender.model(pose, buffers, "pill", light, 0xFFFFFF);
        TablewareRender.model(pose, buffers, "pill_half", light, c == -1 ? 0xD8D8D8 : c);
    }

    /** Deita um modelo em pé: {@code y} é a altura do eixo e {@code mid} o meio do comprimento, em 1/16. */
    private static void lay(PoseStack pose, float y, float mid) {
        pose.translate(0.5, y / 16f, 0.5);
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.translate(-0.5, -mid / 16f, -0.5);
    }

    private static String tool(ItemStack s) {
        return (s.getItem() instanceof PencilItem ? "pencil" : id(s)) + "_tool";
    }
}
