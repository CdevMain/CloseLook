package br.com.bobeffects.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/**
 * Cigarro em primeira pessoa: parado fica na mão, embaixo à direita; ao tragar a mão sobe e leva o cigarro até a boca
 * (embaixo do centro da tela, apontando para a frente), e volta antes de terminar a tragada.
 */
public final class CigaretteHand implements IClientItemExtensions {
    public static final CigaretteHand INSTANCE = new CigaretteHand();

    private CigaretteHand() {
    }

    /** 0 = na mão, 1 = na boca. */
    static float toMouth(LocalPlayer player, ItemStack stack, float partialTick) {
        if (!player.isUsingItem() || player.getUseItem() != stack) return 0;
        float total = stack.getUseDuration();
        float used = total - (player.getUseItemRemainingTicks() - partialTick + 1.0f);
        float up = Mth.clamp(used / 7f, 0, 1), down = Mth.clamp((total - used) / 6f, 0, 1);
        float p = Math.min(up, down);
        return p * p * (3 - 2 * p);
    }

    @Override
    public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm, ItemStack stack, float partialTick,
                                           float equipProcess, float swingProcess) {
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float p = toMouth(player, stack, partialTick);
        float swing = p == 0 ? Mth.sin(Mth.sqrt(swingProcess) * Mth.PI) : 0;
        pose.translate(side * Mth.lerp(p, 0.56f, 0.12f) - side * swing * 0.1f,
                Mth.lerp(p, -0.52f + equipProcess * -0.6f, -0.34f) + swing * 0.08f,
                Mth.lerp(p, -0.72f, -0.5f) - swing * 0.1f);
        pose.mulPose(Axis.YP.rotationDegrees(side * -22f * p));
        pose.mulPose(Axis.XP.rotationDegrees(6f * p - swing * 20f));
        return true;
    }
}
