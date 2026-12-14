package br.com.closelook.client.lab;

import br.com.closelook.client.world.DrinkColor;
import br.com.closelook.client.world.TablewareRender;
import br.com.closelook.client.world.WorldBatch;
import br.com.closelook.item.SampleItem;
import br.com.closelook.lab.BurnerBlockEntity;
import br.com.closelook.lab.CentrifugeBlockEntity;
import br.com.closelook.lab.Chemistry;
import br.com.closelook.lab.LabBenchBlock;
import br.com.closelook.lab.MicroscopeBlockEntity;
import br.com.closelook.lab.SlideItem;
import br.com.closelook.lab.Virus;
import br.com.closelook.world.Liquids;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A lâmina no microscópio e o rotor da centrífuga girando. */
public class LabBenchRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {
    /** Altura da platina do microscópio e do eixo do rotor (em 1/16), iguais às dos modelos. */
    private static final float STAGE = 5.05f, ROTOR = 5f;
    /** Dobradiça da tampa da centrífuga: altura e fundo, em 1/16. */
    private static final float HINGE_Y = 8f, HINGE_Z = 13.4f;

    @Override
    public int getViewDistance() {
        return 32;
    }

    @Override
    public void render(T be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        Direction d = be.getBlockState().hasProperty(LabBenchBlock.FACING) ? be.getBlockState().getValue(LabBenchBlock.FACING) : Direction.NORTH;
        pose.mulPose(Axis.YP.rotationDegrees(180 - d.toYRot()));
        if (be instanceof MicroscopeBlockEntity m && !m.slide().isEmpty()) {
            pose.translate(0, STAGE / 16f, -1.5f / 16f);
            pose.scale(0.8f, 0.8f, 0.8f);
            pose.translate(-0.5, 0, -0.5);
            slides(m.slide(), pose, buffers, light);
        } else if (be instanceof BurnerBlockEntity b) {
            if (!b.gas().isEmpty()) {
                pose.pushPose();
                pose.translate(-0.5, 0, -0.5);
                TablewareRender.model(pose, buffers, "gas_hose", light, 0xFFFFFF);
                pose.translate(-5.4f / 16f, 0, 0);
                TablewareRender.model(pose, buffers, "gas_canister", light, 0xFFFFFF);
                pose.popPose();
            }
            if (!b.tube().isEmpty()) {
                pose.translate(-0.5, 6.4f / 16f, -0.5);
                TablewareRender.vessel(pose, buffers, light, false, boiling(b, pt));
            }
        } else if (be instanceof br.com.closelook.lab.PillPressBlockEntity b) {
            pose.translate(-0.5, 0, -0.5);
            float down = b.progress() < 0 ? 0 : (1 - net.minecraft.util.Mth.cos((b.progress() + pt) / 15f * net.minecraft.util.Mth.TWO_PI)) / 2;
            if (!b.product().isEmpty() && down < 0.9f) {
                // o pó na forma, baixinho
                pose.pushPose();
                pose.translate(0, 3.5f / 16f, 0);
                TablewareRender.column(pose, buffers, light, b.dye() >= 0 ? b.dye() : PixelCanvas.mix(0xF2F0E8, DrinkColor.of(b.product()), 0.6f), 1.2f, 0, 0.35f);
                pose.popPose();
            }
            if (!b.output().isEmpty()) for (int i = 0; i < Math.min(4, b.output().getCount()); i++) {
                pose.pushPose();
                pose.translate((i - 1.5f) * 1.36f / 16f, 1.7f / 16f, -3.2f / 16f);
                pose.translate(0.5, 0, 0.5);
                pose.mulPose(Axis.YP.rotationDegrees(18));
                pose.scale(0.64f, 0.8f, 0.8f);
                pose.translate(-0.5, 0, -0.5);
                br.com.closelook.client.world.DeskRender.pill(b.output(), pose, buffers, light);
                pose.popPose();
            }
            pose.translate(0, -2.2f / 16f * down, 0);
            TablewareRender.model(pose, buffers, "pill_press_head", light, 0xFFFFFF);
        } else if (be instanceof br.com.closelook.lab.StirrerBlockEntity b) {
            pose.translate(-0.5, 0, -0.5);
            pose.pushPose();
            pose.translate(0.5, 4.25f / 16f, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(b.lastAngle + (b.angle - b.lastAngle) * pt));
            pose.translate(-0.5, 0, -0.5);
            TablewareRender.model(pose, buffers, "stirrer_bar", light, 0xFFFFFF);
            pose.popPose();
            if (!b.content().isEmpty()) TablewareRender.column(pose, buffers, light, DrinkColor.of(b.content()), 2.35f, 4.2f, 7.6f);
            pose.translate(0.5, 0, 0.5);
            LabScreenText.draw(pose, buffers, b.percent(), 6f, 2f, 2.48f, 3.8f, 1.3f);
        } else if (be instanceof CentrifugeBlockEntity c) {
            float t = c.lastLid + (c.lid - c.lastLid) * pt, ease = t * t * (3 - 2 * t);
            pose.pushPose();
            pose.translate(-0.5, HINGE_Y / 16f, HINGE_Z / 16f - 0.5f);
            pose.mulPose(Axis.XP.rotationDegrees(-90 * ease));
            pose.translate(0, -HINGE_Y / 16f, -HINGE_Z / 16f);
            TablewareRender.model(pose, buffers, "centrifuge_lid", light, 0xFFFFFF);
            pose.popPose();
            LabScreenText.draw(pose, buffers, c.percent(), 6.25f, 3.2f, 1.88f, 4f, 1.7f);
            pose.translate(0, ROTOR / 16f, 0);
            pose.mulPose(Axis.YP.rotationDegrees(c.lastAngle + (c.angle - c.lastAngle) * pt));
            pose.translate(-0.5, 0, -0.5);
            TablewareRender.model(pose, buffers, c.spinning() || !c.output().isEmpty() ? "centrifuge_rotor_full" : "centrifuge_rotor", light, 0xFFFFFF);
        }
        pose.popPose();
    }

