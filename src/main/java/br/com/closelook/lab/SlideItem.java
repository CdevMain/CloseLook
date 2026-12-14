package br.com.closelook.lab;

import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.item.DrinkwareItem;
import br.com.closelook.item.LiquidVesselItem;
import br.com.closelook.item.LiquorItem;
import br.com.closelook.item.SampleItem;
import br.com.closelook.registry.ModItems;
import br.com.closelook.world.Drink;
import br.com.closelook.world.Liquids;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Lâmina de vidro do microscópio. Recebe uma amostra (ou um líquido, que vira a amostra) e, depois, até
 * {@link #MAX_DROPS} gotas de outros líquidos, que reagem com ela com o tempo. Várias lâminas se empilham (na mesa ou
 * na mão): as de cima encostam na de baixo e também reagem. Suja, lava na água ou na pia.
 */
public class SlideItem extends Item {
    private static final String TAG = "closelook_slide";
    public static final int MAX_DROPS = 4, MAX_PILE = 3;

    /** Gota pingada: líquido e quando pingou (tempo do mundo). */
    public record Drop(String key, String name, long time) {
    }

    public SlideItem(Properties props) {
        super(props);
    }

    private static CompoundTag tag(ItemStack s) {
        CompoundTag t = s.getItem() instanceof SlideItem ? s.getTagElement(TAG) : null;
        return t == null ? new CompoundTag() : t;
    }

    public static boolean isEmpty(ItemStack s) {
        CompoundTag t = tag(s);
        return !t.contains("sample") && !t.contains("virus") && !t.contains("drops") && !t.contains("pile");
    }

    /** Limpa a lâmina (a pilha em cima dela continua existindo só se {@code keepPile}). */
    public static void clean(ItemStack s) {
        s.removeTagKey(TAG);
        if (s.getTag() != null && s.getTag().isEmpty()) s.setTag(null);
    }

    @Nullable
    public static SampleItem.Data sample(ItemStack s) {
        CompoundTag t = tag(s);
        if (!t.contains("sample")) return null;
        ItemStack holder = new ItemStack(ModItems.SAMPLE.get());
        holder.getOrCreateTag().put(SampleItem.TAG, t.getCompound("sample").copy());
        return SampleItem.read(holder);
    }

    public static void setSample(ItemStack s, SampleItem.Data d) {
        ItemStack holder = new ItemStack(ModItems.SAMPLE.get());
        SampleItem.write(holder, d);
        s.getOrCreateTagElement(TAG).put("sample", holder.getTagElement(SampleItem.TAG).copy());
    }

    public static List<Drop> drops(ItemStack s) {
        List<Drop> out = new ArrayList<>();
        ListTag l = tag(s).getList("drops", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) out.add(new Drop(l.getCompound(i).getString("k"), l.getCompound(i).getString("n"), l.getCompound(i).getLong("t")));
        return out;
    }

    @Nullable
    public static Virus virus(ItemStack s) {
        CompoundTag t = tag(s);
        return t.contains("virus") ? Virus.load(t.getCompound("virus")) : null;
    }

    public static void setVirus(ItemStack s, @Nullable Virus v) {
        if (v == null) s.getOrCreateTagElement(TAG).remove("virus");
        else s.getOrCreateTagElement(TAG).put("virus", v.save());
    }

    /** Lâminas empilhadas em cima desta, de baixo para cima. */
    public static List<ItemStack> stacked(ItemStack s) {
        List<ItemStack> out = new ArrayList<>();
        ListTag l = tag(s).getList("pile", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            ItemStack x = ItemStack.of(l.getCompound(i));
            if (!x.isEmpty()) out.add(x);
        }
        return out;
    }

    private static void setPile(ItemStack s, List<ItemStack> pile) {
        if (pile.isEmpty()) {
            CompoundTag t = s.getTagElement(TAG);
            if (t != null) t.remove("pile");
            if (t != null && t.isEmpty()) clean(s);
            return;
        }
        ListTag l = new ListTag();
        for (ItemStack x : pile) l.add(x.save(new CompoundTag()));
        s.getOrCreateTagElement(TAG).put("pile", l);
    }

    /** Põe {@code top} em cima de {@code base}; os líquidos dela começam a encostar agora. */
    public static boolean pileUp(ItemStack base, ItemStack top, long now) {
        List<ItemStack> pile = stacked(base), more = stacked(top);
        if (!(top.getItem() instanceof SlideItem) || pile.size() + more.size() + 1 > MAX_PILE) return false;
        ItemStack one = top.copyWithCount(1);
        setPile(one, List.of());
        one.getOrCreateTag().putLong("closelook_touch", now);
        pile.add(one);
        for (ItemStack m : more) {
            m.getOrCreateTag().putLong("closelook_touch", now);
            pile.add(m);
        }
        setPile(base, pile);
        return true;
    }

