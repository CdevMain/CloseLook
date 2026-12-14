package br.com.closelook.item;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Amostra coletada (copo, frasco, tubo de ensaio ou digital). Só mostra o código e a origem: o conteúdo só aparece
 * depois da análise no analisador de laboratório.
 */
public class SampleItem extends Item {
    public static final String TAG = "closelook_sample";
    public enum Source {
        CUP, VIAL, TUBE, PRINT, FOOD, JUG, BOTTLE, DISH, POOL, SYRINGE, BLOOD;

        /** Veio de comida (e não de um líquido): quadrados no laudo, migalhas no saquinho. */
        public boolean solid() {
            return this == FOOD || this == DISH;
        }
    }

    public record Liquid(String key, String name) {
    }

    public record Data(String code, Source source, List<Liquid> liquids, String dnaName) {
        /** É sangue: o que interessa nele é o DNA. */
        public boolean blood() {
            return source == Source.BLOOD || liquids.stream().anyMatch(l -> l.key().startsWith("closelook:blood"));
        }
    }

    public SampleItem(Properties props) {
        super(props);
    }

    public static String newCode(RandomSource r) {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder b = new StringBuilder("AM-");
        for (int i = 0; i < 5; i++) b.append(chars.charAt(r.nextInt(chars.length())));
        return b.toString();
    }

    public static void write(ItemStack stack, Data d) {
        CompoundTag t = stack.getOrCreateTagElement(TAG);
        t.putString("code", d.code());
        t.putString("src", d.source().name());
        ListTag list = new ListTag();
        for (Liquid l : d.liquids()) {
            CompoundTag c = new CompoundTag();
            c.putString("k", l.key());
            c.putString("n", l.name());
            list.add(c);
        }
        t.put("liq", list);
        t.putString("dna", d.dnaName());
    }

    @Nullable
    public static Data read(ItemStack stack) {
        CompoundTag t = stack.getTagElement(TAG);
        if (t == null || t.getString("code").isEmpty()) return null;
        Source src;
        try {
            src = Source.valueOf(t.getString("src"));
        } catch (IllegalArgumentException e) {
            src = Source.CUP;
        }
        List<Liquid> liq = new ArrayList<>();
        ListTag list = t.getList("liq", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) liq.add(new Liquid(list.getCompound(i).getString("k"), list.getCompound(i).getString("n")));
        return new Data(t.getString("code"), src, liq, t.getString("dna"));
    }

    /** Marca quando foi colhida, para saber se já passou do tempo. */
    public static void stamp(ItemStack stack, long gameTime) {
        stack.getOrCreateTagElement(TAG).putLong("time", gameTime);
    }

    /** Velha demais para analisar (o prazo é da configuração do servidor; 0 = nunca estraga). */
    public static boolean spoiled(ItemStack stack, long gameTime) {
        CompoundTag t = stack.getTagElement(TAG);
        if (t == null || !t.contains("time") || !br.com.closelook.config.CloseLookConfig.SERVER_SPEC.isLoaded()) return false;
        long days = br.com.closelook.config.CloseLookConfig.SERVER.sampleShelfDays.get();
        return days > 0 && gameTime - t.getLong("time") > days * 24000;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        Data d = read(stack);
        if (d == null) return;
        tooltip.add(Component.literal(d.code()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("closelook.sample.source." + d.source().name().toLowerCase()).withStyle(ChatFormatting.GRAY));
        if (level != null && spoiled(stack, level.getGameTime()))
            tooltip.add(Component.translatable("closelook.sample.spoiled").withStyle(ChatFormatting.DARK_RED));
        else tooltip.add(Component.translatable("item.closelook.sample.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
