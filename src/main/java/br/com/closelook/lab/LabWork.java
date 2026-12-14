package br.com.closelook.lab;

import br.com.closelook.item.LiquidVesselItem;
import br.com.closelook.registry.ModItems;
import br.com.closelook.world.Drink;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** O que se faz com tubos e frascos à mão: misturar, pôr na comida e prensar comprimido. Só no servidor. */
public final class LabWork {
    private LabWork() {
    }

    /** Despeja {@code from} em {@code into}; os dois já têm produto químico. Devolve se reagiu (e {@code from} deve esvaziar). */
    public static boolean pour(Player p, ItemStack from, ItemStack into, Vec3 at) {
        Chemistry.Mix m = Chemistry.mix(Drink.contents(into), Drink.contents(from));
        boolean done = m.outcome() != Chemistry.Outcome.NOTHING;
        if (done) Drink.fill(into, m.result());
        p.displayClientMessage(Component.translatable("closelook.chem.mix." + m.outcome().name().toLowerCase(java.util.Locale.ROOT), m.result().getHoverName())
                .withStyle(switch (m.outcome()) {
                    case SPOILED -> ChatFormatting.RED;
                    case WEAKENED -> ChatFormatting.YELLOW;
                    case NOTHING -> ChatFormatting.GRAY;
                    default -> ChatFormatting.GREEN;
                }), true);
        if (!done || !(p.level() instanceof ServerLevel sl)) return done;
        boolean bad = m.outcome() == Chemistry.Outcome.SPOILED;
        ParticleOptions puff = bad ? ParticleTypes.SMOKE : ParticleTypes.BUBBLE_POP;
        sl.sendParticles(puff, at.x, at.y + 0.1, at.z, 14, 0.05, 0.08, 0.05, 0.01);
        sl.playSound(null, at.x, at.y, at.z, bad ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.6f, bad ? 1.5f : 1.6f);
        return true;
    }

    /** Pinga o conteúdo do frasco numa unidade da comida. Por fora a comida continua igual. */
    public static boolean dose(Player p, ItemStack vessel, ItemStack food) {
        ItemStack drink = Drink.isCoffee(vessel) ? ItemStack.EMPTY : Drink.contents(vessel);
        if (drink.isEmpty()) {
            p.displayClientMessage(Component.translatable("closelook.vial.only_liquids"), true);
            return false;
        }
        ItemStack one = food.copyWithCount(1);
        Drink.SeasonResult r = Drink.dose(one, drink, p.getName().getString());
        if (r != Drink.SeasonResult.OK) {
            p.displayClientMessage(Component.translatable("closelook.vial." + r.name().toLowerCase(java.util.Locale.ROOT)), true);
            return false;
        }
        food.shrink(1);
        if (!p.getInventory().add(one)) p.drop(one, false);
        if (!p.getAbilities().instabuild) Drink.empty(vessel);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.6f, 1.5f);
        p.displayClientMessage(Component.translatable("closelook.chem.dosed", drink.getHoverName(), one.getHoverName()), true);
        return true;
    }

    /** O produto de outro mod que sai deste extrato com esta base (balinha, cristal...); nulo se não há. */
    @javax.annotation.Nullable
    private static ItemStack special(ItemStack vessel, ItemStack base) {
        ItemStack drink = Drink.contents(vessel);
        if (Chemistry.kind(drink) != Chemistry.Kind.EXTRACT) return null;
        var in = Chemistry.effects(drink);
        if (in.size() == 1) for (var r : br.com.closelook.api.LabExtras.PRESSES)
            if (base.is(r.base().get()) && in.get(0).getEffect() == r.effect().get()) return r.result().get();
        return null;
    }

    /** Alguma coisa se faz juntando este tubo com o que está na outra mão? */
    public static boolean presses(ItemStack vessel, ItemStack base) {
        if (base.is(Items.SLIME_BALL)) return Chemistry.kind(Drink.contents(vessel)) == Chemistry.Kind.BASE;
        if (Chemistry.kind(Drink.contents(vessel)) == Chemistry.Kind.SOFTENER) return false;
        return Chemistry.isChemical(Drink.contents(vessel)) && Chemistry.kind(Drink.contents(vessel)) != Chemistry.Kind.BLOOD
                && (base.is(Items.SUGAR) || special(vessel, base) != null);
    }

    /** Açúcar e um produto químico: um comprimido. */
    public static boolean press(Player p, ItemStack vessel, ItemStack sugar) {
        ItemStack drink = Drink.contents(vessel);
        if (!presses(vessel, sugar)) return false;
        if (sugar.is(Items.SLIME_BALL)) {
            if (!p.getAbilities().instabuild) sugar.shrink(1);
            Drink.fill(vessel, Chemistry.softener());
            p.level().playSound(null, p.blockPosition(), SoundEvents.SLIME_BLOCK_PLACE, SoundSource.PLAYERS, 0.6f, 1.6f);
            p.displayClientMessage(Component.translatable("closelook.chem.softened"), true);
            return true;
        }
        ItemStack pill = special(vessel, sugar);
        if (pill == null) {
            pill = new ItemStack(Lab.PILL.get());
            Drink.fill(pill, drink);
            Drink.setFiller(pill, p.getName().getString());
        }
        if (!p.getAbilities().instabuild) {
            sugar.shrink(1);
            Drink.empty(vessel);
        }
        if (!p.getInventory().add(pill)) p.drop(pill, false);
        p.level().playSound(null, p.blockPosition(), SoundEvents.SAND_PLACE, SoundSource.PLAYERS, 0.7f, 1.6f);
        return true;
    }

    /** Alguma coisa do laboratório que se descarta na lixeira? Devolve o que volta para a mão (vazio: foi tudo fora) ou nulo. */
    @javax.annotation.Nullable
    public static ItemStack discard(ItemStack s) {
        if (s.getItem() instanceof br.com.closelook.item.SampleItem || s.getItem() instanceof PillItem
                || s.getItem() instanceof TestStripItem && TestStripItem.used(s)) return ItemStack.EMPTY;
        if (s.getItem() instanceof SlideItem && !SlideItem.isEmpty(s) && SlideItem.stacked(s).isEmpty()) return new ItemStack(Lab.SLIDE.get());
        if (s.getItem() instanceof MedicineItem && MedicineItem.count(s) > 0) return new ItemStack(s.getItem());
        if (s.getItem() instanceof SyringeItem && (Drink.filled(s) || Drink.dirty(s))) return new ItemStack(Lab.SYRINGE.get());
        if (s.getItem() instanceof LiquidVesselItem v && Drink.filled(s)) return new ItemStack(v.vial ? ModItems.SEASONING_VIAL.get() : ModItems.TEST_TUBE.get());
        return null;
    }
}
