package br.com.closelook.item;

import br.com.closelook.lab.Chemistry;
import br.com.closelook.lab.LabWork;
import br.com.closelook.world.Drink;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Tubo de ensaio e frasco pequeno: guardam um líquido sem bebê-lo. Com a bebida na outra mão, o clique enche
 * (a bebida é gasta). O tubo serve para estudar um líquido no laboratório (amostra sem DNA). O frasco guarda também
 * quem o encheu e tempera: clicando num copo com bebida (na outra mão ou na mesa), o líquido do frasco entra na
 * bebida (até 5 líquidos diferentes) e o frasco fica vazio.
 */
public class LiquidVesselItem extends Item {
    public final boolean vial;

    public LiquidVesselItem(boolean vial, Properties props) {
        super(props);
        this.vial = vial;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack vessel = player.getItemInHand(hand);
        ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (pours(vessel) && other.getItem() instanceof DrinkwareItem && Drink.filled(other)) {
            if (!level.isClientSide) seasonFrom(player, vessel, other);
            return InteractionResultHolder.sidedSuccess(vessel, level.isClientSide);
        }
        if (Drink.filled(vessel)) {
            boolean chemical = Chemistry.isChemical(Drink.contents(vessel));
            // Dois tubos com produto: despeja este no outro e eles reagem.
            if (chemical && other.getItem() instanceof LiquidVesselItem && other.getCount() == 1 && Chemistry.isChemical(Drink.contents(other))) {
                if (!level.isClientSide && LabWork.pour(player, vessel, other, player.getEyePosition().add(player.getLookAngle().scale(0.6)).add(0, -0.3, 0))
                        && !player.getAbilities().instabuild) Drink.empty(vessel);
                return InteractionResultHolder.sidedSuccess(vessel, level.isClientSide);
            }
            if (LabWork.presses(vessel, other)) {
                if (!level.isClientSide) LabWork.press(player, vessel, other);
                return InteractionResultHolder.sidedSuccess(vessel, level.isClientSide);
            }
            if (pours(vessel) && TablewareItem.isFood(other)) {
                if (!level.isClientSide) LabWork.dose(player, vessel, other);
                return InteractionResultHolder.sidedSuccess(vessel, level.isClientSide);
            }
            return InteractionResultHolder.pass(vessel);
        }
        // Seringa cheia (sangue, remédio) na outra mão: passa para o recipiente.
        if (other.getItem() instanceof br.com.closelook.lab.SyringeItem && Drink.filled(other)) {
            if (!level.isClientSide) {
                ItemStack one = vessel.split(1);
                Drink.fill(one, Drink.contents(other));
                if (vial) Drink.setFiller(one, player.getName().getString());
                Drink.empty(other);
                if (vessel.isEmpty()) player.setItemInHand(hand, one);
                else if (!player.getInventory().add(one)) player.drop(one, false);
                level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.6f, 1.6f);
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
        // No tubo também vai comida, amassada: dá para ferver e tirar os compostos dela.
        boolean mash = !vial && !Drink.pourable(other) && TablewareItem.isFood(other);
        if (!mash && !Drink.pourable(other)) return InteractionResultHolder.pass(vessel);
        if (!level.isClientSide) {
            ItemStack one = vessel.split(1);
            Drink.fillFrom(one, other);
            if (vial) Drink.setFiller(one, player.getName().getString());
            if (!player.getAbilities().instabuild) {
                ItemStack rest = Drink.container(other);
                other.shrink(1);
                if (!rest.isEmpty() && !player.getInventory().add(rest)) player.drop(rest, false);
            }
            if (vessel.isEmpty()) player.setItemInHand(hand, one);
            else if (!player.getInventory().add(one)) player.drop(one, false);
            level.playSound(null, player.blockPosition(), mash ? SoundEvents.SLIME_SQUISH_SMALL : SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.8f, 1.3f);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    /** Este recipiente põe o que tem em bebidas e comidas: o frasco, sempre; o tubo, só com produto do laboratório. */
    public static boolean pours(ItemStack s) {
        return s.getItem() instanceof LiquidVesselItem v && Drink.filled(s) && (v.vial || Chemistry.isChemical(Drink.contents(s)));
    }

    /** Despeja o frasco na bebida do copo (tempero). Mostra o motivo quando não dá. */
    public static boolean seasonFrom(Player player, ItemStack vialStack, ItemStack cup) {
        ItemStack drink = Drink.isCoffee(vialStack) ? ItemStack.EMPTY : Drink.contents(vialStack);
        if (drink.isEmpty()) {
            player.displayClientMessage(Component.translatable("closelook.vial.only_liquids"), true);
            return false;
        }
        Drink.SeasonResult r = Drink.season(cup, drink, Drink.filler(vialStack));
        if (r != Drink.SeasonResult.OK) {
            player.displayClientMessage(Component.translatable("closelook.vial." + r.name().toLowerCase()), true);
            return false;
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.6f, 1.5f);
        player.displayClientMessage(Component.translatable("closelook.vial.seasoned", drink.getHoverName(),
                Drink.additives(cup).size(), Drink.MAX_ADDITIVES), true);
        if (!player.getAbilities().instabuild) Drink.empty(vialStack);
        return true;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return br.com.closelook.entity.PlacedCassetteEntity.place(ctx);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        if (Drink.filled(stack))
            tooltip.add(Component.translatable("closelook.drink.with", Drink.drinkName(Drink.isCoffee(stack), Drink.contents(stack)))
                    .withStyle(ChatFormatting.GOLD));
        else tooltip.add(Component.translatable("closelook.drink.empty").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(vial ? "item.closelook.seasoning_vial.hint" : "item.closelook.test_tube.hint")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
