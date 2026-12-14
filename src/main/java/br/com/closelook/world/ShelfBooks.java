package br.com.closelook.world;

import br.com.closelook.CloseLook;
import br.com.closelook.document.DocumentType;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.item.RealBookItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BookItem;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.WritableBookItem;
import net.minecraft.world.item.WrittenBookItem;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * O que cabe na estante e o tamanho de cada coisa: livros importados, fichários, livros do Minecraft e os de outros mods
 * (pela etiqueta de livros, pela classe ou pelo nome do item). A etiqueta {@code closelook:shelf_books} acrescenta outros.
 */
public final class ShelfBooks {
    public static final TagKey<Item> EXTRA = TagKey.create(Registries.ITEM, CloseLook.id("shelf_books"));
    private static final Pattern NAME = Pattern.compile("(^|_)(book|tome|codex|grimoire|lexicon|almanac|encyclopedia|notebook|journal|diary|guidebook|spellbook|handbook|manual|necronomicon|bestiary)(_|\\d|$)");
    private static final Pattern NOT = Pattern.compile("shelf|bookmark|cover|page|binding|stand|rest");
    private static final Map<Item, Boolean> BY_NAME = new ConcurrentHashMap<>();

    private ShelfBooks() {
    }

    public static boolean isBinder(ItemStack s) {
        return DocumentItem.cachedType(s) == DocumentType.BOOK && DocumentItem.documentId(s) != null;
    }

    public static boolean accepts(ItemStack s) {
        if (s.isEmpty()) return false;
        Item i = s.getItem();
        if (i instanceof RealBookItem || isBinder(s)) return true;
        if (i instanceof DocumentItem) return false;
        if (s.is(EXTRA) || s.is(ItemTags.BOOKSHELF_BOOKS) || i instanceof BookItem || i instanceof EnchantedBookItem || i instanceof WrittenBookItem
                || i instanceof WritableBookItem) return true;
        return BY_NAME.computeIfAbsent(i, k -> {
            var id = ForgeRegistries.ITEMS.getKey(k);
            return !(k instanceof BlockItem) && id != null && NAME.matcher(id.getPath()).find() && !NOT.matcher(id.getPath()).find();
        });
    }

    /** Cada exemplar é único (o conteúdo é só dele): sai da mão mesmo no criativo. */
    public static boolean unique(ItemStack s) {
        return RealBookItem.copyId(s) != null || isBinder(s);
    }

    private static int hash(ItemStack s) {
        var id = ForgeRegistries.ITEMS.getKey(s.getItem());
        int h = (id == null ? 0 : id.toString().hashCode()) * 31 + (RealBookItem.copyId(s) != null ? RealBookItem.copyId(s).hashCode() : s.getHoverName().getString().hashCode());
        return h ^ h >>> 15;
    }

    /** Espessura na prateleira, em 1/16 (até 2, a largura de um lugar). */
    public static float thickness(ItemStack s) {
        if (s.getItem() instanceof RealBookItem) return Math.max(1.15f, Math.min(1.85f, (0.9f + RealBookItem.pages(s) / 330f) * 0.775f));
        return isBinder(s) ? 1.95f : 1.3f + Math.floorMod(hash(s), 5) * 0.1f;
    }

    /** Altura, em 1/16: nenhum livro é igual ao vizinho. */
    public static float height(ItemStack s) {
        return isBinder(s) ? 6.2f : 5.6f + Math.floorMod(hash(s) >> 4, 5) * 0.15f;
    }

    public static float depth(ItemStack s) {
        return height(s) * aspect(s);
    }

    public static float aspect(ItemStack s) {
        return s.getItem() instanceof RealBookItem ? RealBookItem.aspect(s) : isBinder(s) ? 0.82f : 0.74f;
    }
}
