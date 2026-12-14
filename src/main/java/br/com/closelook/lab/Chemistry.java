package br.com.closelook.lab;

import br.com.closelook.item.LiquidVesselItem;
import br.com.closelook.world.Drink;
import br.com.closelook.world.Liquids;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Química do laboratório. Cada efeito do jogo (do Minecraft ou de qualquer mod) é um composto com um código de cores
 * próprio. O bico de gás tira os compostos de uma bebida ou comida e deixa o extrato; a centrífuga separa um extrato em
 * compostos puros; e o extrato vai para outra comida ou bebida, vira antídoto, comprimido ou injeção.
 * <p>
 * Todo produto químico é, por dentro, uma poção do Minecraft com efeitos próprios: assim copos, pratos, tiras de teste e
 * amostras já sabem lidar com ele.
 */
public final class Chemistry {
    public enum Kind {EXTRACT, BASE, ANTIDOTE, WASTE, BLOOD, SOFTENER, CULTURE, VACCINE}

    /** O que aconteceu ao misturar dois produtos. */
    public enum Outcome {MIXED, WEAKENED, SPOILED, ANTIDOTE, NEUTRALIZED, VACCINE, NOTHING}

    public record Mix(Outcome outcome, ItemStack result) {
    }

    private static final String KIND = "closelook_chem", CURES = "closelook_cures", DONOR = "closelook_donor", BEAST = "closelook_beast", VIRUS = "closelook_virus";
    private static final String KEY = "closelook:";

    private Chemistry() {
    }

    // ------------------------------------------------------------------ produtos

    private static ItemStack make(Kind k, int color, Component name) {
        ItemStack s = new ItemStack(Items.POTION);
        s.getOrCreateTag().putString(KIND, k.name());
        s.getOrCreateTag().putInt(PotionUtils.TAG_CUSTOM_POTION_COLOR, color);
        s.setHoverName(name.copy().withStyle(st -> st.withItalic(false)));
        return s;
    }

