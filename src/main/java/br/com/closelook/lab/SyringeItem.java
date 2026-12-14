package br.com.closelook.lab;

import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.item.LiquidVesselItem;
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
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Seringa: puxa o produto do tubo ou frasco da outra mão. Segurar o botão aplica em si mesmo; mirando em alguém, aplica
 * nele. Vazia, tira sangue (agachado, o próprio). Quem recebe sangue dos outros depende do tipo: ver {@link BloodType}.
 * Usada, guarda o resto e o DNA de quem recebeu até ser lavada.
 */
public class SyringeItem extends Item {
    /** Quanto leva para esvaziar ou encher. */
    public static final int TICKS = 28;
    private static final double REACH = 4.5;

    /** O que cada um está fazendo com a seringa agora: em quem, e se está tirando sangue. Um mapa para cada lado do jogo. */
    private record Act(LivingEntity target, boolean draw) {
    }

    private static final java.util.Map<LivingEntity, Act> ACTS = new java.util.WeakHashMap<>(), CLIENT_ACTS = new java.util.WeakHashMap<>();

    private static java.util.Map<LivingEntity, Act> acts(Level level) {
        return level.isClientSide ? CLIENT_ACTS : ACTS;
    }

    public SyringeItem(Properties props) {
        super(props);
    }

    /** Começa a aplicar (ou a tirar sangue) em alguém; em si mesmo, {@code target} é a própria pessoa. */
    private static void start(Player p, InteractionHand hand, LivingEntity target, boolean draw) {
        if (p.isUsingItem()) return;
        acts(p.level()).put(p, new Act(target, draw));
        p.startUsingItem(hand);
    }

    /** Em quem a pessoa está aplicando; ela mesma se for em si, nulo se não dá para saber (outro jogador, visto daqui). */
    @Nullable
    public static LivingEntity target(LivingEntity who) {
        Act a = acts(who.level()).get(who);
        return a == null || !who.isUsingItem() ? null : a.target;
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack s, int left) {
        Act a = acts(level).get(who);
        if (a == null || a.target == who) return;
        // quem recebe saiu de perto, ou quem aplica olhou para outro lado
        Vec3 to = a.target.getBoundingBox().getCenter().subtract(who.getEyePosition());
        if (!a.target.isAlive() || a.target.level() != level || to.lengthSqr() > REACH * REACH || to.lengthSqr() > 1 && to.normalize().dot(who.getLookAngle()) < 0.5) who.stopUsingItem();
    }

    @Override
    public void onStopUsing(ItemStack s, LivingEntity who, int left) {
        if (left > 0) acts(who.level()).remove(who);
    }

    @Override
    public int getMaxStackSize(ItemStack s) {
        return Drink.filled(s) || Drink.dirty(s) ? 1 : 16;
    }

    private static boolean drawable(ItemStack other) {
        return other.getItem() instanceof LiquidVesselItem && Drink.contents(other).getItem() instanceof PotionItem;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack self = p.getItemInHand(hand), other = p.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (Drink.filled(self)) {
            start(p, hand, p, false);
            return InteractionResultHolder.consume(self);
        }
        // Agachado, com a seringa vazia: tira o próprio sangue.
        if (p.isShiftKeyDown() && other.isEmpty()) {
            start(p, hand, p, true);
            return InteractionResultHolder.consume(self);
        }
        if (!drawable(other)) return InteractionResultHolder.pass(self);
        if (!level.isClientSide) {
            ItemStack one = self.split(1);
            Drink.wash(one);
            Drink.fill(one, Drink.contents(other));
            if (!p.getAbilities().instabuild) Drink.empty(other);
            if (self.isEmpty()) p.setItemInHand(hand, one);
            else if (!p.getInventory().add(one)) p.drop(one, false);
            level.playSound(null, p.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.6f, 1.8f);
        }
        return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack copy, Player p, LivingEntity target, InteractionHand hand) {
        // no criativo chega aqui uma cópia: vale a da mão
        ItemStack s = p.getItemInHand(hand);
        if (!target.isAlive()) return InteractionResult.PASS;
        start(p, hand, target, !Drink.filled(s));
        return InteractionResult.CONSUME;
    }

