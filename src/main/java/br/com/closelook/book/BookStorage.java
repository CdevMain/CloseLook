package br.com.closelook.book;

import br.com.closelook.CloseLook;
import br.com.closelook.document.DocumentRules;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Livros no disco, em world/closelook/books: {@code content/<edição>.dat} (texto, uma vez só por edição),
 * {@code copies/<uuid>.dat} (o que fizeram em cada exemplar) e {@code images/<sha1>.png}. Lidos quando alguém abre.
 */
public final class BookStorage {
    private static MinecraftServer owner;
    private static BookStorage instance;

    private final Path dir;
    /** Só os livros em uso ficam na memória; o resto volta do disco quando alguém abre. */
    private static final int MAX_CONTENTS = 12, MAX_COPIES = 256;
    private final Map<String, Book.Content> contents = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Book.Content> e) {
            return size() > MAX_CONTENTS;
        }
    };
    private final Set<UUID> dirty = new HashSet<>();
    private final Map<UUID, Book.Copy> copies = new LinkedHashMap<>(16, 0.75f, true);
    private Map<String, Info> index;

    /** Ficha de um livro no catálogo, sem precisar ler o texto dele. */
    public record Info(String key, String title, String author, String cover, int pages, UUID uploader, String uploaderName,
                       String uploaderAccount, long uploadedAt, Set<String> images) {
        static Info of(Book.Content c) {
            return new Info(c.key, c.title, c.author, c.cover, c.pages.size(), c.uploader, c.uploaderName, c.uploaderAccount, c.uploadedAt, c.images());
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("key", key);
            t.putString("title", title);
            t.putString("author", author);
            t.putString("cover", cover);
            t.putInt("pages", pages);
            if (uploader != null) t.putUUID("by", uploader);
            t.putString("byName", uploaderName);
            t.putString("byAccount", uploaderAccount);
            t.putLong("at", uploadedAt);
            ListTag l = new ListTag();
            for (String s : images) l.add(StringTag.valueOf(s));
            t.put("images", l);
            return t;
        }

        static Info load(CompoundTag t) {
            Set<String> images = new HashSet<>();
            ListTag l = t.getList("images", Tag.TAG_STRING);
            for (int i = 0; i < l.size(); i++) images.add(l.getString(i));
            return new Info(t.getString("key"), t.getString("title"), t.getString("author"), t.getString("cover"), t.getInt("pages"),
                    t.hasUUID("by") ? t.getUUID("by") : null, t.getString("byName"), t.getString("byAccount"), t.getLong("at"), images);
        }
    }
    private final Map<String, Boolean> knownImages = new java.util.concurrent.ConcurrentHashMap<>();

    public BookStorage(Path dir) {
        this.dir = dir;
    }

    public static synchronized BookStorage get(MinecraftServer server) {
        if (owner != server) {
            owner = server;
            instance = new BookStorage(server.getWorldPath(LevelResource.ROOT).resolve(CloseLook.MODID).resolve("books"));
        }
        return instance;
    }

    public static synchronized void clear() {
        owner = null;
        instance = null;
    }

    private static boolean validKey(String key) {
        return key != null && key.matches("pg\\d{1,7}-[a-z0-9]{1,16}");
    }

    private static CompoundTag read(Path file) throws IOException {
        return NbtIo.readCompressed(file.toFile());
    }

    private static void write(Path file, CompoundTag tag) throws IOException {
        Files.createDirectories(file.getParent());
        // nome próprio por thread: dois jogadores importando o mesmo livro não escrevem no mesmo rascunho
        Path tmp = file.resolveSibling(file.getFileName() + "." + Thread.currentThread().getId() + ".tmp");
        NbtIo.writeCompressed(tag, tmp.toFile());
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    @Nullable
    public Book.Content content(String key) {
        if (!validKey(key)) return null;
        Book.Content c = contents.get(key);
        if (c != null) return c;
        Path f = dir.resolve("content").resolve(key + ".dat");
        if (!Files.exists(f)) return null;
        try {
            c = Book.Content.load(read(f));
            contents.put(key, c);
            return c;
        } catch (IOException | RuntimeException e) {
            CloseLook.LOGGER.error("Close Look: não foi possível ler o livro {}", key, e);
            return null;
        }
    }

    public void putContent(Book.Content c) throws IOException {
        writeContent(c);
        register(c);
    }

    /** Só o arquivo: pode rodar fora da thread do jogo (livro grande demora). */
    public void writeContent(Book.Content c) throws IOException {
        if (!validKey(c.key)) throw new IOException("chave inválida: " + c.key);
        write(dir.resolve("content").resolve(c.key + ".dat"), c.save());
    }

    /** Põe no catálogo um livro já gravado. */
    public void register(Book.Content c) {
        contents.put(c.key, c);
        index().put(c.key, Info.of(c));
        saveIndex();
    }

    // ------------------------------------------------------------------ catálogo

    private Path indexFile() {
        return dir.resolve("index.dat");
    }

    /** O índice é só um atalho: o que faltar ou sobrar nele é acertado pelos arquivos dos livros. */
    private Map<String, Info> index() {
        if (index != null) return index;
        index = new LinkedHashMap<>();
        if (Files.exists(indexFile())) {
            try {
                ListTag l = read(indexFile()).getList("books", Tag.TAG_COMPOUND);
                for (int i = 0; i < l.size(); i++) {
                    Info e = Info.load(l.getCompound(i));
                    if (validKey(e.key())) index.put(e.key(), e);
                }
            } catch (IOException | RuntimeException e) {
                CloseLook.LOGGER.warn("Close Look: índice de livros ilegível; refazendo pelos arquivos", e);
                index.clear();
            }
        }
        Set<String> onDisk = new HashSet<>();
        Path folder = dir.resolve("content");
        if (Files.isDirectory(folder)) {
            try (Stream<Path> files = Files.list(folder)) {
                files.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".dat")).map(n -> n.substring(0, n.length() - 4))
                        .filter(BookStorage::validKey).forEach(onDisk::add);
            } catch (IOException e) {
                CloseLook.LOGGER.warn("Close Look: não foi possível listar os livros", e);
                return index;
            }
        }
        boolean changed = index.keySet().retainAll(onDisk);
        for (String key : onDisk) {
            if (index.containsKey(key)) continue;
            Book.Content c = content(key);
            if (c != null) {
                index.put(key, Info.of(c));
                changed = true;
            }
        }
        if (changed) saveIndex();
        return index;
    }

    private void saveIndex() {
        CompoundTag t = new CompoundTag();
        ListTag l = new ListTag();
        for (Info i : index.values()) l.add(i.save());
        t.put("books", l);
        try {
            write(indexFile(), t);
        } catch (IOException e) {
            CloseLook.LOGGER.error("Close Look: falha ao gravar o índice de livros", e);
        }
    }

    public Collection<Info> catalog() {
        return Collections.unmodifiableCollection(index().values());
    }

    @Nullable
    public Info info(String key) {
        return index().get(key);
    }

    public int uploadedBy(UUID player) {
        int n = 0;
        for (Info i : index().values()) if (player.equals(i.uploader())) n++;
        return n;
    }

    /**
     * Apaga o livro: o texto, as imagens que nenhum outro livro usa (nem as de {@code keep}, presas em folhas arrancadas)
     * e, pela tarefa devolvida (que pode rodar fora da thread do jogo), os exemplares dele no disco.
     */
    public Runnable delete(String key, Set<String> keep) throws IOException {
        Info gone = info(key);
        if (gone == null) return () -> {
        };
        Files.deleteIfExists(dir.resolve("content").resolve(key + ".dat"));
        index().remove(key);
        saveIndex();
        contents.remove(key);
        copies.values().removeIf(c -> {
            if (!c.content.equals(key)) return false;
            dirty.remove(c.id);
            return true;
        });
        Set<String> unused = new HashSet<>(gone.images());
        unused.removeAll(keep);
        for (Info i : index().values()) unused.removeAll(i.images());
        for (String hash : unused) {
            if (!DocumentRules.validHash(hash)) continue;
            knownImages.remove(hash);
            Files.deleteIfExists(imageFile(hash));
        }
        long now = System.currentTimeMillis();
        Path folder = dir.resolve("copies");
        return () -> {
            if (!Files.isDirectory(folder)) return;
            try (Stream<Path> files = Files.list(folder)) {
                for (Path f : files.filter(x -> x.getFileName().toString().endsWith(".dat")).toList()) {
                    try {
                        // um exemplar mais novo que a exclusão já é do livro enviado de novo
                        if (Files.getLastModifiedTime(f).toMillis() <= now && read(f).getString("content").equals(key)) Files.deleteIfExists(f);
                    } catch (IOException | RuntimeException e) {
                        CloseLook.LOGGER.warn("Close Look: exemplar {} não pôde ser conferido", f.getFileName(), e);
                    }
                }
            } catch (IOException e) {
                CloseLook.LOGGER.warn("Close Look: limpeza dos exemplares falhou", e);
            }
        };
    }

    @Nullable
    public Book.Copy copy(UUID id) {
        if (id == null) return null;
        Book.Copy c = copies.get(id);
        if (c != null) return c;
        Path f = dir.resolve("copies").resolve(id + ".dat");
        if (!Files.exists(f)) return null;
        try {
            c = Book.Copy.load(read(f));
            remember(c);
            return c;
        } catch (IOException | RuntimeException e) {
            CloseLook.LOGGER.error("Close Look: não foi possível ler o exemplar {}", id, e);
            return null;
        }
    }

    /** Exemplar igual a outro: mesmos riscos e folhas arrancadas, sem os marcadores (que são itens). */
    @Nullable
    public Book.Copy duplicate(UUID source) {
        Book.Copy from = copy(source);
        if (from == null) return null;
        CompoundTag t = from.save();
        t.putUUID("id", UUID.randomUUID());
        Book.Copy out = Book.Copy.load(t);
        out.bookmarks.clear();
        remember(out);
        changed(out);
        return out;
    }

    /** Guarda na memória; passando do limite, saem os mais antigos que já estão no disco. */
    private void remember(Book.Copy c) {
        copies.put(c.id, c);
        if (copies.size() <= MAX_COPIES) return;
        var it = copies.keySet().iterator();
        while (copies.size() > MAX_COPIES && it.hasNext()) {
            UUID id = it.next();
            if (!id.equals(c.id) && !dirty.contains(id)) it.remove();
        }
    }

    public Book.Copy newCopy(Book.Content c) {
        Book.Copy copy = new Book.Copy(UUID.randomUUID(), c.key);
        remember(copy);
        changed(copy);
        return copy;
    }

    public void changed(Book.Copy c) {
        dirty.add(c.id);
    }

    public void flush() {
        for (UUID id : new ArrayList<>(dirty)) {
            Book.Copy c = copies.get(id);
            if (c == null) {
                dirty.remove(id);
                continue;
            }
            try {
                write(dir.resolve("copies").resolve(id + ".dat"), c.save());
                dirty.remove(id);
            } catch (IOException e) {
                CloseLook.LOGGER.error("Close Look: falha ao gravar o exemplar {}", id, e);
            }
        }
    }

    // ------------------------------------------------------------------ imagens

    private Path imageFile(String hash) {
        return dir.resolve("images").resolve(hash + ".png");
    }

    /** Pode ser chamado fora da thread do servidor (durante o download). */
    public void putImage(String hash, byte[] png) throws IOException {
        Path f = imageFile(hash);
        if (Files.exists(f)) return;
        Files.createDirectories(f.getParent());
        Path tmp = f.resolveSibling(hash + ".tmp");
        Files.write(tmp, png);
        Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Imagem de livro: obra publicada, qualquer jogador pode ver (a página pode ter ido parar em outro lugar). */
    public boolean hasImage(String hash) {
        if (!DocumentRules.validHash(hash)) return false;
        if (knownImages.getOrDefault(hash, false)) return true;
        boolean ok = Files.exists(imageFile(hash));
        if (ok) knownImages.put(hash, true);
        return ok;
    }

    public byte[] image(String hash) throws IOException {
        if (!DocumentRules.validHash(hash)) throw new IOException("hash inválido");
        return Files.readAllBytes(imageFile(hash));
    }
}
