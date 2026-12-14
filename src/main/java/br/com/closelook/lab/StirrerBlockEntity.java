package br.com.closelook.lab;

import br.com.closelook.item.LiquidVesselItem;
import br.com.closelook.world.Drink;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Agitador: um extrato com mais do mesmo fica mais forte; com água, mais fraco e mais demorado. Qualquer outro par
 * reage igual no conta-gotas.
 */
public class StirrerBlockEntity extends PharmacyBlock.Device {
    public static final int TICKS = 20 * 6;
    private ItemStack content = ItemStack.EMPTY, result = ItemStack.EMPTY;
    private int progress = -1;
    /** Giro do ímã, só no cliente. */
    public float angle, lastAngle;

    public StirrerBlockEntity(BlockPos pos, BlockState state) {
        super(Lab.STIRRER_BE.get(), pos, state);
    }

    public ItemStack content() {
        return content;
    }

    /** Como no visor: de 0 a 99 girando; 100 pronto; -1 vazio. */
    public int percent() {
        return progress >= 0 ? Math.min(99, progress * 100 / TICKS) : content.isEmpty() ? -1 : 100;
    }

    private static boolean water(ItemStack s) {
        return s.is(Items.POTION) && PotionUtils.getPotion(s) == Potions.WATER && !Chemistry.isChemical(s) || s.is(Items.WATER_BUCKET);
    }

    /** O que vira este produto com {@code added} (um produto ou água); vazio se nada muda. */
    public static ItemStack stir(ItemStack content, ItemStack added) {
        if (water(added)) return Chemistry.dilute(content);
        ItemStack strong = Chemistry.concentrate(content, added);
        if (!strong.isEmpty()) return strong;
        if (Chemistry.sameExtract(content, added)) return ItemStack.EMPTY;
        Chemistry.Mix m = Chemistry.mix(content, added);
        return m.outcome() == Chemistry.Outcome.NOTHING ? ItemStack.EMPTY : m.result();
    }

    private void say(Player p, String key, ChatFormatting color, Object... args) {
        p.displayClientMessage(Component.translatable("closelook.stirrer." + key, args).withStyle(color), true);
    }

    @Override
    public void interact(Player p, InteractionHand hand) {
        ItemStack held = p.getItemInHand(hand);
        if (progress >= 0) {
            say(p, "busy", ChatFormatting.AQUA, percent());
            return;
        }
        boolean vessel = held.getItem() instanceof LiquidVesselItem, free = p.getAbilities().instabuild;
        ItemStack in = vessel ? Drink.contents(held) : held;
        boolean product = vessel && Chemistry.isChemical(in) && Chemistry.kind(in) != Chemistry.Kind.BLOOD && Chemistry.kind(in) != Chemistry.Kind.SOFTENER;
        if (content.isEmpty()) {
            if (!product) {
                say(p, "empty", ChatFormatting.GRAY);
                return;
            }
            content = in.copy();
            if (!free) Drink.empty(held);
            level.playSound(null, worldPosition, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.7f, 1.3f);
            say(p, "holds", ChatFormatting.GREEN, content.getHoverName());
            changed();
            return;
        }
        if (vessel && !Drink.filled(held)) {
            ItemStack one = held.split(1);
            Drink.fill(one, content);
            if (held.isEmpty()) p.setItemInHand(hand, one);
            else give(p, one);
            content = ItemStack.EMPTY;
            level.playSound(null, worldPosition, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.7f, 1.3f);
            changed();
            return;
        }
        if (!product && !water(in)) {
            say(p, "waiting", ChatFormatting.GRAY, content.getHoverName());
            return;
        }
        ItemStack next = stir(content, in);
        if (next.isEmpty()) {
            say(p, water(in) ? "weakest" : Chemistry.sameExtract(content, in) ? "strongest" : "nothing", ChatFormatting.YELLOW);
            return;
        }
        if (!free) {
            if (vessel) Drink.empty(held);
            else {
                ItemStack rest = new ItemStack(held.is(Items.WATER_BUCKET) ? Items.BUCKET : Items.GLASS_BOTTLE);
                held.shrink(1);
                if (held.isEmpty()) p.setItemInHand(hand, rest);
                else give(p, rest);
            }
        }
        result = next;
        progress = 0;
        level.playSound(null, worldPosition, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.5f, 1.6f);
        changed();
    }

    @Override
    public void tick() {
        if (level.isClientSide) {
            lastAngle = angle;
            if (progress >= 0) angle += 38;
        }
        if (progress < 0) return;
        progress++;
        if (!level.isClientSide && progress >= TICKS) finish();
    }

    /** Termina já (também usado nos testes). */
    public void finish() {
        content = result;
        result = ItemStack.EMPTY;
        progress = -1;
        level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.6f, 1.4f);
        changed();
    }

    @Override
    public void dropContents() {
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        t.put("content", content.save(new CompoundTag()));
        t.put("result", result.save(new CompoundTag()));
        t.putInt("progress", progress);
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        content = ItemStack.of(t.getCompound("content"));
        result = ItemStack.of(t.getCompound("result"));
        progress = t.contains("progress") ? t.getInt("progress") : -1;
    }
}
