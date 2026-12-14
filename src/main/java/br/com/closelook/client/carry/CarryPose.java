package br.com.closelook.client.carry;

import br.com.closelook.carry.Carry;
import br.com.closelook.carry.CaseItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/** Levando uma caixa, os dois braços vão para a frente. */
public final class CarryPose implements IClientItemExtensions {
    public static final CarryPose INSTANCE = new CarryPose();
    private static final HumanoidModel.ArmPose HOLD = HumanoidModel.ArmPose.create("CLOSELOOK_CARRY", true, (model, who, arm) -> {
        // sem isto, um clique balança o braço e leva a caixa junto, torta
        model.attackTime = 0;
        // depois desta pose o jogo ainda soma o balanço de quem está parado (e a inclinação de quem se agacha), e os braços
        // atravessavam a caixa: a conta dele é descontada antes, e o resultado fica imóvel
        float age = CarryPose.firstPerson ? 0 : who.tickCount + net.minecraft.client.Minecraft.getInstance().getFrameTime();
        float z = Mth.cos(age * 0.09f) * 0.05f + 0.05f, x = Mth.sin(age * 0.067f) * 0.05f, base = model.crouching ? -1.42f : -1.02f;
        model.rightArm.xRot = base - x;
        model.leftArm.xRot = base + x;
        model.rightArm.zRot = -z;
        model.leftArm.zRot = z;
        model.rightArm.yRot = model.leftArm.yRot = 0;
        // no braço fino o jogo empurra o item meio pixel para dentro: os braços abrem esse tanto e a caixa volta ao meio
        if (who instanceof net.minecraft.client.player.AbstractClientPlayer p && p.getModelName().equals("slim")) {
            model.rightArm.x -= 0.5f;
            model.leftArm.x += 0.5f;
        }
    });

    /** Os braços da própria tela são desenhados com a idade zero. */
    static boolean firstPerson;

    private CarryPose() {
    }

    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity who, InteractionHand hand, ItemStack s) {
        return hand == InteractionHand.MAIN_HAND && s.getItem() instanceof CaseItem c && c.kind == Carry.Kind.BOX ? HOLD : null;
    }
}
