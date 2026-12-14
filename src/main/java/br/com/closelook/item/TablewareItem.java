package br.com.closelook.item;

import br.com.closelook.world.Drink;
import com.mojang.datafixers.util.Pair;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Louça e objetos de mesa (deitados com agachar + clique, como os copos): prato e pote levam comida (com veneno do
 * frasco pequeno, e ficam sujos depois de comer), talheres, guardanapo tingível, vasos com flor (as mesmas do vaso do
 * Minecraft), jarra de suco (4 doses), cinzeiro e caixa de charutos.
 *
 * <p>A comida usa o mesmo registro das bebidas ({@link Drink}): "Item" é a comida, "Add" os temperos e "Residue" o
 * resto depois de comer — por isso o coletor e o laudo funcionam igual.</p>
 */
public class TablewareItem extends Item {
    public enum Kind {
        PLATE("plate"), BOWL("bowl"), CUTLERY("cutlery"), NAPKIN("napkin"), GLASS_VASE("glass_vase"),
        CERAMIC_VASE("ceramic_vase"), JUG("juice_jug"), ASHTRAY("ashtray"), CIGAR_BOX("cigar_box");

        public final String id;

        Kind(String id) {
            this.id = id;
        }

        public boolean holdsFood() {
            return this == PLATE || this == BOWL;
        }

        public boolean vase() {
            return this == GLASS_VASE || this == CERAMIC_VASE;
        }

        /** Fica sujo com o uso (e é lavado na água ou numa pia). */
        public boolean washable() {
            return this == PLATE || this == BOWL || this == CUTLERY;
        }
    }

    public static final String COLOR = "closelook_color", FLOWER = "closelook_flower", SERVINGS = "closelook_servings",
            CIGARS = "closelook_cigars", BUTTS = "closelook_butts", RESTING = "closelook_resting",
            OPEN = "closelook_open", SET_CUTLERY = "closelook_set_cutlery", SET_NAPKIN = "closelook_set_napkin";
    public static final int WHITE = 0xFFFFFF, JUG_SERVINGS = 4, BOX_CIGARS = 10, ASHTRAY_BUTTS = 6;

    public final Kind kind;

    public TablewareItem(Kind kind, Properties props) {
        super(props);
        this.kind = kind;
    }

    public static boolean is(ItemStack s, Kind k) {
        return s.getItem() instanceof TablewareItem t && t.kind == k;
    }

    @Nullable
    public static Kind kind(ItemStack s) {
        return s.getItem() instanceof TablewareItem t ? t.kind : null;
    }

    // ------------------------------------------------------------------ estado

    /** Vazio e limpo empilha; com algo dentro (comida, flor, suco, charutos, cinzas) ou sujo, um por vez. */
    @Override
    public int getMaxStackSize(ItemStack stack) {
        if (kind == Kind.NAPKIN) return Drink.dirty(stack) ? 1 : 64;
        return hasSomething(stack) ? 1 : 16;
    }

    public static boolean hasSomething(ItemStack s) {
        CompoundTag t = s.getTag();
        if (t == null) return false;
        return Drink.filled(s) || Drink.dirty(s) || t.contains(FLOWER) || t.getInt(SERVINGS) > 0 || t.getInt(CIGARS) > 0
                || t.getInt(BUTTS) > 0 || t.contains(RESTING) || t.contains(SET_CUTLERY) || t.contains(SET_NAPKIN);
    }

    /** Talheres ou guardanapo arrumados neste prato ({@link #SET_CUTLERY}, {@link #SET_NAPKIN}). */
    public static ItemStack setPart(ItemStack plate, String key) {
        CompoundTag t = plate.getTag();
        return t != null && t.contains(key) ? ItemStack.of(t.getCompound(key)) : ItemStack.EMPTY;
    }