    @Nullable
    public static Kind kind(ItemStack s) {
        CompoundTag t = s.getTag();
        if (t == null || !t.contains(KIND)) return null;
        try {
            return Kind.valueOf(t.getString(KIND));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Extrato, base, antídoto ou resíduo feito no laboratório. */
    public static boolean isChemical(ItemStack s) {
        return kind(s) != null;
    }

    private static Component names(Collection<MobEffect> effects) {
        MutableComponent out = Component.empty();
        for (MobEffect e : effects) {
            if (!out.getSiblings().isEmpty()) out.append(" + ");
            out.append(e.getDisplayName());
        }
        return out;
    }

    public static ItemStack extract(List<MobEffectInstance> effects) {
        if (effects.isEmpty()) return ItemStack.EMPTY;
        List<MobEffect> kinds = effects.stream().map(MobEffectInstance::getEffect).toList();
        ItemStack s = make(Kind.EXTRACT, PotionUtils.getColor(effects), Component.translatable("closelook.chem.extract", names(kinds)));
        PotionUtils.setCustomEffects(s, effects);
        return s;
    }

    /** Feita de leite fervido: sozinha não faz nada; com um extrato vira o antídoto dele. */
    public static ItemStack base() {
        return make(Kind.BASE, 0xF2EFE2, Component.translatable("closelook.chem.base"));
    }

    /** Cada antídoto tem a cor do que cura, clareada: dá para reconhecer o remédio pelo vidro. */
    public static int antidoteColor(Collection<MobEffect> cures) {
        float[] sum = new float[2];
        float light = 0;
        for (MobEffect e : cures) {
            int c = e.getColor();
            float[] hsb = java.awt.Color.RGBtoHSB(c >> 16 & 255, c >> 8 & 255, c & 255, null);
            // efeitos de cor apagada ganham um tom pelo código deles, para não saírem todos cinza
            float hue = hsb[1] < 0.2f ? Math.floorMod(id(e).hashCode(), 360) / 360f : hsb[0];
            sum[0] += (float) Math.cos(hue * Math.PI * 2);
            sum[1] += (float) Math.sin(hue * Math.PI * 2);
            light += 0.88f + (hsb[2] > 0.6f ? 0.07f : 0);
        }
        if (cures.isEmpty()) return 0xA8E8C8;
        float hue = (float) (Math.atan2(sum[1], sum[0]) / (Math.PI * 2));
        return java.awt.Color.HSBtoRGB(hue, 0.52f, light / cures.size()) & 0xFFFFFF;
    }

    public static ItemStack antidote(Collection<MobEffect> cures) {
        if (cures.isEmpty()) return ItemStack.EMPTY;
        ItemStack s = make(Kind.ANTIDOTE, antidoteColor(cures), Component.translatable("closelook.chem.antidote", names(cures)));
        ListTag l = new ListTag();
        for (MobEffect e : cures) l.add(StringTag.valueOf(id(e)));
        s.getOrCreateTag().put(CURES, l);
        return s;
    }

    /** Sangue tirado com a seringa: tudo que a pessoa tem no corpo agora, e o DNA dela. */
    public static ItemStack blood(LivingEntity who) {
        Map<MobEffect, MobEffectInstance> in = new LinkedHashMap<>();
        for (MobEffectInstance e : who.getActiveEffects())
            in.put(e.getEffect(), new MobEffectInstance(e.getEffect(), e.isInfiniteDuration() ? 600 : Math.max(20, Math.min(1200, e.getDuration())), e.getAmplifier()));
        for (MobEffect e : Infection.carried(who)) in.putIfAbsent(e, new MobEffectInstance(e, 600, 0));
        for (var f : br.com.closelook.api.LabExtras.BLOOD) for (MobEffectInstance e : f.apply(who)) in.putIfAbsent(e.getEffect(), e);
        ItemStack s = bloodOf(new ArrayList<>(in.values()));
        s.getOrCreateTag().putString(DONOR, who.getName().getString());
        if (!(who instanceof net.minecraft.world.entity.player.Player)) s.getOrCreateTag().putBoolean(BEAST, true);
        Virus v = Infection.in(who);
        if (v != null) s.getOrCreateTag().put(VIRUS, v.save());
        return s;
    }

    /** Sangue de bicho: nenhuma pessoa aceita. */
    public static boolean beast(ItemStack blood) {
        return blood.getTag() != null && blood.getTag().getBoolean(BEAST);
    }

    /** O vírus que vai junto neste sangue, cultura ou vacina; nulo se não há. */
    @Nullable
    public static Virus virus(ItemStack s) {
        return kind(s) != null && s.getTag().contains(VIRUS) ? Virus.load(s.getTag().getCompound(VIRUS)) : null;
    }

    private static Component title(Virus v) {
        return v.name().isEmpty() ? Component.translatable("closelook.virus.unnamed") : Component.literal(v.name());
    }

    /** Vírus colhido da lâmina, vivo, com os compostos que causa. */
    public static ItemStack culture(Virus v, List<MobEffect> symptoms) {
        ItemStack s = make(Kind.CULTURE, Liquids.PALETTE[v.body()], Component.translatable("closelook.chem.culture", title(v)));
        PotionUtils.setCustomEffects(s, symptoms.stream().filter(e -> !e.isInstantenous()).map(e -> new MobEffectInstance(e, 1200)).toList());
        s.getOrCreateTag().put(VIRUS, v.save());
        return s;
    }

    /** Cultura enfraquecida na base neutra: quem toma fica imune a este vírus. */
    public static ItemStack vaccine(Virus v) {
        int c = Liquids.PALETTE[v.body()];
        ItemStack s = make(Kind.VACCINE, ((c >> 16 & 255) + 480) / 3 << 16 | ((c >> 8 & 255) + 490) / 3 << 8 | ((c & 255) + 490) / 3, Component.translatable("closelook.chem.vaccine", title(v)));
        s.getOrCreateTag().put(VIRUS, v.save());
        return s;
    }

    private static ItemStack bloodOf(List<MobEffectInstance> in) {
        ItemStack s = make(Kind.BLOOD, 0x8E1B1B, Component.translatable("closelook.chem.blood"));
        PotionUtils.setCustomEffects(s, in);
        return s;
    }

    /** De quem é este sangue; "" se não é sangue. */
    public static String donor(ItemStack s) {
        return kind(s) == Kind.BLOOD ? s.getTag().getString(DONOR) : "";
    }

    /** Base neutra com slime: amolece sangue seco no papel. */
    public static ItemStack softener() {
        return make(Kind.SOFTENER, 0xBFE3C0, Component.translatable("closelook.chem.softener"));
    }

    public static ItemStack waste() {
        ItemStack s = make(Kind.WASTE, 0x5A5230, Component.translatable("closelook.chem.waste"));
        PotionUtils.setCustomEffects(s, List.of(new MobEffectInstance(MobEffects.CONFUSION, 20 * 12), new MobEffectInstance(MobEffects.POISON, 20 * 5)));
        return s;
    }

    static String id(MobEffect e) {
        var id = ForgeRegistries.MOB_EFFECTS.getKey(e);
        return id == null ? "unknown" : id.toString();
    }

    @Nullable
    static MobEffect effect(String id) {
        ResourceLocation r = ResourceLocation.tryParse(id);
        return r == null || !ForgeRegistries.MOB_EFFECTS.containsKey(r) ? null : ForgeRegistries.MOB_EFFECTS.getValue(r);
    }

    public static List<MobEffect> cures(ItemStack s) {
        List<MobEffect> out = new ArrayList<>();
        if (s.getTag() == null) return out;
        ListTag l = s.getTag().getList(CURES, Tag.TAG_STRING);
        for (int i = 0; i < l.size(); i++) {
            MobEffect e = effect(l.getString(i));
            if (e != null) out.add(e);
        }
        return out;
    }

    // ------------------------------------------------------------------ o que há em cada coisa

    /** Todos os atributos de uma comida, bebida ou poção, de qualquer mod, incluindo o que alguém pôs nela. */
    public static List<MobEffectInstance> effects(ItemStack s) {
        Map<MobEffect, MobEffectInstance> out = new LinkedHashMap<>();
        collect(s, out);
        return new ArrayList<>(out.values());
    }

    private static void collect(ItemStack s, Map<MobEffect, MobEffectInstance> out) {
        if (s.isEmpty() || kind(s) == Kind.WASTE) return;
        if (s.getItem() instanceof PotionItem) PotionUtils.getMobEffects(s).forEach(e -> add(out, e));
        var food = s.getItem().getFoodProperties(s, null);
        if (food != null) food.getEffects().forEach(p -> {
            if (p.getFirst() != null) add(out, p.getFirst());
        });
        if (s.is(Items.SUSPICIOUS_STEW) && s.getTag() != null) {
            ListTag list = s.getTag().getList("Effects", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag t = list.getCompound(i);
                MobEffect e = t.contains("forge:effect_id") ? effect(t.getString("forge:effect_id")) : MobEffect.byId(t.getInt("EffectId"));
                if (e != null) add(out, new MobEffectInstance(e, t.contains("EffectDuration") ? t.getInt("EffectDuration") : 160));
            }
        }
        for (var f : br.com.closelook.api.LabExtras.CONTENTS) for (MobEffectInstance e : f.apply(s)) add(out, e);
        for (Drink.Additive a : Drink.additives(s)) collect(a.drink(), out);
    }

    /** O mesmo efeito duas vezes: fica o mais forte (ou o mais longo). */
    private static void add(Map<MobEffect, MobEffectInstance> out, MobEffectInstance e) {
        MobEffectInstance old = out.get(e.getEffect());
        if (old == null || e.getAmplifier() > old.getAmplifier() || e.getAmplifier() == old.getAmplifier() && e.getDuration() > old.getDuration())
            out.put(e.getEffect(), new MobEffectInstance(e.getEffect(), e.getDuration(), e.getAmplifier()));
    }

    /** O que está dentro de um tubo, frasco, copo ou prato, com os temperos. */
    public static List<MobEffectInstance> effectsIn(ItemStack vessel) {
        Map<MobEffect, MobEffectInstance> out = new LinkedHashMap<>();
        collect(Drink.contents(vessel), out);
        for (Drink.Additive a : Drink.additives(vessel)) collect(a.drink(), out);
        return new ArrayList<>(out.values());
    }

    // ------------------------------------------------------------------ códigos e chaves

    /** As seis cores do composto deste efeito: sempre as mesmas, venha ele de onde vier. */
    public static int[] code(MobEffect e) {
        return Liquids.colorCode(KEY + "extract/" + id(br.com.closelook.api.LabExtras.SAME_COLORS.getOrDefault(e, e)));
    }

    /** Chave do líquido nas amostras; nulo se não é produto químico (vale a chave comum). */
    @Nullable
    public static String key(ItemStack s) {
        Kind k = kind(s);
        if (k == null) return null;
        StringBuilder b = new StringBuilder(KEY).append(k.name().toLowerCase(java.util.Locale.ROOT));
        String sep = "/";
        if (k == Kind.EXTRACT || k == Kind.BLOOD || k == Kind.CULTURE) for (MobEffectInstance e : PotionUtils.getCustomEffects(s)) {
            b.append(sep).append(id(e.getEffect())).append('~').append(e.getDuration()).append('~').append(e.getAmplifier());
            sep = "+";
        }
        if (k == Kind.ANTIDOTE) for (MobEffect e : cures(s)) {
            b.append(sep).append(id(e));
            sep = "+";
        }
        return b.toString();
    }

    /** A chave sem duração nem força: é dela que sai o código de cores. */
    public static String identity(String key) {
        return key.startsWith(KEY + "extract/") || key.startsWith(KEY + "blood/") || key.startsWith(KEY + "culture/") ? key.replaceAll("~-?\\d+", "") : key;
    }

    /** Refaz o produto a partir da chave; nulo se a chave não é de produto químico. */
    @Nullable
    public static ItemStack fromKey(String key) {
        if (!key.startsWith(KEY)) return null;
        int cut = key.indexOf('/');
        String k = key.substring(KEY.length(), cut < 0 ? key.length() : cut);
        if (k.equals("base")) return base();
        if (k.equals("waste")) return waste();
        if (cut < 0 && k.equals("blood")) return bloodOf(List.of());
        if (cut < 0 || !k.equals("extract") && !k.equals("antidote") && !k.equals("blood") && !k.equals("culture")) return null;
        List<MobEffectInstance> effects = new ArrayList<>();
        List<MobEffect> cures = new ArrayList<>();
        for (String part : key.substring(cut + 1).split("\\+")) {
            String[] p = part.split("~");
            MobEffect e = effect(p[0]);
            if (e == null) continue;
            cures.add(e);
            try {
                effects.add(new MobEffectInstance(e, p.length > 1 ? Integer.parseInt(p[1]) : 600, p.length > 2 ? Integer.parseInt(p[2]) : 0));
            } catch (NumberFormatException ignored) {
            }
        }
        return k.equals("extract") || k.equals("culture") ? extract(effects) : k.equals("blood") ? bloodOf(effects) : antidote(cures);
    }

    /** Códigos dos compostos que existem dentro de um líquido ou comida de uma amostra, sem dizer o nome deles. */
    public static List<int[]> compounds(String key) {
        List<int[]> out = new ArrayList<>();
        for (MobEffectInstance e : effects(StripTest.fromKey(key))) out.add(code(e.getEffect()));
        return out;
    }

    // ------------------------------------------------------------------ bico de gás

    /** O que sobra no tubo depois de ferver: os compostos, a base neutra (leite) ou nada. */
    public static ItemStack distill(ItemStack tube) {
        ItemStack in = Drink.contents(tube);
        if (Drink.isCoffee(tube) || in.isEmpty()) return ItemStack.EMPTY;
        Kind k = kind(in);
        if (k == Kind.BASE || k == Kind.ANTIDOTE || k == Kind.WASTE || k == Kind.SOFTENER || k == Kind.VACCINE) return in;
        List<MobEffectInstance> found = effectsIn(tube);
        // um extrato puro fervido outra vez pode virar outro (ver LabExtras)
        if (k == Kind.EXTRACT && found.size() == 1) {
            MobEffectInstance one = found.get(0);
            MobEffect next = br.com.closelook.api.LabExtras.REBOIL.get(one.getEffect());
            if (next != null) return extract(List.of(new MobEffectInstance(next, one.getDuration(), one.getAmplifier())));
        }
        if (!found.isEmpty()) return extract(found);
        return in.is(Items.MILK_BUCKET) ? base() : ItemStack.EMPTY;
    }

    /** Um extrato de vários compostos vira um tubo de cada; vazio se já é puro ou não é extrato. */
    public static List<ItemStack> split(ItemStack vessel) {
        List<ItemStack> out = new ArrayList<>();
        if (!(vessel.getItem() instanceof LiquidVesselItem) || kind(Drink.contents(vessel)) != Kind.EXTRACT) return out;
        List<MobEffectInstance> all = effectsIn(vessel);
        if (all.size() < 2) return out;
        for (MobEffectInstance e : all) {
            ItemStack t = new ItemStack(vessel.getItem());
            Drink.fill(t, extract(List.of(e)));
            out.add(t);
        }
        return out;
    }

    // ------------------------------------------------------------------ misturas

    /**
     * Mistura dois produtos. Entre extratos vale a mesma regra das gotas na lâmina ({@link Reaction}): cores opostas se
     * atacam, então dá para testar antes no microscópio. Com a base neutra sai o antídoto; com o antídoto, o efeito some.
     */
    public static Mix mix(ItemStack a, ItemStack b) {
        Kind ka = kind(a), kb = kind(b);
        if (ka == null || kb == null) return new Mix(Outcome.NOTHING, a);
        // a cultura na base neutra perde a força e vira vacina
        if (ka == Kind.CULTURE && kb == Kind.BASE) return new Mix(Outcome.VACCINE, vaccine(virus(a)));
        if (kb == Kind.CULTURE && ka == Kind.BASE) return new Mix(Outcome.VACCINE, vaccine(virus(b)));
        if (ka == Kind.CULTURE || kb == Kind.CULTURE || ka == Kind.VACCINE || kb == Kind.VACCINE) return new Mix(Outcome.NOTHING, a);
        if (ka == Kind.BLOOD || kb == Kind.BLOOD || ka == Kind.SOFTENER || kb == Kind.SOFTENER) return new Mix(Outcome.NOTHING, a);
        if (ka == Kind.WASTE || kb == Kind.WASTE) return new Mix(Outcome.SPOILED, waste());
        if (ka == Kind.BASE && kb == Kind.BASE) return new Mix(Outcome.NOTHING, a);
        if (ka == Kind.BASE || kb == Kind.BASE) {
            ItemStack other = ka == Kind.BASE ? b : a;
            if (kind(other) == Kind.ANTIDOTE) return new Mix(Outcome.NOTHING, a);
            return new Mix(Outcome.ANTIDOTE, antidote(effects(other).stream().map(MobEffectInstance::getEffect).toList()));
        }
        if (ka == Kind.ANTIDOTE && kb == Kind.ANTIDOTE) {
            Set<MobEffect> all = new LinkedHashSet<>(cures(a));
            all.addAll(cures(b));
            return new Mix(Outcome.MIXED, antidote(all));
        }
        if (ka == Kind.ANTIDOTE || kb == Kind.ANTIDOTE) {
            List<MobEffect> cures = cures(ka == Kind.ANTIDOTE ? a : b);
            List<MobEffectInstance> left = new ArrayList<>(effects(ka == Kind.ANTIDOTE ? b : a));
            if (!left.removeIf(e -> cures.contains(e.getEffect()))) return new Mix(Outcome.SPOILED, waste());
            return new Mix(Outcome.NEUTRALIZED, left.isEmpty() ? base() : extract(left));
        }
        List<MobEffectInstance> ea = effects(a), eb = effects(b);
        Map<MobEffect, MobEffectInstance> out = new LinkedHashMap<>();
        boolean hurt = survivors(ea, eb, out) | survivors(eb, ea, out);
        if (out.isEmpty()) return new Mix(Outcome.SPOILED, waste());
        return new Mix(hurt ? Outcome.WEAKENED : Outcome.MIXED, extract(new ArrayList<>(out.values())));
    }

    /** Força máxima que o agitador alcança (III) e duração máxima ao diluir. */
    public static final int MAX_FORCE = 2, MAX_TICKS = 20 * 60 * 10;

    /** Dois extratos com exatamente os mesmos compostos. */
    public static boolean sameExtract(ItemStack a, ItemStack b) {
        if (kind(a) != Kind.EXTRACT || kind(b) != Kind.EXTRACT) return false;
        Set<MobEffect> x = new java.util.HashSet<>(), y = new java.util.HashSet<>();
        effects(a).forEach(e -> x.add(e.getEffect()));
        effects(b).forEach(e -> y.add(e.getEffect()));
        return x.equals(y);
    }

    /** Extrato com mais do mesmo: cada composto sobe uma força, até {@link #MAX_FORCE}; vazio se não sobe nada. */
    public static ItemStack concentrate(ItemStack a, ItemStack b) {
        if (!sameExtract(a, b)) return ItemStack.EMPTY;
        Map<MobEffect, MobEffectInstance> all = new LinkedHashMap<>();
        effects(a).forEach(e -> add(all, e));
        effects(b).forEach(e -> add(all, e));
        boolean up = false;
        List<MobEffectInstance> out = new ArrayList<>();
        for (MobEffectInstance e : all.values()) {
            boolean can = e.getAmplifier() < MAX_FORCE;
            up |= can;
            out.add(new MobEffectInstance(e.getEffect(), e.getDuration(), e.getAmplifier() + (can ? 1 : 0)));
        }
        return up ? extract(out) : ItemStack.EMPTY;
    }

    /** Extrato com água: cada composto perde uma força e dura o dobro; vazio se já está no mais fraco. */
    public static ItemStack dilute(ItemStack a) {
        if (kind(a) != Kind.EXTRACT) return ItemStack.EMPTY;
        boolean down = false;
        List<MobEffectInstance> out = new ArrayList<>();
        for (MobEffectInstance e : effects(a)) {
            boolean can = e.getAmplifier() > 0;
            down |= can;
            out.add(!can ? e : new MobEffectInstance(e.getEffect(), e.getEffect().isInstantenous() ? e.getDuration() : Math.max(e.getDuration(), Math.min(MAX_TICKS, e.getDuration() * 2)), e.getAmplifier() - 1));
        }
        return down ? extract(out) : ItemStack.EMPTY;
    }

    /** Junta em {@code out} o que resiste ao contato com {@code others}; devolve se algo enfraqueceu ou sumiu. */
    private static boolean survivors(List<MobEffectInstance> mine, List<MobEffectInstance> others, Map<MobEffect, MobEffectInstance> out) {
        boolean hurt = false;
        for (MobEffectInstance e : mine) {
            List<int[]> against = new ArrayList<>();
            for (MobEffectInstance o : others) if (o.getEffect() != e.getEffect()) against.add(code(o.getEffect()));
            switch (Reaction.outcome(code(e.getEffect()), against)) {
                case STABLE -> add(out, e);
                case DAMAGED -> {
                    hurt = true;
                    add(out, e.getEffect().isInstantenous() ? new MobEffectInstance(e.getEffect(), e.getDuration(), Math.max(0, e.getAmplifier() - 1))
                            : new MobEffectInstance(e.getEffect(), Math.max(20, e.getDuration() / 2), e.getAmplifier()));
                }
                case DESTROYED -> hurt = true;
            }
        }
        return hurt;
    }

    // ------------------------------------------------------------------ no corpo

    /**
     * O que a poção ou o produto faz em quem toma, sem matar: dano instantâneo não vale e murchar vira veneno (que nunca
     * mata). O antídoto tira os efeitos que cura.
     */
    public static void apply(LivingEntity who, ItemStack potion) {
        Virus v = virus(potion);
        if (v != null && !who.level().isClientSide) {
            if (kind(potion) == Kind.VACCINE) Infection.vaccinate(who, v);
            else Infection.infect(who, v, PotionUtils.getMobEffects(potion).stream().map(MobEffectInstance::getEffect).toList());
        }
        // a cultura não faz nada na hora: os sintomas vêm com o vírus
        if (kind(potion) == Kind.CULTURE || kind(potion) == Kind.VACCINE) return;
        List<MobEffect> cures = cures(potion);
        for (MobEffect e : cures) who.removeEffect(e);
        if (!cures.isEmpty() && !who.level().isClientSide) Infection.treat(who, cures);
        if (kind(potion) == Kind.EXTRACT && who instanceof net.minecraft.world.entity.player.Player p && !p.level().isClientSide)
            for (var f : br.com.closelook.api.LabExtras.DOSES) f.accept(p, PotionUtils.getMobEffects(potion));
        for (MobEffectInstance e : PotionUtils.getMobEffects(potion)) {
            MobEffect effect = e.getEffect();
            if (effect == MobEffects.HARM) continue;
            if (effect == MobEffects.WITHER) effect = MobEffects.POISON;
            if (effect.isInstantenous()) effect.applyInstantenousEffect(who, who, who, e.getAmplifier(), 1.0);
            else who.addEffect(new MobEffectInstance(effect, e.getDuration(), e.getAmplifier(), e.isAmbient(), e.isVisible()));
        }
    }
}
