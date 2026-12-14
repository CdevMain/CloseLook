package br.com.closelook.item;

import br.com.closelook.core.DocumentService;
import br.com.closelook.document.Document;
import br.com.closelook.document.StampDesign;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.dto.DocumentView;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Carta (envelope). Guarda um papel ou uma foto do Close Look; pode ser colorida, ter coração ou foguinho,
 * receber o carimbo e ser lacrada com o sinete. Abrir uma carta lacrada rompe o lacre.
 * <ul>
 *     <li>Clique: abre o que está dentro (ou guarda o papel/foto da outra mão, se estiver vazia).</li>
 *     <li>Outra mão com carimbo: carimba; com o sinete: lacra.</li>
 *     <li>Agachado: tira o papel da carta.</li>
 *     <li>No inventário: botão direito com um papel no cursor guarda; com o cursor vazio, tira.</li>
 * </ul>
 */
public class LetterItem extends Item {
    public static final String TAG = "closelook_letter";
    public static final int WHITE = 0xFFFFFF;

    public enum Style {PLAIN, HEART, FIRE}

    public enum Seal {NONE, SEALED, BROKEN}

    public LetterItem(Properties props) {
        super(props);
    }

    @Nullable
    private static CompoundTag tag(ItemStack s) {
        return s.getTagElement(TAG);
    }

    private static CompoundTag edit(ItemStack s) {
        return s.getOrCreateTagElement(TAG);
    }

    public static boolean isLetter(ItemStack s) {
        return s.getItem() instanceof LetterItem;
    }

    public static int color(ItemStack s) {
        CompoundTag t = tag(s);
        return t != null && t.contains("color") ? t.getInt("color") : WHITE;
    }

    public static Style style(ItemStack s) {
        CompoundTag t = tag(s);
        int i = t == null ? 0 : t.getByte("style");
        return i >= 0 && i < Style.values().length ? Style.values()[i] : Style.PLAIN;
    }

    public static Seal seal(ItemStack s) {
        CompoundTag t = tag(s);
        int i = t == null ? 0 : t.getByte("seal");
        return i >= 0 && i < Seal.values().length ? Seal.values()[i] : Seal.NONE;
    }

    public static void setLook(ItemStack s, Style style, int color) {
        CompoundTag t = edit(s);
        t.putByte("style", (byte) style.ordinal());
        t.putInt("color", color & 0xFFFFFF);
    }

    /** Cor de um corante só (como na armadura de couro). */
    public static int dyeColor(DyeColor dye) {
        return mix(null, java.util.List.of(dye));
    }

    /**
     * Mistura de cores igual à da armadura de couro: a média dos corantes (e da cor que a carta já tem),
     * mantendo o brilho médio. Vários corantes juntos mudam o tom.
     */
    public static int mix(@Nullable Integer current, java.util.List<DyeColor> dyes) {
        int[] sum = new int[3];
        int maxSum = 0, count = 0;
        if (current != null) {
            int r = (current >> 16) & 255, g = (current >> 8) & 255, b = current & 255;
            maxSum += Math.max(r, Math.max(g, b));
            sum[0] += r;
            sum[1] += g;
            sum[2] += b;
            count++;
        }
        for (DyeColor d : dyes) {
            float[] f = d.getTextureDiffuseColors();
            int r = (int) (f[0] * 255), g = (int) (f[1] * 255), b = (int) (f[2] * 255);
            maxSum += Math.max(r, Math.max(g, b));
            sum[0] += r;
            sum[1] += g;
            sum[2] += b;
            count++;
        }
        if (count == 0) return WHITE;
        int r = sum[0] / count, g = sum[1] / count, b = sum[2] / count;
        float avgMax = (float) maxSum / count, max = Math.max(r, Math.max(g, b));
        if (max > 0) {
            r = (int) (r * avgMax / max);
            g = (int) (g * avgMax / max);
            b = (int) (b * avgMax / max);
        }
        return r << 16 | g << 8 | b;
    }

    /** Cor já tingida da carta (null se nunca foi tingida). */
    @Nullable
    public static Integer dyed(ItemStack s) {
        CompoundTag t = tag(s);
        return t != null && t.contains("color") && t.getInt("color") != WHITE ? t.getInt("color") : null;
    }