    public static void setPart(ItemStack plate, String key, ItemStack part) {
        if (part.isEmpty()) {
            if (plate.getTag() != null) {
                plate.getTag().remove(key);
                if (plate.getTag().isEmpty()) plate.setTag(null);
            }
        } else plate.getOrCreateTag().put(key, part.copyWithCount(1).save(new CompoundTag()));
    }

    public static boolean hasSet(ItemStack plate) {
        return plate.getTag() != null && (plate.getTag().contains(SET_CUTLERY) || plate.getTag().contains(SET_NAPKIN));
    }

    /** Com comida (ou já usado) os talheres e o guardanapo ficam ao lado; limpo e vazio, dentro do prato. */
    public static boolean setBeside(ItemStack plate) {
        return Drink.filled(plate) || Drink.dirty(plate);
    }

    /** Tira uma peça do prato arrumado: primeiro os talheres, depois o guardanapo. */
    public static ItemStack takePart(ItemStack plate) {
        for (String key : new String[]{SET_CUTLERY, SET_NAPKIN}) {
            ItemStack s = setPart(plate, key);
            if (s.isEmpty()) continue;
            setPart(plate, key, ItemStack.EMPTY);
            return s;
        }
        return ItemStack.EMPTY;
    }

    /** Caixa de charutos aberta (nova vem fechada). */
    public static boolean isOpen(ItemStack box) {
        return box.getTag() != null && box.getTag().getBoolean(OPEN);
    }

    public static void setOpen(ItemStack box, boolean open) {
        if (open) box.getOrCreateTag().putBoolean(OPEN, true);
        else if (box.getTag() != null) box.getTag().remove(OPEN);
    }

    /** Charuto aceso apoiado no cinzeiro (continua soltando fumaça). */
    public static ItemStack resting(ItemStack ashtray) {
        CompoundTag t = ashtray.getTag();
        return t == null || !t.contains(RESTING) ? ItemStack.EMPTY : ItemStack.of(t.getCompound(RESTING));
    }

    public static void setResting(ItemStack ashtray, ItemStack cigar) {
        if (cigar.isEmpty()) {
            if (ashtray.getTag() != null) ashtray.getTag().remove(RESTING);
        } else ashtray.getOrCreateTag().put(RESTING, cigar.copyWithCount(1).save(new CompoundTag()));
    }

    public static int color(ItemStack s) {
        CompoundTag t = s.getTag();
        return t != null && t.contains(COLOR) ? t.getInt(COLOR) : WHITE;
    }

    public static void setColor(ItemStack s, int rgb) {
        if (rgb == WHITE) {
            if (s.getTag() != null) s.getTag().remove(COLOR);
        } else s.getOrCreateTag().putInt(COLOR, rgb & 0xFFFFFF);
    }

    public static ItemStack flower(ItemStack vase) {
        CompoundTag t = vase.getTag();
        return t != null && t.contains(FLOWER) ? ItemStack.of(t.getCompound(FLOWER)) : ItemStack.EMPTY;
    }

    public static void setFlower(ItemStack vase, ItemStack flower) {
        if (flower.isEmpty()) {
            if (vase.getTag() != null) vase.getTag().remove(FLOWER);
        } else vase.getOrCreateTag().put(FLOWER, flower.copyWithCount(1).save(new CompoundTag()));
    }

    /** As mesmas plantas que o vaso de flor do Minecraft aceita (flores, mudas, cogumelos, cacto, bambu...). */
    public static boolean isFlower(ItemStack s) {
        if (!(s.getItem() instanceof BlockItem b)) return false;
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(b.getBlock());
        return id != null && ((FlowerPotBlock) Blocks.FLOWER_POT).getFullPotsView().containsKey(id);
    }

    public static int servings(ItemStack jug) {
        CompoundTag t = jug.getTag();
        return t == null ? 0 : t.getInt(SERVINGS);
    }

    static void setServings(ItemStack jug, int n) {
        if (n <= 0) {
            Drink.empty(jug);
            if (jug.getTag() != null) jug.getTag().remove(SERVINGS);
        } else jug.getOrCreateTag().putInt(SERVINGS, n);
    }

