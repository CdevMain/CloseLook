package br.com.closelook.world;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Conteúdo de um copo/xícara/taça (NBT {@code closelook_drink}): a bebida que está dentro (o próprio item, para
 * aplicar os efeitos ao beber e para o cliente tirar a cor do sprite), ou café; e o resíduo da última bebida tomada
 * (o que era e quem bebeu), que o coletor de amostras analisa.
 */
public final class Drink {
    public static final String TAG = "closelook_drink";
    /** Cor do café (líquido preto/marrom bem escuro). */
    public static final int COFFEE_COLOR = 0x2A1A12;

    private Drink() {
    }

    @Nullable
    private static CompoundTag tag(ItemStack cup) {
        return cup.getTagElement(TAG);
    }

    public static boolean isCoffee(ItemStack cup) {
        CompoundTag t = tag(cup);
        return t != null && t.getBoolean("coffee");
    }

    /** Bebida dentro (vazio se não houver ou se for café). */
    public static ItemStack contents(ItemStack cup) {
        CompoundTag t = tag(cup);
        return t != null && t.contains("Item") ? ItemStack.of(t.getCompound("Item")) : ItemStack.EMPTY;
    }

    public static boolean filled(ItemStack cup) {
        return isCoffee(cup) || !contents(cup).isEmpty();
    }

    public static void fill(ItemStack cup, ItemStack drink) {
        CompoundTag t = cup.getOrCreateTagElement(TAG);
        t.remove("coffee");
        t.remove("Add");
        t.put("Item", drink.copyWithCount(1).save(new CompoundTag()));
    }

    public static void fillCoffee(ItemStack cup) {
        CompoundTag t = cup.getOrCreateTagElement(TAG);
        t.remove("Item");
        t.remove("Add");
        t.putBoolean("coffee", true);
    }

    /** Enche com o que está no item de origem (o mesmo café, ou a mesma bebida com todos os atributos). */
    public static void fillFrom(ItemStack cup, ItemStack source) {
        if (source.is(coffeeIngredient()) || source.is(Items.COCOA_BEANS)) fillCoffee(cup);
        else fill(cup, source);
    }

    /** Quem encheu (frasco pequeno): o DNA do frasco é de quem pegou o líquido. */
    public static void setFiller(ItemStack cup, String name) {
        cup.getOrCreateTagElement(TAG).putString("by", name);
    }

    public static String filler(ItemStack cup) {
        CompoundTag t = tag(cup);
        return t == null ? "" : t.getString("by");
    }

    public static void empty(ItemStack cup) {
        CompoundTag t = cup.getOrCreateTagElement(TAG);
        t.remove("Item");
        t.remove("coffee");
        t.remove("Add");
        t.remove("by");
    }

    // ------------------------------------------------------------------ temperos (frasco pequeno)

    public static final int MAX_ADDITIVES = 5;

    public record Additive(ItemStack drink, String by) {
        public String key() {
            return Liquids.key(false, drink);
        }
    }

    public static java.util.List<Additive> additives(ItemStack cup) {
        CompoundTag t = tag(cup);
        return t == null ? java.util.List.of() : readAdditives(t.getList("Add", net.minecraft.nbt.Tag.TAG_COMPOUND));
    }

