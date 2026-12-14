package br.com.bobeffects;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/** Uma doença criada pela administração. Nunca muda depois de criada: editar troca por outra. */
public record Disease(String name, byte[] icon, List<Part> parts, boolean progressive, Span span, int minutes, Sound sound, ItemStack cure) {
    /** Quantas cabem num mundo: cada uma é um efeito de verdade do jogo, e os efeitos são registrados na abertura. */
    public static final int SLOTS = 16;
    public static final int SIZE = 16, MAX_PARTS = 12, MAX_MINUTES = 100_000;
    /** Um dia do jogo, em minutos. */
    public static final int DAY = 20;
    /** A primeira cor é o transparente. */
    public static final int[] COLORS = {0, 0x1E1B1A, 0x6B6660, 0xB8B2A8, 0xFAF7F0, 0xB0322A, 0xE8702A, 0xF2C230, 0x4C9A3C, 0x1F5C3A, 0x3CB4C8, 0x2A5CB8, 0x1F2A55,
            0x7A3CA8, 0xE070A8, 0x7A4A2A, 0xE8B088};

    /** TEMPORARY passa sozinha; PERMANENT só com a cura; INCURABLE só a administração tira. */
    public enum Span {TEMPORARY, PERMANENT, INCURABLE}

    /** O que a pessoa ouve: normal, abafado ou metálico, como um rádio quebrado. */
    public enum Sound {NORMAL, MUFFLED, ROBOT}

    /**
     * Um efeito do jogo (de qualquer mod) que a doença causa, e quando. {@code level} de 0 a 4. Na linha do tempo, aparece
     * {@code start} minutos depois de a pessoa adoecer e fica {@code lasts} minutos (0: até a doença acabar).
     */
    public record Part(ResourceLocation effect, int level, When when, int start, int lasts) {
        public Part(ResourceLocation effect, int level, When when) {
            this(effect, level, when, 0, 0);
        }

        public Part level(int v) {
            return new Part(effect, v, when, start, lasts);
        }

        public Part when(When v) {
            return new Part(effect, level, v, start, lasts);
        }

        public Part time(int start, int lasts) {
            return new Part(effect, level, when, Math.max(0, Math.min(MAX_MINUTES, start)), Math.max(0, Math.min(MAX_MINUTES, lasts)));
        }

        /** Com {@code age} ticks de doença, é a vez dele? */
        public boolean at(int age) {
            return age >= start * 1200L && (lasts == 0 || age < (start + lasts) * 1200L);
        }

        public Part(ResourceLocation effect, int level) {
            this(effect, level, When.ALWAYS);
        }

        public MobEffect get() {
            return ForgeRegistries.MOB_EFFECTS.containsKey(effect) ? ForgeRegistries.MOB_EFFECTS.getValue(effect) : null;
        }
    }

    /** Tem linha do tempo: algum efeito começa depois ou acaba antes. */
    public boolean timed() {
        return parts.stream().anyMatch(p -> p.start > 0 || p.lasts > 0);
    }

    public static Disease blank() {
        return new Disease("", new byte[SIZE * SIZE], List.of(), false, Span.TEMPORARY, 10, Sound.NORMAL, ItemStack.EMPTY);
    }

    /** Pode fazer parte de uma doença? Outra doença não, e os de uma vez só (cura, dano) também não. */
    public static boolean allowed(MobEffect e) {
        return e != null && !(e instanceof DiseaseEffect) && !e.isInstantenous();
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        t.putByteArray("icon", icon);
        ListTag l = new ListTag();
        for (Part p : parts) {
            CompoundTag x = new CompoundTag();
            x.putString("id", p.effect.toString());
            x.putInt("lv", p.level);
            if (p.when != When.ALWAYS) x.putString("when", p.when.name());
            if (p.start > 0) x.putInt("start", p.start);
            if (p.lasts > 0) x.putInt("lasts", p.lasts);
            l.add(x);
        }
        t.put("parts", l);
        t.putBoolean("progressive", progressive);
        t.putString("span", span.name());
        t.putInt("minutes", minutes);
        t.putString("sound", sound.name());
        if (!cure.isEmpty()) t.put("cure", cure.save(new CompoundTag()));
        return t;
    }

