package br.com.closelook.item;

import br.com.closelook.world.Drink;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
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
 * Garrafa de bebida alcoólica (vinho, whisky, vodka...): serve doses nos copos (na mão ou na mesa), dá para beber
 * no gargalo e fica de pé na mesa (agachado + clique). O efeito de beber vem do mod de efeitos (ver {@link #drink}).
 */
public class LiquorItem extends Item {
    /**
     * Cor da bebida, doses da garrafa, força de cada dose, e o formato da garrafa (meia largura e altura do corpo,
     * em 1/16 de bloco — os mesmos números do gerador de modelos {@code liquor_assets.py}).
     */
    public enum Liquor {
        RED_WINE("red_wine", 0x5A0F1E, 6, 2, 1.6f, 8f),
        WHITE_WINE("white_wine", 0xE6D27A, 6, 2, 1.6f, 8f),
        WHISKY("whisky", 0xB8661E, 8, 3, 1.9f, 6.5f),
        VODKA("vodka", 0xEEF4F6, 8, 3, 1.5f, 8.5f),
        RUM("rum", 0x7E3E16, 8, 3, 1.8f, 7f),
        GIN("gin", 0xE2F2EC, 8, 3, 1.8f, 7f),
        CACHACA("cachaca", 0xF1E4BC, 8, 3, 1.5f, 8.5f),
        TEQUILA("tequila", 0xEFCB6A, 8, 3, 1.7f, 6.5f),
        BEER("beer", 0xD99A1E, 2, 1, 1.1f, 6f);

        public final String id;
        public final int color, servings, strength;
        public final float half, body;

        Liquor(String id, int color, int servings, int strength, float half, float body) {
            this.id = id;
            this.color = color;
            this.servings = servings;
            this.strength = strength;
            this.half = half;
            this.body = body;
        }
    }

    public static final String DOSES = "closelook_doses";

    public final Liquor liquor;

    public LiquorItem(Liquor liquor, Properties props) {
        super(props);
        this.liquor = liquor;
    }

    public static boolean is(ItemStack s) {
        return s.getItem() instanceof LiquorItem;
    }

    /** Doses na garrafa (garrafa nova, sem etiqueta de doses, está cheia). */
    public static int doses(ItemStack s) {
        if (!(s.getItem() instanceof LiquorItem l)) return 0;
        CompoundTag t = s.getTag();
        return t == null || !t.contains(DOSES) ? l.liquor.servings : t.getInt(DOSES);
    }

    public static void setDoses(ItemStack s, int n) {
        s.getOrCreateTag().putInt(DOSES, Math.max(0, n));
    }

    /** O que vai para o copo: a bebida "pura" (garrafa sem etiqueta), para nome, cor e efeito. */
    public static ItemStack dose(ItemStack bottle) {
        return new ItemStack(bottle.getItem());
    }

    /** Serve uma dose no copo vazio; devolve o copo cheio (ou vazio se a garrafa acabou). */
    public static ItemStack pour(Player p, ItemStack bottle, ItemStack cup) {
        int n = doses(bottle);
        if (n <= 0 || cup.isEmpty() || Drink.filled(cup)) return ItemStack.EMPTY;
        ItemStack full = cup.copyWithCount(1);
        Drink.wash(full);
        Drink.fill(full, dose(bottle));
        Drink.setFiller(full, p.getName().getString());
        if (!p.getAbilities().instabuild) setDoses(bottle, n - 1);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.6f, 0.8f);
        return full;
    }

    /** Uma dose bebida: o que ela faz é com o mod de efeitos, se houver. */
    public static void drink(Player p, Liquor l) {
        br.com.closelook.api.DrinkRules.notifyDrank(p, new ItemStack(br.com.closelook.registry.ModItems.LIQUOR.get(l).get()));
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return stack.getTag() != null && stack.getTag().contains(DOSES) ? 1 : 16;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack bottle = player.getItemInHand(hand);
        ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        // Copo vazio na outra mão: serve uma dose.
        if (other.getItem() instanceof DrinkwareItem && !Drink.filled(other) && doses(bottle) > 0) {
            if (!level.isClientSide) {
                // De uma pilha de garrafas fechadas, abre só uma.
                ItemStack b = bottle.getCount() > 1 ? bottle.split(1) : bottle;
                ItemStack full = pour(player, b, other);
                other.shrink(1);
                if (b != bottle && !player.getInventory().add(b)) player.drop(b, false);
                if (!player.getInventory().add(full)) player.drop(full, false);
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
        if (doses(bottle) <= 0) return InteractionResultHolder.pass(bottle);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(bottle);
    }

    /** No gargalo: uma dose. */
    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (level.isClientSide || !(user instanceof Player p) || doses(stack) <= 0) return stack;
        ItemStack used = stack.getCount() > 1 ? stack.split(1) : stack;
        drink(p, liquor);
        if (!p.getAbilities().instabuild) setDoses(used, doses(used) - 1);
        if (used != stack && !p.getInventory().add(used)) p.drop(used, false);
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 32;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return br.com.closelook.entity.PlacedCassetteEntity.place(ctx);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        int n = doses(stack);
        tooltip.add(n > 0 ? Component.translatable("closelook.liquor.doses", n, liquor.servings).withStyle(ChatFormatting.GOLD)
                : Component.translatable("closelook.liquor.empty").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("closelook.liquor.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
