package br.com.closelook.book;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Livro importado. O conteúdo ({@link Content}) é um só por edição e nunca muda; cada exemplar ({@link Copy}) guarda o
 * que os leitores fizeram nele: marcadores de página, riscos e folhas arrancadas.
 */
public final class Book {
    private Book() {
    }

    public record Chapter(String title, int page) {
    }

    public static final class Content {
        public String key = "", title = "", author = "", language = "", link = "", cover = "";
        public int coverWidth = 2, coverHeight = 3, coverColor = 0x6B4A2A;
        /** Quem enviou ao servidor: conta, nome de exibição e nome da conta no dia, e quando. */
        public UUID uploader;
        public String uploaderName = "", uploaderAccount = "";
        public long uploadedAt;
        /** Imagens que não puderam ser baixadas. */
        public int missing;
        public final List<BookPage> pages = new ArrayList<>();

        /** Todas as imagens usadas (capa e gravuras). */
        public java.util.Set<String> images() {
            java.util.Set<String> out = new java.util.HashSet<>();
            if (!cover.isEmpty()) out.add(cover);
            for (BookPage p : pages) for (BookBlock b : p.blocks) if (b.image != null && !b.image.isEmpty()) out.add(b.image);
            return out;
        }

        public List<Chapter> chapters() {
            List<Chapter> out = new ArrayList<>();
            for (int i = 0; i < pages.size() && out.size() < 400; i++) {
                for (BookBlock b : pages.get(i).blocks)
                    if (b.heading) {
                        String t = b.text.replace('\n', ' ').trim();
                        out.add(new Chapter(t.length() > 70 ? t.substring(0, 70) + "…" : t, i));
                        break;
                    }
            }
            return out;
        }

        public String pageName(int i) {
            BookPage p = pages.get(i);
            if (p.label.isEmpty()) return Integer.toString(i + 1);
            return p.part == 0 ? p.label : p.label + " (" + (p.part + 1) + ")";
        }

        public CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("key", key);
            t.putString("title", title);
            t.putString("author", author);
            t.putString("language", language);
            t.putString("link", link);
            t.putString("cover", cover);
            t.putInt("cw", coverWidth);
            t.putInt("ch", coverHeight);
            t.putInt("cc", coverColor);
            t.putInt("missing", missing);
            if (uploader != null) t.putUUID("by", uploader);
            t.putString("byName", uploaderName);
            t.putString("byAccount", uploaderAccount);
            t.putLong("at", uploadedAt);
            ListTag l = new ListTag();
            for (BookPage p : pages) l.add(p.save());
            t.put("pages", l);
            return t;
        }

        public static Content load(CompoundTag t) {
            Content c = new Content();
            c.key = t.getString("key");
            c.title = t.getString("title");
            c.author = t.getString("author");
            c.language = t.getString("language");
            c.link = t.getString("link");
            c.cover = t.getString("cover");
            c.coverWidth = Math.max(1, t.getInt("cw"));
            c.coverHeight = Math.max(1, t.getInt("ch"));
            c.coverColor = t.getInt("cc");
            c.missing = t.getInt("missing");
            c.uploader = t.hasUUID("by") ? t.getUUID("by") : null;
            c.uploaderName = t.getString("byName");
            c.uploaderAccount = t.getString("byAccount");
            c.uploadedAt = t.getLong("at");
            ListTag l = t.getList("pages", Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) c.pages.add(BookPage.load(l.getCompound(i)));
            return c;
        }
    }

    public static final class Copy {
        public static final byte WHOLE = 0, TORN = 1, CUT = 2;

        public final UUID id;
        public final String content;
        public final TreeSet<Integer> bookmarks = new TreeSet<>();
        public final Map<Integer, List<BookMark>> marks = new HashMap<>();
        public final TreeMap<Integer, Byte> removed = new TreeMap<>();

        public Copy(UUID id, String content) {
            this.id = id;
            this.content = content;
        }

        public List<BookMark> marksAt(int page) {
            return marks.getOrDefault(page, List.of());
        }

        public byte state(int page) {
            return removed.getOrDefault(page, WHOLE);
        }

        public CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", id);
            t.putString("content", content);
            t.putIntArray("bookmarks", bookmarks.stream().mapToInt(Integer::intValue).toArray());
            CompoundTag m = new CompoundTag();
            marks.forEach((p, l) -> {
                if (!l.isEmpty()) m.put(Integer.toString(p), BookMark.saveAll(l));
            });
            t.put("marks", m);
            CompoundTag r = new CompoundTag();
            removed.forEach((p, s) -> r.putByte(Integer.toString(p), s));
            t.put("removed", r);
            return t;
        }

        public static Copy load(CompoundTag t) {
            Copy c = new Copy(t.getUUID("id"), t.getString("content"));
            for (int b : t.getIntArray("bookmarks")) c.bookmarks.add(b);
            CompoundTag m = t.getCompound("marks");
            for (String k : m.getAllKeys()) c.marks.put(Integer.parseInt(k), BookMark.loadAll(m, k));
            CompoundTag r = t.getCompound("removed");
            for (String k : r.getAllKeys()) c.removed.put(Integer.parseInt(k), r.getByte(k));
            return c;
        }
    }
}
