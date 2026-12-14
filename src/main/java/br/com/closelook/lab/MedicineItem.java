package br.com.closelook.lab;

import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.item.LiquidVesselItem;
import br.com.closelook.world.Drink;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Embalagem de remédio com rótulo: o frasco laranja, a caixinha e o vidro de xarope. O rótulo é o que alguém escreveu, e
 * não o que está dentro: quem quer ter certeza testa no laboratório. Guarda um tipo de remédio por vez.
 */
public class MedicineItem extends Item implements DyeableLeatherItem {
    public enum Kind {
        BOTTLE(32, 0xFF7A12), BOX(24, 0x2F7FC0), SYRUP(8, 0x84421A);

        public final int room, color;

        Kind(int room, int color) {
            this.room = room;
            this.color = color;
        }
    }

    /** O que está escrito. {@code perDay} 0: sem limite escrito. */
    public record Label(String patient, String medicine, String dose, int perDay, String doctor, String note, int serial) {
        public static final int LINE = 32, NOTE = 64, MAX_DAY = 12;
        public static final Label BLANK = new Label("", "", "", 0, "", "", 0);

        private static String clean(String s, int max) {
            s = s.replaceAll("[\\p{Cntrl}§]", "").strip();
            return s.length() > max ? s.substring(0, max) : s;
        }

        public static Label load(CompoundTag t) {
            return new Label(clean(t.getString("patient"), LINE), clean(t.getString("medicine"), LINE), clean(t.getString("dose"), LINE),
                    Math.max(0, Math.min(MAX_DAY, t.getInt("day"))), clean(t.getString("doctor"), LINE), clean(t.getString("note"), NOTE), t.getInt("serial"));
        }

        public CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("patient", patient);
            t.putString("medicine", medicine);
            t.putString("dose", dose);
            t.putInt("day", perDay);
            t.putString("doctor", doctor);
            t.putString("note", note);
            t.putInt("serial", serial);
            return t;
        }

        public boolean isBlank() {
            return patient.isEmpty() && medicine.isEmpty() && dose.isEmpty() && perDay == 0 && doctor.isEmpty() && note.isEmpty();
        }