    public static ItemStack content(ItemStack s) {
        CompoundTag t = isLetter(s) ? tag(s) : null;
        return t != null && t.contains("content") ? ItemStack.of(t.getCompound("content")) : ItemStack.EMPTY;
    }

    public static boolean hasContent(ItemStack s) {
        return !content(s).isEmpty();
    }

    /** Notas, moedas e cheques dentro do envelope, além do papel. */
    public static final int MAX_MONEY = 6;

    public static java.util.List<ItemStack> money(ItemStack s) {
        CompoundTag t = isLetter(s) ? tag(s) : null;
        if (t == null || !t.contains("money")) return List.of();
        var out = new java.util.ArrayList<ItemStack>();
        for (var x : t.getList("money", net.minecraft.nbt.Tag.TAG_COMPOUND)) out.add(ItemStack.of((CompoundTag) x));
        return out;
    }

    private static void setMoney(ItemStack s, java.util.List<ItemStack> all) {
        if (all.isEmpty()) {
            if (tag(s) != null) edit(s).remove("money");
            return;
        }
        var l = new net.minecraft.nbt.ListTag();
        for (ItemStack m : all) l.add(m.save(new CompoundTag()));
        edit(s).put("money", l);
    }

    /** Põe a pilha de dinheiro no envelope; falso se está lacrado, cheio ou não é dinheiro. */
    public static boolean addMoney(ItemStack letter, ItemStack m) {
        var all = new java.util.ArrayList<>(money(letter));
        if (letter.getCount() != 1 || seal(letter) == Seal.SEALED || all.size() >= MAX_MONEY || !br.com.closelook.money.Money.is(m)) return false;
        all.add(m.copy());
        setMoney(letter, all);
        return true;
    }

    public static void setContent(ItemStack s, ItemStack inner) {
        CompoundTag t = edit(s);
        if (inner.isEmpty()) t.remove("content");
        else t.put("content", inner.save(new CompoundTag()));
    }

    /** Atualiza o título/estado guardados do papel dentro da carta. */
    public static void bindContent(ItemStack letter, Document d) {
        ItemStack inner = content(letter);
        if (DocumentItem.isDocument(inner) && d.id().equals(DocumentItem.documentId(inner))) {
            DocumentItem.bind(inner, d);
            setContent(letter, inner);
        }
    }

    /** Aberta: já foi aberta (e não foi fechada de novo com um papel guardado) ou está vazia. */
    public static boolean isOpen(ItemStack s) {
        CompoundTag t = tag(s);
        return !hasContent(s) || (t != null && t.getBoolean("opened"));
    }

    public static void setOpened(ItemStack s, boolean opened) {
        if (opened) edit(s).putBoolean("opened", true);
        else if (tag(s) != null) edit(s).remove("opened");
    }

    /** Aparência da carta para desenhar no mundo (sem o conteúdo). */
    public static CompoundTag look(ItemStack s) {
        CompoundTag t = tag(s);
        CompoundTag out = t == null ? new CompoundTag() : t.copy();
        out.remove("content");
        out.remove("money");
        out.putBoolean("open", isOpen(s));
        return out;
    }

    /** Uma carta para desenhar a partir da aparência guardada no mundo. */
    public static ItemStack fromLook(CompoundTag look) {
        ItemStack s = new ItemStack(br.com.closelook.registry.ModItems.LETTER.get());
        s.getOrCreateTag().put(TAG, look.copy());
        return s;
    }

    /** Desenho do carimbo aplicado na carta, ou null. */
    @Nullable
    public static CompoundTag stamp(ItemStack s) {
        CompoundTag t = tag(s);
        return t != null && t.contains("stamp") ? t.getCompound("stamp") : null;
    }

    /** Pode guardar algo: vazia, um exemplar só e não lacrada. */
    public static boolean canInsert(ItemStack letter, ItemStack doc) {
        return letter.getCount() == 1 && !hasContent(letter) && seal(letter) != Seal.SEALED
                && DocumentItem.isDocument(doc) && !DocumentItem.isBlank(doc);
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        CompoundTag t = tag(stack);
        return t == null || (!t.contains("content") && !t.contains("money") && t.getByte("seal") == 0 && !t.contains("stamp")) ? 16 : 1;
    }

