package br.com.bobeffects;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Etiquetas viram efeitos permanentes, e uma pancada forte derruba os óculos. */
@Mod.EventBusSubscriber(modid = BobEffects.MODID)
public final class BobEvents {
    private BobEvents() {
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.player.level().isClientSide) return;
        if (e.player.tickCount % 10 == 0) tags(e.player);
        if (e.player.tickCount % 20 == 0 && e.player.isAlive()) Habits.tick(e.player);
    }

    @SubscribeEvent
    public static void onRespawn(net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent e) {
        Habits.restore(e.getEntity());
    }

    @SubscribeEvent
    public static void onCommands(net.minecraftforge.event.RegisterCommandsEvent e) {
        HabitCommand.register(e.getDispatcher());
    }

    /** Quem tem a etiqueta sente sempre; tirou a etiqueta, passa. O que veio de poção ou comando não é mexido. */
    public static void tags(Player p) {
        CompoundTag ours = p.getPersistentData().getCompound(BobEffects.MODID);
        boolean changed = false;
        for (Symptom s : Symptom.values()) {
            int want = s.tagged(p), had = ours.getInt(s.id);
            if (want == 0 && had == 0) continue;
            MobEffect effect = BobEffects.EFFECTS.get(s).get();
            MobEffectInstance now = p.getEffect(effect);
            if (want == had && now != null && now.isInfiniteDuration()) continue;
            if (had != 0) p.removeEffect(effect);
            if (want != 0) p.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, want - 1, true, false, true));
            if (want == 0) ours.remove(s.id);
            else ours.putInt(s.id, want);
            changed = true;
        }
        if (changed) p.getPersistentData().put(BobEffects.MODID, ours);
        // quem é resistente também fica sóbrio na hora (a não ser que a etiqueta mande estar bêbado)
        if (p.getTags().contains(Drinks.RESISTANCE) && Symptom.DRUNK.tagged(p) == 0) p.removeEffect(BobEffects.EFFECTS.get(Symptom.DRUNK).get());
    }

    /** Bebida tomada direto da mão. Os copos e garrafas do Close Look avisam por conta própria. */
    @SubscribeEvent
    public static void onDrink(LivingEntityUseItemEvent.Finish e) {
        if (!(e.getEntity() instanceof Player p) || p.level().isClientSide || e.getItem().getItem() instanceof net.minecraft.world.item.PotionItem) return;
        if (!"closelook".equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.getItem().getItem()).getNamespace()))
            Drinks.drank(p, e.getItem().getItem());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || p.level().isClientSide || e.getAmount() <= BobConfig.GLASSES_FALL.get()) return;
        ItemStack worn = p.getItemBySlot(EquipmentSlot.HEAD);
        // se a pancada matou, o Minecraft decide sozinho se os itens caem
        if (!(worn.getItem() instanceof GlassesItem) || GlassesItem.hasStrap(worn) || e.getAmount() >= p.getHealth()) return;
        p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        ItemEntity drop = new ItemEntity(p.level(), p.getX(), p.getEyeY() - 0.2, p.getZ(), worn);
        var look = p.getLookAngle();
        drop.setDeltaMovement(look.x * 0.22 + p.getRandom().triangle(0, 0.08), 0.18, look.z * 0.22 + p.getRandom().triangle(0, 0.08));
        drop.setPickUpDelay(30);
        p.level().addFreshEntity(drop);
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.GLASS_HIT, SoundSource.PLAYERS, 0.9f, 1.5f);
    }
}
