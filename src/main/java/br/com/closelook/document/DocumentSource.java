package br.com.closelook.document;

import br.com.closelook.compat.CompatLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Origem de um documento importado de outro mod (livro ou fotografia). Livros importados são um
 * registro do conteúdo original e não podem ser editados (a cópia na bancada gera uma versão
 * editável). {@code storedItem} guarda o item físico quando ele foi transferido para a investigação.
 */
public final class DocumentSource {
    public enum Kind {BOOK, PHOTO}

    private final Kind kind;
    private final String adapter;
    private final CompatLevel level;
    private final String itemId;
    private final String author;
    private final List<String> rawPages;
    private CompoundTag storedItem;

    public DocumentSource(Kind kind, String adapter, CompatLevel level, String itemId, String author,
                          List<String> rawPages, @Nullable CompoundTag storedItem) {
        this.kind = kind;
        this.adapter = adapter;
        this.level = level;
        this.itemId = itemId;
        this.author = author == null ? "" : author;
        this.rawPages = List.copyOf(rawPages);
        this.storedItem = storedItem;
    }

    public Kind kind() { return kind; }
    public String adapter() { return adapter; }
    public CompatLevel level() { return level; }
    public String itemId() { return itemId; }
    public String author() { return author; }
    /** Páginas no formato original (JSON de texto do Minecraft), para o leitor original. */
    public List<String> rawPages() { return rawPages; }
    @Nullable public CompoundTag storedItem() { return storedItem; }
    public void setStoredItem(@Nullable CompoundTag t) { this.storedItem = t; }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("kind", kind.name());
        t.putString("adapter", adapter);
        t.putString("level", level.name());
        t.putString("item", itemId);
        t.putString("author", author);
        ListTag raw = new ListTag();
        rawPages.forEach(p -> raw.add(StringTag.valueOf(p)));
        t.put("raw", raw);
        if (storedItem != null) t.put("stored", storedItem);
        return t;
    }

    public static DocumentSource load(CompoundTag t) {
        Kind k;
        try {
            k = Kind.valueOf(t.getString("kind"));
        } catch (IllegalArgumentException e) {
            k = Kind.BOOK;
        }
        List<String> raw = new ArrayList<>();
        ListTag l = t.getList("raw", Tag.TAG_STRING);
        for (int i = 0; i < l.size(); i++) raw.add(l.getString(i));
        return new DocumentSource(k, t.getString("adapter"), CompatLevel.byName(t.getString("level")), t.getString("item"),
                t.getString("author"), raw, t.contains("stored", Tag.TAG_COMPOUND) ? t.getCompound("stored") : null);
    }
}