    /** Tira a lâmina de cima da pilha. */
    public static ItemStack takeTop(ItemStack base) {
        List<ItemStack> pile = stacked(base);
        if (pile.isEmpty()) return ItemStack.EMPTY;
        ItemStack top = pile.remove(pile.size() - 1);
        top.removeTagKey("closelook_touch");
        if (top.getTag() != null && top.getTag().isEmpty()) top.setTag(null);
        setPile(base, pile);
        return top;
    }

    /** Tudo que encosta na amostra: gotas desta lâmina e os líquidos das que estão por cima. */
    public static List<Drop> contacts(ItemStack s) {
        List<Drop> out = new ArrayList<>(drops(s));
        for (ItemStack x : stacked(s)) {
            long touch = x.getTag() == null ? 0 : x.getTag().getLong("closelook_touch");
            SampleItem.Data d = sample(x);
            if (d != null) for (SampleItem.Liquid l : d.liquids()) out.add(new Drop(l.key(), d.code(), touch));
            for (Drop r : drops(x)) out.add(new Drop(r.key(), r.name(), Math.max(touch, r.time())));
        }
        return out;
    }

    /** Líquido que dá para pingar deste item (frasco, tubo, copo cheio, garrafa ou qualquer bebida), ou null. */
    @Nullable
    public static SampleItem.Liquid liquidOf(ItemStack s) {
        if (s.getItem() instanceof LiquorItem) return LiquorItem.doses(s) > 0 ? liquid(false, new ItemStack(s.getItem())) : null;
        if (s.getItem() instanceof LiquidVesselItem || s.getItem() instanceof DrinkwareItem || s.getItem() instanceof DropperItem || s.getItem() instanceof SyringeItem)
            return Drink.filled(s) ? liquid(Drink.isCoffee(s), Drink.contents(s)) : null;
        if (!Drink.pourable(s)) return null;
        ItemStack tube = new ItemStack(ModItems.TEST_TUBE.get());
        Drink.fillFrom(tube, s.copyWithCount(1));
        return liquid(Drink.isCoffee(tube), Drink.contents(tube));
    }

    /** O conteúdo do recipiente, se é sangue ou uma cultura de vírus (que não são um líquido qualquer); vazio se não. */
    private static ItemStack living(ItemStack held) {
        if (!(held.getItem() instanceof LiquidVesselItem || held.getItem() instanceof DrinkwareItem || held.getItem() instanceof DropperItem || held.getItem() instanceof SyringeItem) || !Drink.filled(held))
            return ItemStack.EMPTY;
        ItemStack in = Drink.contents(held);
        return Chemistry.kind(in) == Chemistry.Kind.BLOOD || Chemistry.kind(in) == Chemistry.Kind.CULTURE ? in : ItemStack.EMPTY;
    }

    private static SampleItem.Liquid liquid(boolean coffee, ItemStack drink) {
        return new SampleItem.Liquid(Liquids.key(coffee, drink), Drink.drinkName(coffee, drink).getString());
    }

    /**
     * Põe na lâmina o que está em {@code held}: uma amostra (gasta), ou uma gota de líquido (não gasta o recipiente). Na
     * lâmina vazia o líquido é a própria amostra; depois, é reagente.
     */
    public static boolean load(ItemStack slide, ItemStack held, Player p) {
        if (held.getItem() instanceof SampleItem) {
            SampleItem.Data d = SampleItem.read(held);
            if (d == null || sample(slide) != null) return false;
            if (SampleItem.spoiled(held, p.level().getGameTime())) {
                p.displayClientMessage(Component.translatable("closelook.sample.spoiled").withStyle(ChatFormatting.RED), true);
                return true;
            }
            setSample(slide, d);
            held.shrink(1);
            sound(p);
            return true;
        }
        SampleItem.Liquid l = liquidOf(held);
        if (l == null) return false;
        if (sample(slide) == null) {
            ItemStack in = living(held);
            boolean blood = Chemistry.kind(in) == Chemistry.Kind.BLOOD;
            // sangue limpo é só DNA; com efeitos, aparece também a química deles
            setSample(slide, new SampleItem.Data(SampleItem.newCode(p.getRandom()), blood ? SampleItem.Source.BLOOD : SampleItem.Source.TUBE,
                    blood && Chemistry.effects(in).isEmpty() ? List.of() : List.of(l), Chemistry.donor(in)));
            Virus v = in.isEmpty() ? null : Chemistry.virus(in);
            if (v != null) setVirus(slide, v);
        } else {
            CompoundTag t = slide.getOrCreateTagElement(TAG);
            ListTag drops = t.getList("drops", Tag.TAG_COMPOUND);
            if (drops.size() >= MAX_DROPS) {
                p.displayClientMessage(Component.translatable("closelook.slide.full"), true);
                return true;
            }
            CompoundTag c = new CompoundTag();
            c.putString("k", l.key());
            c.putString("n", l.name());
            c.putLong("t", p.level().getGameTime());
            drops.add(c);
            t.put("drops", drops);
        }
        if (held.getItem() instanceof DropperItem && !p.getAbilities().instabuild) DropperItem.useDrop(held);
        sound(p);
        p.displayClientMessage(Component.translatable("closelook.slide.dropped", l.name()), true);
        return true;
    }

