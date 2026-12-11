package br.com.closelook.item;

import br.com.closelook.world.Drink;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Copo, xícara, taça ou xícara de café. Vem vazio. Com uma bebida na outra mão, o clique enche (poções, leite,
 * mel e qualquer bebida de outro mod; grãos de cacau viram café). Cheio, segurar o clique bebe: os efeitos da bebida
 * valem e o recipiente fica sujo com o resto dela e com a marca de quem bebeu. Agachado + clique numa mesa: deixa
 * o recipiente ali.
 */
public class DrinkwareItem extends Item {
    public enum Kind {
        GLASS("drinking_glass"), MUG("mug"), WINE("wine_glass"), ESPRESSO("espresso_cup"), WHISKY("whisky_glass");

        public final String id;

        Kind(String id) {
            this.id = id;
        }
    }

    public final Kind kind;

    public DrinkwareItem(Kind kind, Properties props) {
        super(props);
        this.kind = kind;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack cup = player.getItemInHand(hand);
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack other = player.getItemInHand(otherHand);
        if (other.getItem() instanceof LiquidVesselItem v && v.vial && Drink.filled(cup) && Drink.filled(other)) {
            if (!level.isClientSide) LiquidVesselItem.seasonFrom(player, other, cup);
            return InteractionResultHolder.sidedSuccess(cup, level.isClientSide);
        }
        // Garrafa na outra mão: serve uma dose no copo.
        if (!Drink.filled(cup) && other.getItem() instanceof LiquorItem && LiquorItem.doses(other) > 0) {
            if (!level.isClientSide) {
                ItemStack b = other.getCount() > 1 ? other.split(1) : other;
                ItemStack full = LiquorItem.pour(player, b, cup);
                if (b != other && !player.getInventory().add(b)) player.drop(b, false);
                cup.shrink(1);
                if (cup.isEmpty()) player.setItemInHand(hand, full);
                else if (!player.getInventory().add(full)) player.drop(full, false);
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
        // Jarra na outra mão: serve uma dose no copo.
        if (!Drink.filled(cup) && TablewareItem.is(other, TablewareItem.Kind.JUG) && TablewareItem.servings(other) > 0) {
            if (!level.isClientSide) {
                ItemStack full = TablewareItem.pour(player, other, cup);
                cup.shrink(1);
                if (cup.isEmpty()) player.setItemInHand(hand, full);
                else if (!player.getInventory().add(full)) player.drop(full, false);
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
        if (!Drink.filled(cup) && Drink.pourable(other)) {
            if (!level.isClientSide) {
                // Separa um copo da pilha para encher.
                ItemStack one = cup.split(1);
                Drink.fillFrom(one, other);
                if (!player.getAbilities().instabuild) {
                    ItemStack rest = Drink.container(other);
                    other.shrink(1);
                    if (!rest.isEmpty() && !player.getInventory().add(rest)) player.drop(rest, false);
                }
                if (cup.isEmpty()) player.setItemInHand(hand, one);
                else if (!player.getInventory().add(one)) player.drop(one, false);
                level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.8f, 1.1f);
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
        if (Drink.filled(cup)) {
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(cup);
        }
        return InteractionResultHolder.pass(cup);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack cup, Level level, LivingEntity user) {
        if (level.isClientSide || !(user instanceof Player p) || !Drink.filled(cup)) return cup;
        // Um recipiente da pilha bebe; o sujo fica separado.
        ItemStack used = cup.getCount() > 1 ? cup.split(1) : cup;
        drink(p, used);
        if (used != cup && !p.getInventory().add(used)) p.drop(used, false);
        return cup;
    }

    /** Bebe o que está no copo (na mão ou na mesa, sentado): efeitos da bebida e dos temperos; o copo fica sujo. */
    public static void drink(Player p, ItemStack cup) {
        if (!Drink.filled(cup)) return;
        ItemStack drink = Drink.contents(cup);
        if (Drink.isCoffee(cup)) {
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 45, 0));
            p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 20 * 45, 0));
        } else {
            // A própria bebida faz efeito (poção, leite...); o que sobra dela (garrafa, balde) não volta: ficou no copo.
            Drink.applyEffects(p, drink);
        }
        // Temperos (frasco pequeno): cada um aplica os efeitos, sem matar.
        for (Drink.Additive a : Drink.additives(cup)) Drink.applyEffects(p, a.drink());
        Drink.markDrunk(cup, p);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 32;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return Drink.filled(stack) ? UseAnim.DRINK : UseAnim.NONE;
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
        for (Drink.Additive a : Drink.additives(stack))
            tooltip.add(Component.translatable("closelook.drink.additive", a.drink().getHoverName()).withStyle(ChatFormatting.DARK_PURPLE));
        if (Drink.dirty(stack)) tooltip.add(Component.translatable("closelook.drink.dirty").withStyle(ChatFormatting.DARK_RED));
        tooltip.add(Component.translatable("item.closelook.drinkware.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
