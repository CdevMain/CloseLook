package br.com.closelook.lab;

import br.com.closelook.CloseLook;
import br.com.closelook.item.DrinkwareItem;
import br.com.closelook.item.LiquidVesselItem;
import br.com.closelook.item.LiquorItem;
import br.com.closelook.item.SampleItem;
import br.com.closelook.item.TablewareItem;
import br.com.closelook.world.Drink;
import br.com.closelook.world.Liquids;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * O que uma tira de teste acusa: só o tipo da substância (veneno, álcool, remédio), nunca o nome. O tipo vem do efeito
 * real do que está no recipiente; as etiquetas {@code closelook:test_strip/<tipo>} permitem acrescentar itens de mods.
 */
public final class StripTest {
    /** Na ordem dos quadradinhos da tira; a cor é um índice da {@link Liquids#PALETTE}. */
    public enum Kind {
        POISON(0), ALCOHOL(5), MEDICINE(3);

        public final int color;
        public final TagKey<Item> tag = ItemTags.create(CloseLook.id("test_strip/" + id()));

        Kind(int palette) {
            color = Liquids.PALETTE[palette];
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Palavras inteiras no id de bebidas de outros mods que contam como álcool. */
    private static final Set<String> ALCOHOL_WORDS = Set.of("wine", "beer", "ale", "mead", "vodka", "whisky", "whiskey", "rum", "gin", "tequila",
            "cachaca", "sake", "brandy", "cognac", "champagne", "absinthe", "liquor", "vinho", "cerveja");

    private StripTest() {
    }

    /** O que há para testar aqui (bebida, temperos, resto seco, comida, amostra, lâmina); nulo se não é coisa que se teste. */
    @Nullable
    public static List<ItemStack> substances(ItemStack s) {
        List<ItemStack> out = new ArrayList<>();
        Item item = s.getItem();
        if (item instanceof MedicineItem) return MedicineItem.count(s) == 0 ? out : substances(MedicineItem.pill(s));
        if (item instanceof DrinkwareItem || item instanceof LiquidVesselItem || item instanceof SyringeItem || item instanceof PillItem
                || item instanceof TablewareItem t && (t.kind.holdsFood() || t.kind == TablewareItem.Kind.CUTLERY || t.kind == TablewareItem.Kind.JUG)) {
            if (Drink.filled(s)) {
                out.add(Drink.isCoffee(s) ? new ItemStack(Items.COCOA_BEANS) : Drink.contents(s));
                for (Drink.Additive a : Drink.additives(s)) out.add(a.drink());
            } else {
                Drink.Residue r = Drink.residue(s);
                if (r != null) {
                    if (r.coffee()) out.add(new ItemStack(Items.COCOA_BEANS));
                    else if (!r.drink().isEmpty()) out.add(r.drink());
                    for (Drink.Additive a : r.additives()) out.add(a.drink());
                }
            }
            return out;
        }
        if (item instanceof SampleItem) {
            SampleItem.Data d = SampleItem.read(s);
            if (d != null) for (SampleItem.Liquid l : d.liquids()) out.add(fromKey(l.key()));
            return out;
        }
        if (item instanceof SlideItem) {
            SampleItem.Data d = SlideItem.sample(s);
            if (d != null) for (SampleItem.Liquid l : d.liquids()) out.add(fromKey(l.key()));
            for (SlideItem.Drop l : SlideItem.drops(s)) out.add(fromKey(l.key()));
            return out;
        }
        if (item instanceof LiquorItem) {
            if (LiquorItem.doses(s) > 0) out.add(LiquorItem.dose(s));
            return out;
        }
        if (Drink.pourable(s) || s.isEdible()) {
            out.add(s.copyWithCount(1));
            return out;
        }
        return null;
    }

    /** Amostras guardam só a chave do líquido ({@link Liquids#key}): refaz o item a partir dela. */
    static ItemStack fromKey(String key) {
        if (key.equals(Liquids.COFFEE)) return new ItemStack(Items.COCOA_BEANS);
        ItemStack chemical = Chemistry.fromKey(key);
        if (chemical != null) return chemical;
        int second = key.indexOf(':', key.indexOf(':') + 1);
        int cut = second < 0 ? -1 : key.lastIndexOf('/', second);
        ResourceLocation id = ResourceLocation.tryParse(cut < 0 ? key : key.substring(0, cut));
        Item item = id == null ? null : ForgeRegistries.ITEMS.getValue(id);
        if (item == null || item == Items.AIR) return ItemStack.EMPTY;
        ItemStack s = new ItemStack(item);
        ResourceLocation potion = cut < 0 ? null : ResourceLocation.tryParse(key.substring(cut + 1));
        if (potion != null && ForgeRegistries.POTIONS.containsKey(potion)) PotionUtils.setPotion(s, ForgeRegistries.POTIONS.getValue(potion));
        return s;
    }

    public static EnumSet<Kind> read(List<ItemStack> substances) {
        EnumSet<Kind> out = EnumSet.noneOf(Kind.class);
        for (ItemStack s : substances) out.addAll(of(s));
        return out;
    }

    public static EnumSet<Kind> of(ItemStack s) {
        EnumSet<Kind> out = EnumSet.noneOf(Kind.class);
        if (s.isEmpty()) return out;
        if (Chemistry.kind(s) == Chemistry.Kind.ANTIDOTE) out.add(Kind.MEDICINE);
        // o que alguém pôs na própria comida
        for (Drink.Additive a : Drink.additives(s)) out.addAll(of(a.drink()));
        for (Kind k : Kind.values()) if (s.is(k.tag)) out.add(k);
        if (alcoholic(s)) out.add(Kind.ALCOHOL);
        for (MobEffect e : effects(s)) {
            // Na bebida alcoólica, tontura e afins são do próprio álcool: só veneno de verdade conta.
            boolean deadly = e == MobEffects.POISON || e == MobEffects.WITHER || e == MobEffects.HARM;
            if (deadly || e.getCategory() == MobEffectCategory.HARMFUL && e != MobEffects.HUNGER && !out.contains(Kind.ALCOHOL)) out.add(Kind.POISON);
            if (e == MobEffects.HEAL || e == MobEffects.REGENERATION || e == MobEffects.ABSORPTION || e == MobEffects.HEALTH_BOOST) out.add(Kind.MEDICINE);
        }
        return out;
    }

    private static boolean alcoholic(ItemStack s) {
        if (s.getItem() instanceof LiquorItem) return true;
        var id = ForgeRegistries.ITEMS.getKey(s.getItem());
        if (id == null || s.getUseAnimation() != UseAnim.DRINK) return false;
        for (String word : id.getPath().split("[_/]")) if (ALCOHOL_WORDS.contains(word)) return true;
        return false;
    }

    private static List<MobEffect> effects(ItemStack s) {
        List<MobEffect> out = new ArrayList<>();
        if (s.getItem() instanceof PotionItem) for (MobEffectInstance e : PotionUtils.getMobEffects(s)) out.add(e.getEffect());
        var food = s.getItem().getFoodProperties(s, null);
        if (food != null) food.getEffects().forEach(p -> out.add(p.getFirst().getEffect()));
        if (s.is(Items.SUSPICIOUS_STEW) && s.getTag() != null) {
            ListTag list = s.getTag().getList("Effects", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag t = list.getCompound(i);
                MobEffect e = t.contains("forge:effect_id") ? ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.tryParse(t.getString("forge:effect_id")))
                        : MobEffect.byId(t.getInt("EffectId"));
                if (e != null) out.add(e);
            }
        }
        return out;
    }
}