    /** Lê e conserta o que vier (do disco ou de um cliente); nulo se não tem nome. */
    public static Disease load(CompoundTag t) {
        String name = t.getString("name").replaceAll("[\\p{Cntrl}%§]", "").trim();
        if (name.isEmpty()) return null;
        if (name.length() > 32) name = name.substring(0, 32);
        byte[] icon = t.getByteArray("icon").clone();
        if (icon.length != SIZE * SIZE) icon = new byte[SIZE * SIZE];
        for (int i = 0; i < icon.length; i++) if (icon[i] < 0 || icon[i] >= COLORS.length) icon[i] = 0;
        List<Part> parts = new ArrayList<>();
        for (Tag x : t.getList("parts", Tag.TAG_COMPOUND)) {
            ResourceLocation id = ResourceLocation.tryParse(((CompoundTag) x).getString("id"));
            When when = of(When.values(), ((CompoundTag) x).getString("when"));
            if (id == null || parts.size() >= MAX_PARTS || parts.stream().anyMatch(p -> p.effect.equals(id) && p.when == when && p.start == ((CompoundTag) x).getInt("start"))) continue;
            // de um mod que saiu: fica guardado, sem efeito, até ele voltar
            Part p = new Part(id, Math.max(0, Math.min(4, ((CompoundTag) x).getInt("lv"))), when).time(((CompoundTag) x).getInt("start"), ((CompoundTag) x).getInt("lasts"));
            if (p.get() == null || allowed(p.get())) parts.add(p);
        }
        ItemStack cure = t.contains("cure") ? ItemStack.of(t.getCompound("cure")).copyWithCount(1) : ItemStack.EMPTY;
        if (cure.save(new CompoundTag()).toString().length() > 4096) cure = new ItemStack(cure.getItem());
        return new Disease(name, icon, List.copyOf(parts), t.getBoolean("progressive"), of(Span.values(), t.getString("span")),
                Math.max(1, Math.min(MAX_MINUTES, t.getInt("minutes"))), of(Sound.values(), t.getString("sound")), cure);
    }

    private static <E extends Enum<E>> E of(E[] all, String name) {
        for (E e : all) if (e.name().equals(name)) return e;
        return all[0];
    }

    /** O produto dentro de um comprimido, seringa, copo, frasco ou xarope do Close Look: o que cura é ele, e não a forma. */
    public static ItemStack core(ItemStack s) {
        CompoundTag in = s.getTagElement("closelook_medicine");
        if (in != null && in.contains("Pill")) return core(ItemStack.of(in.getCompound("Pill")));
        in = s.getTagElement("closelook_drink");
        return in != null && in.contains("Item") ? ItemStack.of(in.getCompound("Item")) : s;
    }

    private static Tag chemical(ItemStack s, String key) {
        return s.getTag() == null ? null : s.getTag().get(key);
    }

    /** Este item, consumido, cura? Poções precisam ter os mesmos efeitos; produtos, ser o mesmo; o resto, o mesmo item. */
    public boolean curedBy(ItemStack taken) {
        ItemStack s = core(taken), cure = core(this.cure);
        if (cure.isEmpty() || s.isEmpty() || span == Span.INCURABLE || !s.is(cure.getItem())) return false;
        if (!java.util.Objects.equals(chemical(s, "closelook_chem"), chemical(cure, "closelook_chem")) || !java.util.Objects.equals(chemical(s, "closelook_cures"), chemical(cure, "closelook_cures"))) return false;
        var want = PotionUtils.getMobEffects(cure);
        if (want.isEmpty() && PotionUtils.getPotion(cure) == PotionUtils.getPotion(s)) return true;
        var has = PotionUtils.getMobEffects(s);
        return want.stream().allMatch(w -> has.stream().anyMatch(x -> x.getEffect() == w.getEffect()));
    }

    /** A cor das partículas: a média do desenho. */
    public int color() {
        long r = 0, g = 0, b = 0, n = 0;
        for (byte i : icon) if (i != 0) {
            r += COLORS[i] >> 16 & 255;
            g += COLORS[i] >> 8 & 255;
            b += COLORS[i] & 255;
            n++;
        }
        return n == 0 ? 0x6E8F4A : (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
    }
}