        /** "1 comprimido, 2 vezes por dia". */
        public Component usage() {
            Component often = Component.translatable(perDay == 1 ? "closelook.medicine.once" : "closelook.medicine.times", perDay);
            return perDay == 0 ? Component.literal(dose) : dose.isEmpty() ? often : Component.translatable("closelook.medicine.usage", dose, often);
        }
    }

    private static final String TAG = "closelook_medicine";
    public final Kind kind;

    public MedicineItem(Kind kind, Properties props) {
        super(props);
        this.kind = kind;
    }

    /** O plástico do frasco, o vidro do xarope ou a faixa da caixinha: tinge-se como couro. */
    @Override
    public int getColor(ItemStack s) {
        CompoundTag t = s.getTagElement("display");
        return t != null && t.contains("color", 99) ? t.getInt("color") : kind.color;
    }

    // ------------------------------------------------------------------ o que há dentro

    /** O remédio que está dentro, um só (no xarope, uma dose em forma de comprimido); vazio se não há. */
    public static ItemStack pill(ItemStack s) {
        CompoundTag t = s.getTagElement(TAG);
        return t == null || t.getInt("n") <= 0 ? ItemStack.EMPTY : ItemStack.of(t.getCompound("Pill"));
    }

    public static int count(ItemStack s) {
        CompoundTag t = s.getTagElement(TAG);
        return t == null ? 0 : Math.max(0, t.getInt("n"));
    }

    private static void setCount(ItemStack s, int n) {
        CompoundTag t = s.getOrCreateTagElement(TAG);
        t.putInt("n", n);
        if (n <= 0) t.remove("Pill");
    }

    public static Label label(ItemStack s) {
        CompoundTag t = s.getTagElement(TAG);
        return t == null ? Label.BLANK : Label.load(t.getCompound("label"));
    }

    public static void setLabel(ItemStack s, Label l, net.minecraft.util.RandomSource random) {
        int serial = label(s).serial();
        if (serial == 0) serial = 100000 + random.nextInt(900000);
        s.getOrCreateTagElement(TAG).put("label", Label.load(new Label(l.patient, l.medicine, l.dose, l.perDay, l.doctor, l.note, serial).save()).save());
    }

    private static boolean same(ItemStack a, ItemStack b) {
        return ItemStack.isSameItemSameTags(Drink.contents(a), Drink.contents(b)) && PillItem.dye(a) == PillItem.dye(b);
    }

    /** Guarda quantos couberem destes comprimidos; devolve quantos entraram. */
    public static int put(ItemStack s, ItemStack pills) {
        MedicineItem m = (MedicineItem) s.getItem();
        if (!(pills.getItem() instanceof PillItem) || m.kind == Kind.SYRUP) return 0;
        ItemStack in = pill(s);
        if (!in.isEmpty() && !same(in, pills)) return 0;
        return add(s, pills, Math.min(pills.getCount(), m.kind.room - count(s)));
    }

    private static int add(ItemStack s, ItemStack pill, int n) {
        if (n <= 0) return 0;
        int now = count(s);
        if (now == 0) s.getOrCreateTagElement(TAG).put("Pill", pill.copyWithCount(1).save(new CompoundTag()));
        setCount(s, now + n);
        return n;
    }

    /** Quantas doses um tubo rende no vidro de xarope. */
    public static final int DOSES_PER_TUBE = 4;

    private static boolean syrupable(ItemStack tube) {
        ItemStack in = Drink.contents(tube);
        return tube.getItem() instanceof LiquidVesselItem && (Chemistry.isChemical(in) || in.getItem() instanceof net.minecraft.world.item.PotionItem) && Chemistry.kind(in) != Chemistry.Kind.BLOOD && Chemistry.kind(in) != Chemistry.Kind.SOFTENER;
    }

    /** Esta coisa pode ir para dentro desta embalagem? */
    private boolean takes(ItemStack other) {
        return kind == Kind.SYRUP ? syrupable(other) : other.getItem() instanceof PillItem;
    }

    /** Coisa de remédio, mas não desta embalagem: comprimido no xarope, líquido no frasco ou na caixinha. */
    private boolean refuses(ItemStack other) {
        return !takes(other) && (other.getItem() instanceof PillItem || other.getItem() instanceof LiquidVesselItem && Drink.filled(other));
    }

    /** Enche com o que está na outra mão; conta o que aconteceu. Só no servidor. */
    public static boolean fill(Player p, ItemStack s, ItemStack from) {
        MedicineItem m = (MedicineItem) s.getItem();
        if (!m.takes(from)) return false;
        int n;
        if (m.kind == Kind.SYRUP) {
            ItemStack dose = new ItemStack(Lab.PILL.get()), in = pill(s);
            Drink.fill(dose, Drink.contents(from));
            Drink.setFiller(dose, p.getName().getString());
            n = !in.isEmpty() && !same(in, dose) ? 0 : add(s, dose, Math.min(DOSES_PER_TUBE, m.kind.room - count(s)));
            if (n > 0 && !p.getAbilities().instabuild) Drink.empty(from);
        } else {
            n = put(s, from);
            if (!p.getAbilities().instabuild) from.shrink(n);
        }
        if (n == 0) p.displayClientMessage(Component.translatable(count(s) >= m.kind.room ? "closelook.medicine.full" : "closelook.medicine.other").withStyle(ChatFormatting.YELLOW), true);
        else {
            p.displayClientMessage(Component.translatable(m.key("holds"), count(s), m.kind.room).withStyle(ChatFormatting.GREEN), true);
            p.level().playSound(null, p.blockPosition(), m.kind == Kind.SYRUP ? SoundEvents.BOTTLE_FILL : SoundEvents.BAMBOO_WOOD_BUTTON_CLICK_ON, SoundSource.PLAYERS, 0.5f, 1.7f);
        }
        return n > 0;
    }

    /** Tira um comprimido (o xarope só se toma). */
    public static ItemStack takeOut(ItemStack s) {
        if (((MedicineItem) s.getItem()).kind == Kind.SYRUP) return ItemStack.EMPTY;
        ItemStack out = pill(s);
        if (!out.isEmpty()) setCount(s, count(s) - 1);
        return out;
    }

    private String key(String what) {
        return "closelook.medicine." + what + (kind == Kind.SYRUP ? ".syrup" : "");
    }

    // ------------------------------------------------------------------ tomar

    /** Quantas doses já saíram hoje (dia do jogo). */
    public static int today(ItemStack s, long day) {
        CompoundTag t = s.getTagElement(TAG);
        return t != null && t.getLong("on") == day ? t.getInt("taken") : 0;
    }

    /** Toma uma dose. Passar do que o rótulo manda por dia dá enjoo. */
    public static void take(ItemStack s, LivingEntity who) {
        ItemStack dose = pill(s);
        if (dose.isEmpty()) return;
        MedicineItem m = (MedicineItem) s.getItem();
        long day = who.level().getDayTime() / 24000;
        int n = today(s, day) + 1, limit = label(s).perDay();
        setCount(s, count(s) - 1);
        s.getOrCreateTagElement(TAG).putLong("on", day);
        s.getOrCreateTagElement(TAG).putInt("taken", n);
        Chemistry.apply(who, Drink.contents(dose));
        for (var f : br.com.closelook.api.LabExtras.TAKEN) f.accept(who, Drink.contents(dose));
        boolean over = limit > 0 && n > limit;
        if (over) who.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 20 * Math.min(40, 10 * (n - limit)), 0));
        if (!(who instanceof Player p)) return;
        Component msg = over ? Component.translatable("closelook.medicine.over", n, limit).withStyle(ChatFormatting.RED)
                : limit > 0 ? Component.translatable("closelook.medicine.taken_of", n, limit).withStyle(ChatFormatting.GREEN)
                : Component.translatable(m.key("left"), count(s)).withStyle(ChatFormatting.GRAY);
        p.displayClientMessage(msg, true);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack self = p.getItemInHand(hand), other = p.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (takes(other)) {
            if (!level.isClientSide) one(p, self, s -> fill(p, s, other));
            return InteractionResultHolder.sidedSuccess(self, level.isClientSide);
        }
        if (refuses(other)) {
            p.displayClientMessage(Component.translatable(key("only")).withStyle(ChatFormatting.YELLOW), true);
            return InteractionResultHolder.fail(self);
        }
        if (p.isShiftKeyDown() || count(self) == 0) {
            if (level.isClientSide) net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> br.com.closelook.client.lab.LabelScreen.open(hand, self));
            return InteractionResultHolder.sidedSuccess(self, level.isClientSide);
        }
        p.startUsingItem(hand);
        return InteractionResultHolder.consume(self);
    }

    /** Mexe em uma só da pilha de vazias; as outras vão para o inventário. */
    public static void one(Player p, ItemStack self, java.util.function.Consumer<ItemStack> change) {
        ItemStack rest = self.copyWithCount(self.getCount() - 1);
        self.setCount(1);
        change.accept(self);
        if (!rest.isEmpty() && !p.getInventory().add(rest)) p.drop(rest, false);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack s, Level level, LivingEntity who) {
        if (!level.isClientSide) take(s, who);
        return s;
    }

    @Override
    public int getUseDuration(ItemStack s) {
        return count(s) > 0 ? 20 : 0;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack s) {
        return kind == Kind.SYRUP ? UseAnim.DRINK : UseAnim.EAT;
    }

    @Override
    public int getMaxStackSize(ItemStack s) {
        return s.getTagElement(TAG) == null ? 16 : 1;
    }

    /** Nada do que está na mão é comida de verdade: sem migalhas da embalagem voando. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack from, ItemStack to, boolean changed) {
        return changed || !from.is(to.getItem());
    }

    // ------------------------------------------------------------------ na mesa e no inventário

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return PlacedCassetteEntity.place(ctx);
    }

    /** Na mesa: com comprimidos (ou o tubo) na mão, enche; agachado e de mão vazia, tira um. */
    public static boolean interact(PlacedCassetteEntity e, Player p, InteractionHand hand, ItemStack held, ItemStack here) {
        if (!(here.getItem() instanceof MedicineItem m) || !p.level().mayInteract(p, e.blockPosition())) return false;
        ItemStack s = here.copy();
        if (m.refuses(held)) {
            p.displayClientMessage(Component.translatable(m.key("only")).withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        if (m.takes(held)) fill(p, s, held);
        else if (held.isEmpty() && p.isShiftKeyDown() && m.kind != Kind.SYRUP && count(s) > 0) {
            p.setItemInHand(hand, takeOut(s));
            p.displayClientMessage(Component.translatable("closelook.medicine.left", count(s)).withStyle(ChatFormatting.GRAY), true);
            e.playSound(SoundEvents.BAMBOO_WOOD_BUTTON_CLICK_ON, 0.5f, 1.7f);
        } else return false;
        e.setStack(s);
        return true;
    }

    /** No inventário, com o botão direito: comprimidos em cima entram; de mão vazia, sai um. */
    @Override
    public boolean overrideOtherStackedOnMe(ItemStack self, ItemStack other, Slot slot, ClickAction action, Player p, SlotAccess cursor) {
        if (action != ClickAction.SECONDARY || !slot.allowModification(p) || self.getCount() != 1 || kind == Kind.SYRUP) return false;
        if (other.isEmpty()) {
            ItemStack out = takeOut(self);
            if (out.isEmpty()) return false;
            cursor.set(out);
        } else {
            if (!(other.getItem() instanceof PillItem)) return false;
            other.shrink(put(self, other));
        }
        p.playSound(SoundEvents.BAMBOO_WOOD_BUTTON_CLICK_ON, 0.5f, 1.7f);
        return true;
    }

    @Override
    public Component getName(ItemStack s) {
        String m = label(s).medicine();
        return m.isEmpty() ? super.getName(s) : Component.translatable("closelook.medicine.named", super.getName(s), m);
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        Label l = label(s);
        if (!l.patient.isEmpty()) tip.add(Component.translatable("closelook.medicine.for", l.patient).withStyle(ChatFormatting.GOLD));
        if (!l.usage().getString().isEmpty()) tip.add(Component.translatable("closelook.medicine.take", l.usage()).withStyle(ChatFormatting.YELLOW));
        if (!l.doctor.isEmpty()) tip.add(Component.translatable("closelook.medicine.by", l.doctor).withStyle(ChatFormatting.GRAY));
        if (!l.note.isEmpty()) tip.add(Component.literal(l.note).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tip.add(Component.translatable(key("holds"), count(s), kind.room).withStyle(ChatFormatting.AQUA));
        ItemStack in = pill(s);
        if (level != null && level.isClientSide && !in.isEmpty() && br.com.closelook.client.lab.LabTooltips.madeByMe(in))
            tip.add(Component.translatable("closelook.chem.you_put", Drink.contents(in).getHoverName()).withStyle(ChatFormatting.DARK_AQUA));
        tip.add(Component.translatable(key("hint")).withStyle(ChatFormatting.DARK_GRAY));
    }
}
