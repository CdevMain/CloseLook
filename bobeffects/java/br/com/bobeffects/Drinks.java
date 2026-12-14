package br.com.bobeffects;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Quais bebidas embebedam, com que chance e com que força. As regras ficam no mundo; o que não foi mudado segue o padrão.
 * Quem tem a etiqueta {@link #RESISTANCE} bebe à vontade e não sente nada.
 */
public final class Drinks extends SavedData {
    public static final String RESISTANCE = "alcohol_resistance";
    private static final int MINUTE = 20 * 60, MAX = 10 * MINUTE;

    /** {@code chance} de 0 a 100; {@code strength} de 1 a 3; {@code extra}: sintoma que vem junto, ou "". */
    public record Rule(int chance, int strength, String extra) {
    }

    private static final Rule NOTHING = new Rule(0, 1, ""), UNKNOWN = new Rule(50, 1, "");
    private static final Map<String, Rule> DEFAULTS = Map.of(
            "closelook:beer", new Rule(25, 1, ""),
            "closelook:white_wine", new Rule(40, 1, ""),
            "closelook:red_wine", new Rule(45, 1, "fever"),
            "closelook:gin", new Rule(60, 2, "chills"),
            "closelook:whisky", new Rule(65, 2, "fever"),
            "closelook:rum", new Rule(65, 2, "dizziness"),
            "closelook:vodka", new Rule(70, 2, "faintness"),
            "closelook:tequila", new Rule(70, 3, "pain"),
            "closelook:cachaca", new Rule(75, 3, "dizziness"));
    /** Palavras inteiras no nome técnico que, em outros mods, querem dizer álcool. */
    private static final Set<String> WORDS = Set.of("wine", "beer", "ale", "mead", "vodka", "whisky", "whiskey", "rum", "gin", "tequila",
            "cachaca", "sake", "brandy", "cognac", "champagne", "absinthe", "liquor", "vinho", "cerveja");

    private final Map<String, Rule> changed = new HashMap<>();

    public static Drinks get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Drinks::load, Drinks::new, "bobeffects_drinks");
    }

    private static Drinks load(CompoundTag t) {
        Drinks d = new Drinks();
        for (String k : t.getAllKeys()) {
            CompoundTag r = t.getCompound(k);
            d.changed.put(k, clean(new Rule(r.getInt("chance"), r.getInt("strength"), r.getString("extra"))));
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        changed.forEach((k, r) -> {
            CompoundTag c = new CompoundTag();
            c.putInt("chance", r.chance());
            c.putInt("strength", r.strength());
            c.putString("extra", r.extra());
            t.put(k, c);
        });
        return t;
    }

    private static Rule clean(Rule r) {
        return new Rule(Math.max(0, Math.min(100, r.chance())), Math.max(1, Math.min(3, r.strength())), extras().contains(r.extra()) ? r.extra() : "");
    }

    /** Bebida alcoólica por padrão (sem olhar o que a administração mudou neste mundo)? */
    public static boolean alcoholic(Item i) {
        return DEFAULTS.containsKey(BuiltInRegistries.ITEM.getKey(i).toString());
    }

    /** O que pode acompanhar a bebedeira. */
    public static List<String> extras() {
        List<String> out = new ArrayList<>(List.of(""));
        for (Symptom s : Symptom.values()) if (s.ordinal() < Symptom.DRUNK.ordinal() && s != Symptom.MYOPIA || s == Symptom.EUPHORIA) out.add(s.id);
        return out;
    }

    public Rule rule(String id) {
        Rule r = changed.get(id);
        if (r != null) return r;
        r = DEFAULTS.get(id);
        if (r != null) return r;
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key != null && !key.getNamespace().equals("closelook")) for (String w : key.getPath().split("[_/.-]")) if (WORDS.contains(w)) return UNKNOWN;
        return NOTHING;
    }

    public void set(String id, @Nullable Rule r) {
        if (r == null) changed.remove(id);
        else changed.put(id, clean(r));
        setDirty();
    }

    /** Tudo que se bebe neste jogo (menos poções, que já têm o efeito delas) e o que a administração acrescentou. */
    public List<String> all() {
        Set<String> out = new java.util.HashSet<>(changed.keySet());
        for (Item i : BuiltInRegistries.ITEM) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(i);
            boolean drink = id.getNamespace().equals("closelook") ? DEFAULTS.containsKey(id.toString())
                    : !(i instanceof PotionItem) && i.getUseAnimation(i.getDefaultInstance()) == UseAnim.DRINK;
            if (drink) out.add(id.toString());
        }
        return out.stream().sorted(Comparator.comparing((String s) -> rule(s).chance() == 0).thenComparing(s -> s)).toList();
    }

    /** Uma dose: se a sorte mandar, fica bêbado; quem já estava fica mais, e por mais tempo. */
    public static void drank(Player p, Item drink) {
        if (p.getServer() == null || p.getTags().contains(RESISTANCE)) return;
        Rule r = get(p.getServer()).rule(BuiltInRegistries.ITEM.getKey(drink).toString());
        // a sorte decide a bebedeira; o costume vem de qualquer jeito
        if (r.chance() > 0) Habits.use(p, Substance.ALCOHOL, 4 * r.strength());
        if (r.chance() <= 0 || p.getRandom().nextInt(100) >= r.chance()) return;
        MobEffect drunk = BobEffects.EFFECTS.get(Symptom.DRUNK).get();
        MobEffectInstance now = p.getEffect(drunk);
        if (now == null || !now.isInfiniteDuration()) {
            int level = now == null ? r.strength() / 3 : Math.min(2, now.getAmplifier() + 1);
            int time = Math.min(MAX, (now == null ? 0 : now.getDuration()) + r.strength() * MINUTE);
            p.addEffect(new MobEffectInstance(drunk, time, level, false, false, true));
        }
        for (Symptom s : Symptom.values())
            if (s.id.equals(r.extra())) p.addEffect(new MobEffectInstance(BobEffects.EFFECTS.get(s).get(), 20 * 20 * r.strength(), 0, false, false, true));
    }
}