    private static void sound(Player p) {
        p.level().playSound(null, p.blockPosition(), SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.PLAYERS, 1f, 1.3f);
    }

    /** Separa a de cima, da pilha que está na mão ou no inventário, para {@code to}. */
    private static boolean part(ItemStack pile, java.util.function.Consumer<ItemStack> to) {
        ItemStack top = takeTop(pile);
        if (top.isEmpty()) return false;
        to.accept(top);
        return true;
    }

    /** No inventário, com o botão direito: de mão vazia sai a lâmina de cima; com outra lâmina, empilha. */
    @Override
    public boolean overrideOtherStackedOnMe(ItemStack self, ItemStack other, Slot slot, ClickAction action, Player p, SlotAccess cursor) {
        if (action != ClickAction.SECONDARY || self.getCount() != 1 || !slot.allowModification(p)) return false;
        if (other.isEmpty()) {
            if (!part(self, cursor::set)) return false;
        } else {
            // duas limpas continuam se juntando como qualquer item
            if (!(other.getItem() instanceof SlideItem) || isEmpty(self) && isEmpty(other) || !pileUp(self, other, p.level().getGameTime())) return false;
            other.shrink(1);
        }
        p.playSound(SoundEvents.GLASS_PLACE, 0.4f, 1.8f);
        return true;
    }

    /** Lâmina na mesa: pinga, recebe amostra, empilha outra por cima; mão vazia tira a de cima. */
    public static boolean interact(PlacedCassetteEntity e, Player p, InteractionHand hand, ItemStack held, ItemStack here) {
        ItemStack next = here.copy();
        if (held.getItem() instanceof SlideItem) {
            if (!pileUp(next, held, p.level().getGameTime())) {
                p.displayClientMessage(Component.translatable("closelook.slide.pile_full"), true);
                return true;
            }
            held.shrink(1);
            e.setStack(next);
            e.playSound(SoundEvents.GLASS_PLACE, 0.4f, 1.8f);
            return true;
        }
        if (held.isEmpty() && !p.isShiftKeyDown()) {
            ItemStack top = takeTop(next);
            if (top.isEmpty()) return false;
            e.setStack(next);
            p.setItemInHand(hand, top);
            e.playSound(SoundEvents.ITEM_PICKUP, 0.4f, 1.6f);
            return true;
        }
        if (held.isEmpty() || !load(next, held, p)) return false;
        e.setStack(next);
        return true;
    }

    @Override
    public int getMaxStackSize(ItemStack s) {
        return isEmpty(s) ? 16 : 1;
    }

    /** Na mão, com a amostra, o líquido ou outra lâmina na outra mão. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack self = p.getItemInHand(hand);
        ItemStack other = p.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        boolean pile = other.getItem() instanceof SlideItem;
        // a pilha sozinha na mão: cada clique separa a de cima
        if (other.isEmpty() && self.getCount() == 1 && !stacked(self).isEmpty()) {
            if (!level.isClientSide) part(self, top -> {
                if (!p.getInventory().add(top)) p.drop(top, false);
            });
            p.playSound(SoundEvents.GLASS_PLACE, 0.4f, 1.8f);
            return InteractionResultHolder.sidedSuccess(self, level.isClientSide);
        }
        if (p.isShiftKeyDown() || other.isEmpty() || !pile && !(other.getItem() instanceof SampleItem) && liquidOf(other) == null)
            return InteractionResultHolder.pass(self);
        if (level.isClientSide) return InteractionResultHolder.success(self);
        ItemStack one = self.getCount() > 1 ? self.split(1) : self;
        boolean ok = pile ? pileUp(one, other, level.getGameTime()) : load(one, other, p);
        if (pile && ok) other.shrink(1);
        if (pile && !ok) p.displayClientMessage(Component.translatable("closelook.slide.pile_full"), true);
        if (one != self) {
            if (!ok) self.grow(1);
            else if (!p.getInventory().add(one)) p.drop(one, false);
        }
        return InteractionResultHolder.consume(self);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return PlacedCassetteEntity.place(ctx);
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        SampleItem.Data d = sample(s);
        Virus v = virus(s);
        if (v != null) tooltip.add(Component.translatable("closelook.slide.virus", v.name().isEmpty() ? "?" : v.name()).withStyle(ChatFormatting.LIGHT_PURPLE));
        if (d != null) tooltip.add(Component.literal(d.code()).withStyle(ChatFormatting.GOLD));
        for (Drop r : drops(s)) tooltip.add(Component.literal("+ " + r.name()).withStyle(ChatFormatting.AQUA));
        int n = stacked(s).size();
        if (n > 0) tooltip.add(Component.translatable("closelook.slide.pile", n).withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("item.closelook.glass_slide.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