    /** Enche uma seringa vazia com o sangue de alguém. */
    public static void draw(Player p, InteractionHand hand, LivingEntity from) {
        ItemStack self = p.getItemInHand(hand), one = self.split(1);
        Drink.wash(one);
        Drink.fill(one, Chemistry.blood(from));
        if (self.isEmpty()) p.setItemInHand(hand, one);
        else if (!p.getInventory().add(one)) p.drop(one, false);
        from.level().playSound(null, from.blockPosition(), SoundEvents.BEE_STING, SoundSource.PLAYERS, 0.4f, 1.2f);
        p.displayClientMessage(Component.translatable("closelook.syringe.blood", from.getName()).withStyle(ChatFormatting.DARK_RED), true);
    }

    public static void inject(ItemStack s, LivingEntity who) {
        ItemStack in = Drink.contents(s).copy();
        transfuse(who, in);
        Chemistry.apply(who, in);
        for (var f : br.com.closelook.api.LabExtras.TAKEN) f.accept(who, in);
        if (who instanceof Player p) Drink.markDrunk(s, p);
        else Drink.empty(s);
        who.level().playSound(null, who.blockPosition(), SoundEvents.BEE_STING, SoundSource.PLAYERS, 0.5f, 1.7f);
    }

    /** Sangue de outra pessoa: do tipo certo recupera; do errado, o corpo rejeita. O que há no sangue vai junto de qualquer jeito. */
    private static void transfuse(LivingEntity who, ItemStack blood) {
        String donor = Chemistry.donor(blood);
        if (donor.isEmpty() || !(who instanceof Player p) || donor.equals(who.getName().getString())) return;
        BloodType from = BloodType.of(donor), to = BloodType.of(p.getName().getString());
        if (!Chemistry.beast(blood) && from.suits(to)) {
            p.heal(4);
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 8));
            p.displayClientMessage(Component.translatable("closelook.blood.good", to.name()).withStyle(ChatFormatting.GREEN), true);
            return;
        }
        p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 20 * 15));
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 20 * 120, 1));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 * 60));
        p.addEffect(new MobEffectInstance(MobEffects.POISON, 20 * 8));
        p.displayClientMessage(Component.translatable("closelook.blood.rejected").withStyle(ChatFormatting.RED), true);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack s, Level level, LivingEntity who) {
        Act a = acts(level).remove(who);
        if (level.isClientSide) return s;
        LivingEntity target = a == null ? who : a.target;
        boolean draw = a != null && a.draw;
        if (draw) {
            if (!(who instanceof Player p) || Drink.filled(s)) return s;
            InteractionHand hand = who.getUsedItemHand();
            draw(p, hand, target);
            return p.getItemInHand(hand);
        }
        if (!Drink.filled(s)) return s;
        inject(s, target);
        if (target != who && target instanceof Player other)
            other.displayClientMessage(Component.translatable("closelook.syringe.got", who.getDisplayName()).withStyle(ChatFormatting.YELLOW), true);
        return s;
    }

    @Override
    public int getUseDuration(ItemStack s) {
        return TICKS;
    }

    /** A animação é própria (ver {@link br.com.closelook.client.lab.SyringePose}). */
    @Override
    public UseAnim getUseAnimation(ItemStack s) {
        return UseAnim.NONE;
    }

    /** A agulha entra, o êmbolo anda, a agulha sai: quanto o êmbolo já andou, de 0 a 1. */
    public static float push(float ticks) {
        return net.minecraft.util.Mth.clamp((ticks - 8) / 14f, 0, 1);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack from, ItemStack to, boolean changed) {
        return changed || !from.is(to.getItem());
    }

    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(br.com.closelook.client.lab.SyringePose.INSTANCE);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return PlacedCassetteEntity.place(ctx);
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        if (Drink.filled(s)) tooltip.add(Component.translatable("closelook.drink.with", Drink.contents(s).getHoverName()).withStyle(ChatFormatting.GOLD));
        else if (Drink.dirty(s)) tooltip.add(Component.translatable("closelook.syringe.used").withStyle(ChatFormatting.DARK_RED));
        tooltip.add(Component.translatable("item.closelook.syringe.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