    /** A cor do tubo no fogo: vai da bebida para a do extrato e, esquecido, escurece até a do resíduo. */
    private static int boiling(BurnerBlockEntity b, float pt) {
        int from = WorldBatch.read(b.tube(), "liquid", DrinkColor::liquid);
        if (from == -1 || b.heat() == 0) return from;
        float t = b.heat() + (b.lit() ? pt : 0);
        if (t < BurnerBlockEntity.READY) {
            ItemStack out = WorldBatch.read(b.tube(), "distilled", Chemistry::distill);
            return PixelCanvas.mix(from, out.isEmpty() ? 0xDDE8EC : DrinkColor.of(out), t / BurnerBlockEntity.READY);
        }
        return PixelCanvas.mix(from, 0x2E2A18, Math.max(0, Math.min(1, (t - BurnerBlockEntity.WARN) / (BurnerBlockEntity.BURNT - BurnerBlockEntity.WARN))));
    }

    /** Lâmina (e as empilhadas em cima), com a mancha da cor do que está nela; canto do bloco na origem. */
    public static void slides(ItemStack base, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        one(base, pose, buffers, light);
        int i = 0;
        for (ItemStack s : WorldBatch.read(base, "pile", SlideItem::stacked)) {
            pose.translate(0, 0.56f / 16f, 0);
            pose.pushPose();
            // um pouco desencontradas, como uma pilha de verdade
            pose.translate(0.5, 0, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(i % 2 == 0 ? 7 : -5));
            pose.translate(-0.5, 0, -0.5);
            one(s, pose, buffers, light);
            pose.popPose();
            i++;
        }
        pose.popPose();
    }

    private static void one(ItemStack s, PoseStack pose, MultiBufferSource buffers, int light) {
        int color = WorldBatch.read(s, "stain", LabBenchRenderer::stain);
        if (color != -1) TablewareRender.disc(pose, buffers, light, color, 0.85f, 0.42f, 0.8f);
        TablewareRender.model(pose, buffers, "glass_slide", light, 0xFFFFFF);
    }

    public static final int BLOOD = 0x9C1414;

    /** Cor da mancha na lâmina; -1 se vazia. */
    public static int stain(ItemStack s) {
        SampleItem.Data d = SlideItem.sample(s);
        Virus v = SlideItem.virus(s);
        return v != null ? Liquids.PALETTE[v.body()] : d == null ? -1 : d.blood() ? BLOOD : d.liquids().isEmpty() ? 0xC98A86
                : Liquids.PALETTE[Liquids.colorCode(d.liquids().get(0).key())[0]];
    }
}
