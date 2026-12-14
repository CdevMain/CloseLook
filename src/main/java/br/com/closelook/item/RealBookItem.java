package br.com.closelook.item;

import br.com.closelook.book.Book;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Livro real. Em branco, abre a tela de importar pelo link do Project Gutenberg; importado, é um livro 3D com a capa
 * verdadeira, lido na mão ou na mesa. O item guarda só o exemplar e o que aparece por fora.
 */
public class RealBookItem extends Item {
    public static final String TAG = "closelook_book";

    public RealBookItem(Properties props) {
        super(props);
    }

    @Nullable
    private static CompoundTag tag(ItemStack s) {
        return s.getItem() instanceof RealBookItem && s.getTag() != null && s.getTag().contains(TAG) ? s.getTag().getCompound(TAG) : null;
    }

    public static boolean isBlank(ItemStack s) {
        return s.getItem() instanceof RealBookItem && tag(s) == null;
    }

    @Nullable
    public static UUID copyId(ItemStack s) {
        CompoundTag t = tag(s);
        return t != null && t.hasUUID("copy") ? t.getUUID("copy") : null;
    }

    /** Cópia tirada na mesa de trabalho: igual por fora; ganha exemplar próprio no servidor ao chegar ao jogador. */
    public static ItemStack pendingCopy(ItemStack source) {
        ItemStack out = source.copyWithCount(1);
        CompoundTag t = tag(out);
        if (t == null || !t.hasUUID("copy")) return ItemStack.EMPTY;
        t.putUUID("copyOf", t.getUUID("copy"));
        t.remove("copy");
        t.remove("bookmarks");
        return out;
    }

    /** Dá exemplar próprio a uma cópia pendente. */
    public static void settle(ItemStack s, Level level) {
        CompoundTag t = tag(s);
        if (t == null || !t.hasUUID("copyOf") || level.getServer() == null) return;
        Book.Copy copy = br.com.closelook.book.BookStorage.get(level.getServer()).duplicate(t.getUUID("copyOf"));
        t.remove("copyOf");
        // sem o original no mundo, fica um livro que diz que o conteúdo sumiu
        t.putUUID("copy", copy == null ? UUID.randomUUID() : copy.id);
    }

    @Override
    public void onCraftedBy(ItemStack stack, Level level, Player player) {
        if (!level.isClientSide) settle(stack, level);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity holder, int slot, boolean selected) {
        if (level.isClientSide) return;
        settle(stack, level);
        if (level.getGameTime() % 20 == 0 && holder instanceof Player p) separateTwins(p.getInventory(), level);
    }

    /** Dois itens do mesmo exemplar (clonados no criativo): o segundo ganha exemplar próprio, sem os marcadores do primeiro. */
    public static void separateTwins(net.minecraft.world.Container books, Level level) {
        java.util.Set<UUID> seen = new java.util.HashSet<>();
        for (int i = 0; i < books.getContainerSize(); i++) {
            ItemStack s = books.getItem(i);
            UUID id = copyId(s);
            if (id != null && !seen.add(id)) separate(s, level);
        }
    }

    /** Dá a este item um exemplar só dele, igual ao que tinha e sem marcadores. */
    public static void separate(ItemStack s, Level level) {
        ItemStack own = pendingCopy(s);
        if (own.isEmpty()) return;
        s.setTag(own.getTag());
        settle(s, level);
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, net.minecraft.world.entity.item.ItemEntity entity) {
        if (!entity.level().isClientSide) settle(stack, entity.level());
        return false;
    }

    public static void bind(ItemStack s, Book.Content c, Book.Copy copy) {
        CompoundTag t = new CompoundTag();
        t.putUUID("copy", copy.id);
        t.putString("title", c.title);
        t.putString("author", c.author);
        t.putString("cover", c.cover);
        t.putInt("color", c.coverColor);
        t.putFloat("aspect", c.coverWidth / (float) c.coverHeight);
        t.putInt("pages", c.pages.size());
        s.getOrCreateTag().put(TAG, t);
    }

    public static void setBookmarks(ItemStack s, int n) {
        CompoundTag t = tag(s);
        if (t != null) t.putInt("bookmarks", n);
    }

    public static String cover(ItemStack s) {
        CompoundTag t = tag(s);
        return t == null ? "" : t.getString("cover");
    }

    public static String author(ItemStack s) {
        CompoundTag t = tag(s);
        return t == null ? "" : t.getString("author");
    }

    public static int color(ItemStack s) {
        CompoundTag t = tag(s);
        return t == null ? 0x7A3B2A : t.getInt("color");
    }

    /** Largura/altura da capa. */
    public static float aspect(ItemStack s) {
        CompoundTag t = tag(s);
        return t == null ? 0.7f : Math.max(0.5f, Math.min(1f, t.getFloat("aspect")));
    }

    public static int pages(ItemStack s) {
        CompoundTag t = tag(s);
        return t == null ? 120 : t.getInt("pages");
    }

    public static int bookmarks(ItemStack s) {
        CompoundTag t = tag(s);
        return t == null ? 0 : t.getInt("bookmarks");
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return isBlank(stack) ? 16 : 1;
    }

    @Override
    public Component getName(ItemStack stack) {
        CompoundTag t = tag(stack);
        return t == null || t.getString("title").isEmpty() ? super.getName(stack) : Component.literal(t.getString("title"));
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return br.com.closelook.entity.PlacedCassetteEntity.place(ctx);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        if (level.isClientSide) {
            int slot = hand == InteractionHand.OFF_HAND ? Inventory.SLOT_OFFHAND : player.getInventory().selected;
            boolean blank = isBlank(s);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.book.ClientBooks.useItem(slot, blank));
        }
        return InteractionResultHolder.sidedSuccess(s, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag t = tag(stack);
        if (t == null) {
            tooltip.add(Component.translatable("item.closelook.real_book.blank_hint").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (!t.getString("author").isEmpty()) tooltip.add(Component.literal(t.getString("author")).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("closelook.book.sheets", t.getInt("pages")).withStyle(ChatFormatting.DARK_GRAY));
        if (t.getInt("bookmarks") > 0)
            tooltip.add(Component.translatable("closelook.book.bookmarks", t.getInt("bookmarks")).withStyle(ChatFormatting.DARK_AQUA));
        tooltip.add(Component.translatable("item.closelook.real_book.hint").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return br.com.closelook.client.book.BookModel.itemRenderer();
            }
        });
    }
}
