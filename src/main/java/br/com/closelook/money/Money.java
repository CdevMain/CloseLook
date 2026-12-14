package br.com.closelook.money;

import br.com.closelook.CloseLook;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * O dinheiro que o mod entende: o do Jack's Economy (quando instalado). Tudo em centavos. Outros mods entram pela
 * etiqueta {@code closelook:money}, só para aparecer como dinheiro nas maletas.
 */
public final class Money {
    public static final String JACK = "jackseconomy";
    public static final TagKey<Item> TAG = ItemTags.create(CloseLook.id("money"));

    /** Uma nota ou moeda: nome no Jack's Economy e valor em centavos. Do maior para o menor. */
    public record Unit(String id, long cents) {
        public boolean coin() {
            return cents < 100;
        }

        @Nullable
        public Item item() {
            return find(id);
        }

        /** O pacote daquele mod: {@link #PER_STACK} unidades num item só. */
        @Nullable
        public Item stack() {
            return find(id + "_stack");
        }

        @Nullable
        private static Item find(String path) {
            ResourceLocation key = new ResourceLocation(JACK, path);
            return ForgeRegistries.ITEMS.containsKey(key) ? ForgeRegistries.ITEMS.getValue(key) : null;
        }
    }

    public static final int PER_STACK = 9;
    public static final List<Unit> UNITS = List.of(new Unit("thousand_dollar_bill", 100000), new Unit("hundred_dollar_bill", 10000),
            new Unit("fifty_dollar_bill", 5000), new Unit("twenty_dollar_bill", 2000), new Unit("ten_dollar_bill", 1000), new Unit("five_dollar_bill", 500),
            new Unit("dollar_bill", 100), new Unit("quarter", 25), new Unit("dime", 10), new Unit("nickel", 5), new Unit("penny", 1));

    private static Map<Item, Long> values;

    private Money() {
    }

    /** Quanto vale uma unidade deste item, em centavos; 0 se não é dinheiro conhecido. */
    public static long cents(ItemStack s) {
        if (s.isEmpty()) return 0;
        if (values == null) {
            Map<Item, Long> m = new HashMap<>();
            for (Unit u : UNITS) {
                if (u.item() != null) m.put(u.item(), u.cents());
                if (u.stack() != null) m.put(u.stack(), u.cents() * PER_STACK);
            }
            values = m;
        }
        return values.getOrDefault(s.getItem(), 0L);
    }

    public static boolean is(ItemStack s) {
        return !s.isEmpty() && (s.is(TAG) || cents(s) > 0 || s.getItem() instanceof BundleItem);
    }

    /** Dinheiro ou fichas: no chão, ficam em monte. */
    public static boolean piles(ItemStack s) {
        return is(s) || s.getItem() instanceof ChipItem;
    }

    /** Uma nota solta (nem moeda, nem pacote). */
    public static boolean bill(ItemStack s) {
        for (Unit u : UNITS) if (!u.coin() && u.item() != null && s.is(u.item())) return true;
        return false;
    }

    /** "1.250,50", do jeito que se escreve dinheiro. */
    public static String text(long cents) {
        return String.format(java.util.Locale.GERMANY, "%,d,%02d", cents / 100, cents % 100);
    }

    /** O troco com o menor número de peças; o que não dá para trocar fica em {@code left[0]}. */
    public static Map<Unit, Integer> change(long cents, java.util.function.Predicate<Unit> has, long[] left) {
        Map<Unit, Integer> out = new java.util.LinkedHashMap<>();
        for (Unit u : UNITS) {
            if (cents < u.cents() || !has.test(u)) continue;
            out.put(u, (int) (cents / u.cents()));
            cents %= u.cents();
        }
        left[0] = cents;
        return out;
    }

    // ------------------------------------------------------------------ marcas

    /** Rasgada, suja, remendada ou com sangue. Ficam no próprio item, então não se misturam com as limpas. */
    public enum Mark {TORN, TAPED, DIRTY, BLOOD}

    private static final String MARKS = "closelook_note";

    public static boolean has(ItemStack s, Mark m) {
        var t = s.getTagElement(MARKS);
        return t != null && t.contains(m.name());
    }

    /** {@code who}: de quem é o sangue ("" se é tinta). */
    public static void mark(ItemStack s, Mark m, String who) {
        s.getOrCreateTagElement(MARKS).putString(m.name(), who);
    }

    public static void unmark(ItemStack s, Mark m) {
        var t = s.getTagElement(MARKS);
        if (t == null) return;
        t.remove(m.name());
        if (t.isEmpty()) s.removeTagKey(MARKS);
    }

    public static String blood(ItemStack s) {
        var t = s.getTagElement(MARKS);
        return t == null ? "" : t.getString(Mark.BLOOD.name());
    }
}