    public static int count(ItemStack s, String key) {
        CompoundTag t = s.getTag();
        return t == null ? 0 : t.getInt(key);
    }

    private static final String BUTT_KINDS = "closelook_butt_kinds";

    /** Mais uma bituca no cinzeiro, guardando de que tipo ela é. */
    public static void addButt(ItemStack ashtray, ItemStack butt) {
        int n = count(ashtray, BUTTS);
        CompoundTag t = ashtray.getOrCreateTag();
        net.minecraft.nbt.ListTag kinds = n == 0 ? new net.minecraft.nbt.ListTag() : t.getList(BUTT_KINDS, net.minecraft.nbt.Tag.TAG_STRING);
        while (kinds.size() < n) kinds.add(net.minecraft.nbt.StringTag.valueOf(""));
        kinds.add(net.minecraft.nbt.StringTag.valueOf(String.valueOf(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(butt.getItem()))));
        t.put(BUTT_KINDS, kinds);
        setCount(ashtray, BUTTS, n + 1);
    }

    /** A bituca número {@code i} do cinzeiro (as antigas, sem tipo guardado, são de charuto). */
    public static ItemStack butt(ItemStack ashtray, int i) {
        var id = ashtray.getTag() == null ? null : net.minecraft.resources.ResourceLocation.tryParse(
                ashtray.getTag().getList(BUTT_KINDS, net.minecraft.nbt.Tag.TAG_STRING).getString(i));
        var item = id == null ? null : net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(id);
        return new ItemStack(item instanceof CigarItem ? item : br.com.closelook.registry.ModItems.CIGAR_BUTT.get());
    }

    public static void setCount(ItemStack s, String key, int n) {
        if (n <= 0) {
            if (s.getTag() != null) s.getTag().remove(key);
        } else s.getOrCreateTag().putInt(key, n);
    }

    public static boolean isFood(ItemStack s) {
        return !s.isEmpty() && s.isEdible() && !(s.getItem() instanceof TablewareItem);
    }

    // ------------------------------------------------------------------ ações (servem para a mão e para a mesa)

