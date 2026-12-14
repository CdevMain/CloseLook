package br.com.closelook.lab;

import br.com.closelook.entity.PlacedCassetteEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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
import java.util.EnumSet;
import java.util.List;

/**
 * Tira de teste: molhada num líquido, resto de copo, comida ou amostra, muda de cor conforme o tipo da substância
 * ({@link StripTest}). Uso único; o que foi testado continua intacto e a tira usada fica como prova.
 */
public class TestStripItem extends Item {
    private static final String TAG = "closelook_strip";
    private static final int FRESH = 0xF6F3EA, NEGATIVE = 0xE6DBA6;

    public TestStripItem(Properties props) {
        super(props);
    }

    public static boolean used(ItemStack s) {
        return s.getTagElement(TAG) != null;
    }

    public static EnumSet<StripTest.Kind> result(ItemStack s) {
        EnumSet<StripTest.Kind> out = EnumSet.noneOf(StripTest.Kind.class);
        CompoundTag t = s.getTagElement(TAG);
        if (t != null) for (StripTest.Kind k : StripTest.Kind.values()) if (t.getBoolean(k.id())) out.add(k);
        return out;
    }

    /** Cor de um quadradinho: branco sem uso, amarelado se não reagiu, a cor do tipo se reagiu. */
    public static int padColor(ItemStack s, int pad) {
        StripTest.Kind[] all = StripTest.Kind.values();
        if (pad < 0 || pad >= all.length || !used(s)) return FRESH;
        return result(s).contains(all[pad]) ? all[pad].color : NEGATIVE;
    }

    /** Molha uma tira nova da mão; devolve falso se a tira já foi usada ou o alvo não é coisa que se teste. */
    public static boolean dip(Player p, ItemStack strip, ItemStack target) {
        if (!(strip.getItem() instanceof TestStripItem) || used(strip)) return false;
        List<ItemStack> found = StripTest.substances(target);
        if (found == null) return false;
        if (p.level().isClientSide) return true;
        if (found.isEmpty()) {
            p.displayClientMessage(Component.translatable("closelook.strip.nothing").withStyle(ChatFormatting.GRAY), true);
            return true;
        }
        EnumSet<StripTest.Kind> kinds = StripTest.read(found);
        ItemStack wet = new ItemStack(strip.getItem());
        CompoundTag t = wet.getOrCreateTagElement(TAG);
        for (StripTest.Kind k : kinds) t.putBoolean(k.id(), true);
        if (!p.getAbilities().instabuild) strip.shrink(1);
        if (!p.getInventory().add(wet)) p.drop(wet, false);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.35f, 1.7f);
        p.displayClientMessage(describe(kinds), true);
        return true;
    }

    private static Component describe(EnumSet<StripTest.Kind> kinds) {
        if (kinds.isEmpty()) return Component.translatable("closelook.strip.negative").withStyle(ChatFormatting.GRAY);
        MutableComponent list = Component.empty();
        for (StripTest.Kind k : kinds) {
            if (!list.getSiblings().isEmpty()) list.append(", ");
            list.append(Component.translatable("closelook.strip." + k.id()).withStyle(st -> st.withColor(bright(k))));
        }
        return Component.translatable("closelook.strip.positive", list);
    }

    /** O azul da paleta é escuro demais para texto em fundo preto. */
    private static int bright(StripTest.Kind k) {
        return k == StripTest.Kind.ALCOHOL ? 0x7C9CFF : k == StripTest.Kind.POISON ? 0xFF6A62 : 0x6FD873;
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return used(stack) ? 1 : 16;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack self = player.getItemInHand(hand);
        ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (other.isEmpty() || !dip(player, self, other)) return InteractionResultHolder.pass(self);
        // Relê a mão: no último da pilha, o que foi entregue pode ter caído nela mesma.
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return PlacedCassetteEntity.place(ctx);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        if (!used(stack)) {
            tooltip.add(Component.translatable("item.closelook.test_strip.hint").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        EnumSet<StripTest.Kind> r = result(stack);
        for (StripTest.Kind k : StripTest.Kind.values())
            tooltip.add(Component.translatable("closelook.strip." + k.id()).append(": ")
                    .append(Component.translatable(r.contains(k) ? "closelook.strip.yes" : "closelook.strip.no"))
                    .withStyle(st -> r.contains(k) ? st.withColor(bright(k)) : st.withColor(ChatFormatting.GRAY)));
        tooltip.add(Component.translatable("closelook.strip.evidence").withStyle(ChatFormatting.DARK_GRAY));
    }
}