    @Override
    public Component getName(ItemStack stack) {
        return switch (style(stack)) {
            case HEART -> Component.translatable("item.closelook.letter.heart");
            case FIRE -> Component.translatable("item.closelook.letter.fire");
            default -> super.getName(stack);
        };
    }

    /** Uma carta só para mexer: separa um exemplar de uma pilha de cartas vazias. */
    private static ItemStack single(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.getCount() == 1) return stack;
        ItemStack one = stack.split(1);
        player.setItemInHand(hand, one);
        if (!player.getInventory().add(stack)) player.drop(stack, false);
        return one;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) return InteractionResultHolder.success(stack);
        ServerPlayer sp = (ServerPlayer) player;
        ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (player.isShiftKeyDown()) {
            takeOut(sp, stack);
            return InteractionResultHolder.consume(player.getItemInHand(hand));
        }
        if (other.getItem() instanceof StampItem) {
            StampDesign d = StampDesign.of(other);
            if (d == null) sp.displayClientMessage(Component.translatable("closelook.letter.stamp_blank"), true);
            else if (stamp(stack) != null) sp.displayClientMessage(Component.translatable("closelook.letter.already_stamped"), true);
            else {
                ItemStack one = single(player, hand);
                CompoundTag st = new CompoundTag();
                st.putByteArray("pixels", d.pixels());
                st.putInt("color", d.color());
                st.putString("serial", d.serial());
                edit(one).put("stamp", st);
                level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PUT, SoundSource.PLAYERS, 1f, 0.8f);
                sp.displayClientMessage(Component.translatable("closelook.letter.stamped", d.serial()), true);
            }
            return InteractionResultHolder.consume(player.getItemInHand(hand));
        }
        if (br.com.closelook.money.Money.is(other)) {
            ItemStack one = seal(stack) == Seal.SEALED ? stack : single(player, hand);
            boolean in = addMoney(one, other);
            if (in) {
                other.setCount(0);
                level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1.1f);
            }
            sp.displayClientMessage(Component.translatable(in ? "closelook.letter.inserted" : "closelook.letter.money_refused"), true);
            return InteractionResultHolder.consume(player.getItemInHand(hand));
        }
        if (other.getItem() instanceof WaxSealItem) {
            if (!hasContent(stack) && money(stack).isEmpty()) sp.displayClientMessage(Component.translatable("closelook.letter.seal_empty"), true);
            else if (seal(stack) == Seal.SEALED) sp.displayClientMessage(Component.translatable("closelook.letter.already_sealed"), true);
            else {
                edit(stack).putByte("seal", (byte) Seal.SEALED.ordinal());
                level.playSound(null, player.blockPosition(), SoundEvents.HONEYCOMB_WAX_ON, SoundSource.PLAYERS, 1f, 1f);
                sp.displayClientMessage(Component.translatable("closelook.letter.sealed"), true);
            }
            return InteractionResultHolder.consume(stack);
        }
        if (!hasContent(stack)) {
            if (canInsert(stack.copyWithCount(1), other)) {
                ItemStack one = single(player, hand);
                setContent(one, other.split(1));
                setOpened(one, false);
                level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1.1f);
                sp.displayClientMessage(Component.translatable("closelook.letter.inserted"), true);
            } else if (!money(stack).isEmpty()) takeOut(sp, stack);
            else sp.displayClientMessage(Component.translatable("closelook.letter.empty_hint"), true);
            return InteractionResultHolder.consume(player.getItemInHand(hand));
        }
        open(sp, stack, hand == InteractionHand.OFF_HAND ? Inventory.SLOT_OFFHAND : player.getInventory().selected);
        return InteractionResultHolder.consume(stack);
    }

    /** Agachado num bloco: deixa a carta no chão, na mesa ou na parede, como os papéis. */
    @Override
    public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext ctx) {
        Player player = ctx.getPlayer();
        if (player == null || !player.isShiftKeyDown() || ctx.getClickedFace() == net.minecraft.core.Direction.DOWN)
            return net.minecraft.world.InteractionResult.PASS;
        if (ctx.getLevel().isClientSide) return net.minecraft.world.InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer sp)
            br.com.closelook.core.WorldDocuments.place(sp, ctx.getItemInHand(), ctx.getClickedPos(), ctx.getClickedFace(), ctx.getClickLocation());
        return net.minecraft.world.InteractionResult.CONSUME;
    }

    /** Rompe o lacre, se houver. */
    public static boolean breakSeal(ServerPlayer sp, ItemStack letter) {
        if (hasContent(letter)) setOpened(letter, true);
        if (seal(letter) != Seal.SEALED) return false;
        edit(letter).putByte("seal", (byte) Seal.BROKEN.ordinal());
        sp.level().playSound(null, sp.blockPosition(), SoundEvents.AXE_WAX_OFF, SoundSource.PLAYERS, 1f, 1.2f);
        sp.displayClientMessage(Component.translatable("closelook.letter.seal_broken"), true);
        return true;
    }

    /** Abre o papel da carta (rompendo o lacre). */
    public static boolean open(ServerPlayer sp, ItemStack letter, int slot) {
        if (!hasContent(letter)) return false;
        breakSeal(sp, letter);
        return DocumentService.open(sp, DocContext.letter(slot), DocumentView.Mode.OPEN);
    }

    /** Tira o papel da carta para o inventário (rompendo o lacre); a carta fica vazia. */
    public static boolean takeOut(ServerPlayer sp, ItemStack letter) {
        ItemStack inner = content(letter);
        var cash = money(letter);
        if (inner.isEmpty() && cash.isEmpty()) {
            sp.displayClientMessage(Component.translatable("closelook.letter.nothing"), true);
            return false;
        }
        breakSeal(sp, letter);
        setContent(letter, ItemStack.EMPTY);
        setMoney(letter, List.of());
        if (!inner.isEmpty() && !sp.getInventory().add(inner)) sp.drop(inner, false);
        for (ItemStack m : cash) if (!sp.getInventory().add(m)) sp.drop(m, false);
        sp.level().playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 0.9f);
        return true;
    }

    /** Inventário: botão direito na carta com um papel no cursor guarda; com o cursor vazio, tira (se não estiver lacrada). */
    @Override
    public boolean overrideOtherStackedOnMe(ItemStack letter, ItemStack carried, Slot slot, ClickAction action, Player player, SlotAccess access) {
        if (action != ClickAction.SECONDARY || !slot.allowModification(player)) return false;
        if (carried.isEmpty()) {
            var cash = new java.util.ArrayList<>(money(letter));
            if (letter.getCount() != 1 || !hasContent(letter) && cash.isEmpty()) return false;
            if (seal(letter) == Seal.SEALED) {
                player.playSound(SoundEvents.ITEM_FRAME_ROTATE_ITEM, 0.6f, 0.6f);
                return true;
            }
            if (cash.isEmpty()) {
                access.set(content(letter));
                setContent(letter, ItemStack.EMPTY);
            } else {
                access.set(cash.remove(cash.size() - 1));
                setMoney(letter, cash);
            }
            player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.8f, 0.9f);
            return true;
        }
        if (addMoney(letter, carried)) {
            access.set(ItemStack.EMPTY);
            player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.8f, 1.1f);
            return true;
        }
        if (!canInsert(letter, carried) || carried.getCount() != 1) return false;
        setContent(letter, carried.copy());
        setOpened(letter, false);
        access.set(ItemStack.EMPTY);
        player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.8f, 1.1f);
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        ItemStack inner = content(stack);
        if (inner.isEmpty()) lines.add(Component.translatable("closelook.letter.tip_empty").withStyle(ChatFormatting.GRAY));
        else lines.add(Component.translatable("closelook.letter.tip_content", inner.getHoverName()).withStyle(ChatFormatting.GRAY));
        if (!money(stack).isEmpty()) lines.add(Component.translatable("closelook.letter.tip_money").withStyle(ChatFormatting.GRAY));
        Seal s = seal(stack);
        if (s == Seal.SEALED) lines.add(Component.translatable("closelook.letter.tip_sealed").withStyle(ChatFormatting.DARK_RED));
        else if (s == Seal.BROKEN) lines.add(Component.translatable("closelook.letter.tip_broken").withStyle(ChatFormatting.GRAY));
        CompoundTag st = stamp(stack);
        if (st != null) lines.add(Component.translatable("closelook.letter.tip_stamp", st.getString("serial")).withStyle(ChatFormatting.GRAY));
    }
}
