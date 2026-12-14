package br.com.bobeffects.client;

import br.com.bobeffects.RollingPaperItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/**
 * Enrolando a seda: em primeira pessoa ela vem para o meio da tela, atravessada, e rola entre os dedos; visto de fora,
 * as duas mãos trabalham juntas na frente do corpo.
 */
public final class RollingHands implements IClientItemExtensions {
    public static final RollingHands INSTANCE = new RollingHands();

    private RollingHands() {
    }

    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity who, InteractionHand hand, ItemStack s) {
        return who.isUsingItem() && who.getUseItem() == s ? HumanoidModel.ArmPose.CROSSBOW_CHARGE : null;
    }

    @Override
    public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer p, HumanoidArm arm, ItemStack s, float partial, float equip, float swing) {
        if (!p.isUsingItem() || p.getUseItem() != s) return false;
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float used = RollingPaperItem.TICKS - (p.getUseItemRemainingTicks() - partial + 1);
        float in = Mth.clamp(used / 8f, 0, 1);
        in = in * in * (3 - 2 * in);
        // o vaivém dos dedos começa depois que o fumo está na seda
        float rub = used > RollingPaperItem.TICKS * 0.4f ? Mth.sin(used * 0.55f) : 0;
        pose.translate(side * Mth.lerp(in, 0.56f, 0.02f), Mth.lerp(in, -0.52f, -0.30f) + rub * 0.008f, Mth.lerp(in, -0.72f, -0.62f) + rub * 0.015f);
        pose.mulPose(Axis.XP.rotationDegrees(in * 42f));
        pose.mulPose(Axis.YP.rotationDegrees(side * in * 90f));
        pose.mulPose(Axis.ZP.rotationDegrees(rub * 13f));
        return true;
    }
}