    /** Põe uma unidade da comida no prato/pote (limpo e vazio). */
    public static boolean putFood(Player p, ItemStack holder, ItemStack food) {
        if (!(kind(holder) != null && kind(holder).holdsFood()) || Drink.filled(holder) || Drink.dirty(holder) || !isFood(food))
            return false;
        Drink.fill(holder, food);
        if (!p.getAbilities().instabuild) food.shrink(1);
        p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.PLAYERS, 0.6f, 1.3f);
        return true;
    }

    /**
     * Come o que está no prato/pote — mesmo sem fome. A comida alimenta e faz os efeitos dela; os temperos (veneno do
     * frasco) também agem; o prato fica sujo com o resto e com quem comeu.
     */
    public static boolean eat(Player p, ItemStack holder) {
        if (!Drink.filled(holder)) return false;
        ItemStack food = Drink.contents(holder);
        FoodProperties fp = food.getFoodProperties(p);
        if (fp != null) {
            p.getFoodData().eat(fp.getNutrition(), fp.getSaturationModifier());
            for (Pair<MobEffectInstance, Float> e : fp.getEffects())
                if (e.getFirst() != null && p.getRandom().nextFloat() < e.getSecond()) p.addEffect(new MobEffectInstance(e.getFirst()));
        }
        for (Drink.Additive a : Drink.additives(food)) Drink.applyEffects(p, a.drink());
        for (Drink.Additive a : Drink.additives(holder)) Drink.applyEffects(p, a.drink());
        Drink.markDrunk(holder, p);
        // O lugar arrumado suja junto: prato, talheres e guardanapo.
        for (String key : new String[]{SET_CUTLERY, SET_NAPKIN}) {
            ItemStack part = setPart(holder, key);
            if (part.isEmpty()) continue;
            soil(part, p);
            setPart(holder, key, part);
        }
        p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 0.8f, 1f);
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.4f, 1f);
        return true;
    }

    /** Talher (ou guardanapo) usado: fica sujo com quem comeu. */
    public static void soil(ItemStack cutlery, Player who) {
        if (!is(cutlery, Kind.CUTLERY) && !is(cutlery, Kind.NAPKIN) || Drink.dirty(cutlery)) return;
        Drink.markDrunk(cutlery, who);
    }

    /** Enche a jarra com uma bebida (4 doses), gastando a origem e devolvendo o recipiente dela. */
    public static boolean fillJug(Player p, ItemStack jug, ItemStack source) {
        if (!is(jug, Kind.JUG) || servings(jug) > 0 || !Drink.pourable(source)) return false;
        Drink.fillFrom(jug, source);
        setServings(jug, JUG_SERVINGS);
        if (!p.getAbilities().instabuild) {
            ItemStack rest = Drink.container(source);
            source.shrink(1);
            if (!rest.isEmpty() && !p.getInventory().add(rest)) p.drop(rest, false);
        }
        p.level().playSound(null, p.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.8f, 0.9f);
        return true;
    }

    /** Serve uma dose da jarra num copo vazio (o mesmo líquido, com os temperos). Devolve o copo cheio. */
    public static ItemStack pour(Player p, ItemStack jug, ItemStack cup) {
        if (!is(jug, Kind.JUG) || servings(jug) <= 0 || !(cup.getItem() instanceof DrinkwareItem) || Drink.filled(cup))
            return ItemStack.EMPTY;
        ItemStack one = cup.copyWithCount(1);
        CompoundTag from = jug.getTagElement(Drink.TAG);
        if (from != null) {
            CompoundTag liquid = from.copy();
            liquid.remove("Residue");
            one.getOrCreateTag().put(Drink.TAG, liquid);
        }
        setServings(jug, servings(jug) - 1);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.8f, 1.2f);
        return one;
    }

    // ------------------------------------------------------------------ na mão

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack self = player.getItemInHand(hand);
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack other = player.getItemInHand(otherHand);
        if (kind.holdsFood()) {
            if (LiquidVesselItem.pours(other) && Drink.filled(self)) {
                if (!level.isClientSide) LiquidVesselItem.seasonFrom(player, other, self);
                return InteractionResultHolder.sidedSuccess(self, level.isClientSide);
            }
            if (!Drink.filled(self) && isFood(other) && !Drink.dirty(self)) {
                if (!level.isClientSide) {
                    ItemStack one = self.getCount() > 1 ? self.split(1) : self;
                    putFood(player, one, other);
                    if (one != self && !player.getInventory().add(one)) player.drop(one, false);
                }
                return InteractionResultHolder.sidedSuccess(self, level.isClientSide);
            }
            if (Drink.filled(self)) {
                player.startUsingItem(hand);
                return InteractionResultHolder.consume(self);
            }
        }
        // Prato arrumado na mão: agachado, desmonta uma peça por vez.
        if (kind == Kind.PLATE && player.isShiftKeyDown() && hasSet(self)) {
            if (!level.isClientSide) {
                ItemStack part = takePart(self);
                if (!player.getInventory().add(part)) player.drop(part, false);
            }
            return InteractionResultHolder.sidedSuccess(self, level.isClientSide);
        }
        // Guardanapo usado não se lava: amassa e joga fora.
        if (kind == Kind.NAPKIN && Drink.dirty(self)) {
            if (!level.isClientSide) {
                self.shrink(1);
                level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.8f, 0.6f);
                player.displayClientMessage(Component.translatable("closelook.tableware.napkin_thrown"), true);
            }
            return InteractionResultHolder.sidedSuccess(self, level.isClientSide);
        }
        if (kind == Kind.JUG) {
            if (servings(self) == 0 && Drink.pourable(other)) {
                if (!level.isClientSide) fillJug(player, self, other);
                return InteractionResultHolder.sidedSuccess(self, level.isClientSide);
            }
            if (other.getItem() instanceof DrinkwareItem && !Drink.filled(other) && servings(self) > 0) {
                if (!level.isClientSide) {
                    ItemStack full = pour(player, self, other);
                    if (!full.isEmpty()) {
                        other.shrink(1);
                        if (other.isEmpty()) player.setItemInHand(otherHand, full);
                        else if (!player.getInventory().add(full)) player.drop(full, false);
                    }
                }
                return InteractionResultHolder.sidedSuccess(self, level.isClientSide);
            }
        }
        if (kind == Kind.CIGAR_BOX && count(self, CIGARS) > 0) {
            if (!level.isClientSide) {
                setCount(self, CIGARS, count(self, CIGARS) - 1);
                ItemStack cigar = new ItemStack(br.com.closelook.registry.ModItems.CIGAR.get());
                if (!player.getInventory().add(cigar)) player.drop(cigar, false);
            }
            return InteractionResultHolder.sidedSuccess(self, level.isClientSide);
        }
        return InteractionResultHolder.pass(self);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (!level.isClientSide && user instanceof Player p && kind.holdsFood()) eat(p, stack);
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        if (!kind.holdsFood() || !Drink.filled(stack)) return 0;
        ItemStack food = Drink.contents(stack);
        FoodProperties fp = food.getFoodProperties(null);
        return fp != null && fp.isFastFood() ? 16 : 32;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return kind.holdsFood() && Drink.filled(stack) ? UseAnim.EAT : UseAnim.NONE;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return br.com.closelook.entity.PlacedCassetteEntity.place(ctx);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        if (kind.holdsFood()) {
            if (Drink.filled(stack))
                tooltip.add(Component.translatable("closelook.tableware.with", Drink.contents(stack).getHoverName()).withStyle(ChatFormatting.GOLD));
            for (Drink.Additive a : Drink.additives(stack))
                tooltip.add(Component.translatable("closelook.drink.additive", a.drink().getHoverName()).withStyle(ChatFormatting.DARK_PURPLE));
        }
        if (hasSet(stack)) tooltip.add(Component.translatable("closelook.tableware.set").withStyle(ChatFormatting.GRAY));
        if (kind.vase() && !flower(stack).isEmpty())
            tooltip.add(Component.translatable("closelook.tableware.flower", flower(stack).getHoverName()).withStyle(ChatFormatting.GREEN));
        if (kind == Kind.JUG) {
            if (servings(stack) > 0)
                tooltip.add(Component.translatable("closelook.tableware.jug", Drink.drinkName(Drink.isCoffee(stack), Drink.contents(stack)),
                        servings(stack), JUG_SERVINGS).withStyle(ChatFormatting.GOLD));
            else tooltip.add(Component.translatable("closelook.drink.empty").withStyle(ChatFormatting.GRAY));
        }
        if (kind == Kind.CIGAR_BOX)
            tooltip.add(Component.translatable("closelook.tableware.cigars", count(stack, CIGARS), BOX_CIGARS).withStyle(ChatFormatting.GRAY));
        if (kind == Kind.ASHTRAY && count(stack, BUTTS) > 0)
            tooltip.add(Component.translatable("closelook.tableware.butts", count(stack, BUTTS)).withStyle(ChatFormatting.GRAY));
        if (kind == Kind.ASHTRAY && !resting(stack).isEmpty())
            tooltip.add(Component.translatable("closelook.tableware.resting").withStyle(ChatFormatting.GOLD));
        if (Drink.dirty(stack)) tooltip.add(Component.translatable("closelook.tableware.dirty").withStyle(ChatFormatting.DARK_RED));
        tooltip.add(Component.translatable("item.closelook." + kind.id + ".hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
