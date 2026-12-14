package br.com.bobeffects;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Óculos de grau: clique direito põe no rosto. Ficam no lugar do capacete, como item — é assim que os modelos do CPM
 * mostram o que está na cabeça. A armação se tinge como couro. Com um cordão (linha) nunca caem.
 */
public class GlassesItem extends Item implements Equipable, DyeableLeatherItem {
    /** Óculos de outros mods também corrigem a vista, se estiverem nesta tag. */
    public static final TagKey<Item> CORRECTIVE = ItemTags.create(BobEffects.id("corrective_glasses"));
    private static final String STRAP = "strap";

    public GlassesItem(Properties p) {
        super(p);
    }

    public static boolean wearing(LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.HEAD).is(CORRECTIVE);
    }

    public static boolean hasStrap(ItemStack s) {
        return s.getTag() != null && s.getTag().getBoolean(STRAP);
    }

    public static ItemStack strapped(ItemStack s) {
        ItemStack out = s.copyWithCount(1);
        out.getOrCreateTag().putBoolean(STRAP, true);
        return out;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return swapWithEquipmentSlot(this, level, player, hand);
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.HEAD;
    }

    @Override
    public SoundEvent getEquipSound() {
        return SoundEvents.ARMOR_EQUIP_LEATHER;
    }

    @Override
    public int getColor(ItemStack s) {
        return hasCustomColor(s) ? DyeableLeatherItem.super.getColor(s) : 0x3A3432;
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> out, TooltipFlag flag) {
        out.add(Component.translatable("item.bobeffects.glasses.hint").withStyle(ChatFormatting.GRAY));
        out.add(Component.translatable(hasStrap(s) ? "item.bobeffects.glasses.strapped" : "item.bobeffects.glasses.loose").withStyle(ChatFormatting.DARK_GRAY));
    }
}