    private static java.util.List<Additive> readAdditives(net.minecraft.nbt.ListTag list) {
        java.util.List<Additive> out = new java.util.ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag a = list.getCompound(i);
            out.add(new Additive(ItemStack.of(a.getCompound("Item")), a.getString("by")));
        }
        return out;
    }

    public enum SeasonResult {OK, EMPTY_CUP, FULL, SAME}

    /** Tempera a bebida do copo com o líquido do frasco (até {@link #MAX_ADDITIVES} líquidos diferentes). */
    public static SeasonResult season(ItemStack cup, ItemStack drink, String by) {
        if (!filled(cup)) return SeasonResult.EMPTY_CUP;
        java.util.List<Additive> now = additives(cup);
        String key = Liquids.key(false, drink);
        for (Additive a : now) if (a.key().equals(key)) return SeasonResult.SAME;
        if (now.size() >= MAX_ADDITIVES) return SeasonResult.FULL;
        CompoundTag a = new CompoundTag();
        a.put("Item", drink.copyWithCount(1).save(new CompoundTag()));
        a.putString("by", by);
        CompoundTag t = cup.getOrCreateTagElement(TAG);
        net.minecraft.nbt.ListTag list = t.getList("Add", net.minecraft.nbt.Tag.TAG_COMPOUND);
        list.add(a);
        t.put("Add", list);
        return SeasonResult.OK;
    }

    // ------------------------------------------------------------------ efeitos

    /**
     * Aplica os efeitos de uma bebida sem matar: dano instantâneo não vale e murchar vira veneno (veneno nunca
     * mata). Poções aplicam os efeitos; outros itens (leite, bebidas de mods) agem como se tivessem sido bebidos.
     */
    public static void applyEffects(net.minecraft.world.entity.player.Player p, ItemStack drink) {
        if (drink.isEmpty()) return;
        if (drink.getItem() instanceof br.com.closelook.item.LiquorItem l) {
            br.com.closelook.item.LiquorItem.drink(p, l.liquor);
            return;
        }
        if (drink.getItem() instanceof net.minecraft.world.item.PotionItem) {
            for (net.minecraft.world.effect.MobEffectInstance e : net.minecraft.world.item.alchemy.PotionUtils.getMobEffects(drink)) {
                var effect = e.getEffect();
                if (effect == net.minecraft.world.effect.MobEffects.HARM) continue;
                if (effect == net.minecraft.world.effect.MobEffects.WITHER)
                    effect = net.minecraft.world.effect.MobEffects.POISON;
                if (effect.isInstantenous()) effect.applyInstantenousEffect(p, p, p, e.getAmplifier(), 1.0);
                else p.addEffect(new net.minecraft.world.effect.MobEffectInstance(effect, e.getDuration(), e.getAmplifier(),
                        e.isAmbient(), e.isVisible()));
            }
            return;
        }
        drink.copy().finishUsingItem(p.level(), p);
    }

    // ------------------------------------------------------------------ café

    private static net.minecraft.world.item.Item coffee;

    /**
     * Ingrediente do café: grãos de café de algum mod instalado (o primeiro item cujo nome é "coffee_beans",
     * "coffee_bean" ou "roasted_coffee_beans"), ou grãos de cacau se nenhum mod de café estiver presente.
     */
    public static net.minecraft.world.item.Item coffeeIngredient() {
        if (coffee != null) return coffee;
        net.minecraft.world.item.Item found = null;
        for (String want : new String[]{"coffee_beans", "roasted_coffee_beans", "coffee_bean", "roasted_coffee_bean"}) {
            for (var e : net.minecraftforge.registries.ForgeRegistries.ITEMS.getEntries()) {
                var id = e.getKey().location();
                if (!id.getNamespace().equals("closelook") && id.getPath().equals(want)) {
                    found = e.getValue();
                    break;
                }
            }
            if (found != null) break;
        }
        coffee = found == null ? Items.COCOA_BEANS : found;
        return coffee;
    }

    /** Nome da bebida dentro (ou do resíduo). */
    public static Component drinkName(boolean coffee, ItemStack drink) {
        return coffee ? Component.translatable("closelook.drink.coffee") : drink.getHoverName();
    }

    /** Bebeu: o copo fica vazio e sujo com o resto desta bebida, com quem bebeu. */
    public static void markDrunk(ItemStack cup, Player who) {
        CompoundTag t = cup.getOrCreateTagElement(TAG);
        CompoundTag r = new CompoundTag();
        if (t.getBoolean("coffee")) r.putBoolean("coffee", true);
        else if (t.contains("Item")) r.put("Item", t.getCompound("Item").copy());
        if (t.contains("Add")) r.put("Add", t.getList("Add", net.minecraft.nbt.Tag.TAG_COMPOUND).copy());
        r.putString("by", who.getName().getString());
        r.putUUID("byId", who.getUUID());
        r.putInt("seed", who.getRandom().nextInt());
        t.put("Residue", r);
        t.remove("coffee");
        t.remove("Item");
        t.remove("Add");
    }

    /** Lavou: sai o resto (e o DNA de quem usou). */
    public static void wash(ItemStack cup) {
        CompoundTag t = tag(cup);
        if (t == null) return;
        t.remove("Residue");
        if (t.isEmpty()) cup.removeTagKey(TAG);
    }

    public static boolean dirty(ItemStack cup) {
        CompoundTag t = tag(cup);
        return t != null && t.contains("Residue");
    }

    public record Residue(boolean coffee, ItemStack drink, String drinker, @Nullable UUID drinkerId, int seed,
                          java.util.List<Additive> additives) {
    }

    /** Troca o nome gravado como DNA (administração cria provas falsas): resíduo do copo, ou quem encheu o frasco. */
    public static boolean setDnaName(ItemStack cup, String name) {
        CompoundTag t = tag(cup);
        if (t == null) return false;
        if (t.contains("Residue")) {
            t.getCompound("Residue").putString("by", name);
            t.getCompound("Residue").remove("byId");
            return true;
        }
        if (filled(cup)) {
            t.putString("by", name);
            return true;
        }
        return false;
    }

    @Nullable
    public static Residue residue(ItemStack cup) {
        CompoundTag t = tag(cup);
        if (t == null || !t.contains("Residue")) return null;
        CompoundTag r = t.getCompound("Residue");
        return new Residue(r.getBoolean("coffee"), r.contains("Item") ? ItemStack.of(r.getCompound("Item")) : ItemStack.EMPTY,
                r.getString("by"), r.hasUUID("byId") ? r.getUUID("byId") : null, r.getInt("seed"),
                readAdditives(r.getList("Add", net.minecraft.nbt.Tag.TAG_COMPOUND)));
    }

    /**
     * Só parte do texto aparece (cerca de 55% das letras, sempre as mesmas para o mesmo resíduo); o resto vira "_".
     * Espaços continuam, para dar a forma do nome.
     */
    public static String partial(String text, int seed) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int hash = (seed * 31 + i * 0x9E3779B1) ^ (seed >>> 7);
            hash ^= hash >>> 13;
            out.append(Character.isWhitespace(c) || Math.floorMod(hash, 100) < 55 ? c : '_');
        }
        return out.toString();
    }

    /** Item que fica no lugar da bebida usada para encher (garrafa de vidro, balde...). */
    public static ItemStack container(ItemStack drink) {
        if (drink.getItem() instanceof net.minecraft.world.item.PotionItem || drink.is(Items.HONEY_BOTTLE)) return new ItemStack(Items.GLASS_BOTTLE);
        if (drink.getItem() instanceof net.minecraft.world.item.MilkBucketItem) return new ItemStack(Items.BUCKET);
        return drink.getCraftingRemainingItem();
    }

    /** Dá para encher o copo com este item? Qualquer coisa que se bebe, e grãos de cacau viram café. */
    public static boolean pourable(ItemStack s) {
        return !s.isEmpty() && (s.is(coffeeIngredient()) || s.getUseAnimation() == net.minecraft.world.item.UseAnim.DRINK)
                && !(s.getItem() instanceof br.com.closelook.item.DrinkwareItem)
                && !(s.getItem() instanceof br.com.closelook.item.LiquidVesselItem)
                && !(s.getItem() instanceof br.com.closelook.item.LiquorItem); // garrafa serve doses, não se esvazia de uma vez
    }
}
