package br.com.closelook.client.lab;

import br.com.closelook.CloseLook;
import br.com.closelook.client.world.DrinkColor;
import br.com.closelook.client.world.TablewareRender;
import br.com.closelook.lab.SyringeItem;
import br.com.closelook.world.Drink;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * A injeção: a agulha chega, entra, o êmbolo desce e ela sai. Em si mesmo, a pessoa estende o braço e aplica nele; em outra,
 * estica a mão até ela. O desenho da seringa na mesa também sai daqui.
 */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SyringePose implements IClientItemExtensions {
    public static final SyringePose INSTANCE = new SyringePose();
    private static final HumanoidModel.ArmPose SELF = HumanoidModel.ArmPose.create("CLOSELOOK_INJECT_SELF", true, (m, who, arm) -> pose(m, who, arm, true));
    private static final HumanoidModel.ArmPose OTHER = HumanoidModel.ArmPose.create("CLOSELOOK_INJECT", false, (m, who, arm) -> pose(m, who, arm, false));

    private SyringePose() {
    }

    /** 0 longe, 1 com a agulha dentro. */
    private static float reach(float ticks) {
        float in = Mth.clamp(ticks / 8f, 0, 1), out = Mth.clamp((ticks - 23) / 5f, 0, 1);
        float k = in - out;
        return k * k * (3 - 2 * k);
    }

    private static float ticks(LivingEntity who) {
        return who.getTicksUsingItem() + Minecraft.getInstance().getFrameTime();
    }

    private static void pose(HumanoidModel<?> m, LivingEntity who, HumanoidArm arm, boolean self) {
        float k = reach(ticks(who)), s = arm == HumanoidArm.RIGHT ? 1 : -1;
        var hand = arm == HumanoidArm.RIGHT ? m.rightArm : m.leftArm;
        var other = arm == HumanoidArm.RIGHT ? m.leftArm : m.rightArm;
        if (self) {
            // um braço estendido à frente, o outro cruza até ele
            other.xRot = -1.15f;
            other.yRot = s * 0.18f;
            other.zRot = 0;
            hand.xRot = -1.05f - 0.12f * k;
            hand.yRot = -s * (0.45f + 0.35f * k);
            hand.zRot = 0;
        } else {
            hand.xRot = -1.1f - 0.4f * k + m.head.xRot * 0.6f;
            hand.yRot = m.head.yRot - s * 0.12f;
            hand.zRot = 0;
        }
    }

    /** De outros jogadores não chega em quem estão aplicando: vale quem está na mira deles. */
    private static boolean onSelf(LivingEntity who) {
        LivingEntity t = SyringeItem.target(who);
        if (t != null) return t == who;
        Vec3 eye = who.getEyePosition(), to = eye.add(who.getLookAngle().scale(4));
        return ProjectileUtil.getEntityHitResult(who.level(), who, eye, to, who.getBoundingBox().inflate(4), e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator()) == null;
    }

    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity who, InteractionHand hand, ItemStack s) {
        if (!who.isUsingItem() || who.getUsedItemHand() != hand) return null;
        return onSelf(who) ? SELF : OTHER;
    }

    // ------------------------------------------------------------------ o desenho

    /** Seringa em pé, agulha para baixo, canto do bloco na origem. {@code full} de 0 (êmbolo no fundo) a 1. */
    public static void draw(PoseStack pose, MultiBufferSource buffers, int light, int color, float full) {
        float y = 1.95f + 2.6f * full;
        if (color != -1 && full > 0.01f) TablewareRender.column(pose, buffers, light, color, 0.45f, 1.8f, y);
        pose.pushPose();
        pose.translate(0, y / 16f, 0);
        TablewareRender.model(pose, buffers, "syringe_plunger", light, 0xFFFFFF);
        pose.popPose();
        TablewareRender.model(pose, buffers, "syringe", light, 0xFFFFFF);
    }

    private static final int BLOOD = 0x8E1B1B;

    @SubscribeEvent
    public static void onHand(RenderHandEvent e) {
        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer p = mc.player;
        if (p == null || !p.isUsingItem() || !(p.getUseItem().getItem() instanceof SyringeItem)) return;
        e.setCanceled(true);
        if (e.getHand() != p.getUsedItemHand()) return;
        float t = p.getTicksUsingItem() + e.getPartialTick();
        boolean right = (p.getUsedItemHand() == InteractionHand.MAIN_HAND) == (p.getMainArm() == HumanoidArm.RIGHT);
        boolean filled = Drink.filled(p.getUseItem());
        float full = filled ? 1 - SyringeItem.push(t) : SyringeItem.push(t);
        int color = filled ? DrinkColor.liquid(p.getUseItem()) : BLOOD;
        firstPerson(mc, p, e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), right, onSelf(p), reach(t), full, color);
    }

    private static void firstPerson(Minecraft mc, AbstractClientPlayer p, PoseStack pose, MultiBufferSource buffers, int light, boolean right, boolean self, float k, float full, int color) {
        float s = right ? 1 : -1;
        pose.pushPose();
        if (self) {
            // o braço que recebe, atravessado embaixo da tela
            pose.pushPose();
            pose.translate(s * 0.20, -0.44, -1.02);
            pose.mulPose(Axis.YP.rotationDegrees(-s * 64));
            pose.mulPose(Axis.XP.rotationDegrees(6));
            arm(mc, pose, buffers, light, p, !right);
            pose.popPose();
            // a seringa chega pela diagonal, com a agulha para o braço
            pose.translate(s * (-0.06 + 0.30 * (1 - k)), -0.34 + 0.24 * (1 - k), -0.88);
            pose.mulPose(Axis.ZP.rotationDegrees(-s * 42));
            pose.mulPose(Axis.XP.rotationDegrees(14));
        } else {
            pose.translate(s * (0.30 - 0.14 * k), -0.30 + 0.06 * k, -0.62 - 0.42 * k);
            pose.mulPose(Axis.YP.rotationDegrees(s * 10));
            pose.mulPose(Axis.XP.rotationDegrees(82));
        }
        pose.pushPose();
        float size = 1.15f;
        pose.scale(size, size, size);
        pose.translate(-0.5, 1.2 / 16, -0.5);
        draw(pose, buffers, light, color, full);
        pose.popPose();
        // a mão de quem aplica, atrás do êmbolo
        pose.translate(0, 0.46 - 0.10 * (1 - full), 0);
        if (self) {
            // o cotovelo fica embaixo e de lado, sem tapar a seringa
            pose.mulPose(Axis.XP.rotationDegrees(-14));
            pose.mulPose(Axis.ZP.rotationDegrees(s * 42));
            pose.mulPose(Axis.YP.rotationDegrees(s * 48));
            pose.mulPose(Axis.XP.rotationDegrees(34));
        } else pose.mulPose(Axis.XP.rotationDegrees(-76));
        pose.translate(s * 0.02, -0.06, 0.10);
        arm(mc, pose, buffers, light, p, right);
        pose.popPose();
    }

    /** Um braço com a mão na origem, vindo de trás (de +Z). */
    private static void arm(Minecraft mc, PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, boolean right) {
        if (p.isInvisible()) return;
        PlayerRenderer r = (PlayerRenderer) mc.getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(p);
        float s = right ? 1 : -1;
        pose.pushPose();
        // o braço do modelo vai do ombro, em (∓5, 2) pixels, na direção +y
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.scale(0.9f, 0.9f, 0.9f);
        pose.translate(s * 0.3125, -0.75, 0);
        if (right) r.renderRightHand(pose, buffers, light, p);
        else r.renderLeftHand(pose, buffers, light, p);
        pose.popPose();
    }
}
