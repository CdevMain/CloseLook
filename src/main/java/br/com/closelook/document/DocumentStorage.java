package br.com.closelook.document;

import br.com.closelook.CloseLook;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Persistência do Document Engine. O índice (dono, tipo, título, linhagem) e os metadados das
 * imagens ficam em world/data/closelook_documents.dat; o conteúdo de cada documento, com suas
 * revisões, fica em world/closelook/documents/&lt;uuid&gt;.dat e as imagens em world/closelook/images.
 * Documentos são carregados sob demanda e só os alterados são regravados.
 */
public final class DocumentStorage extends SavedData {
    public static final String DATA_NAME = "closelook_documents";
    private static final int FORMAT = 1;

    /** Resumo de um documento, disponível sem carregar o arquivo. */
    public record Entry(UUID id, DocumentType type, String title, UUID owner, UUID parent, UUID root, long createdAt) {
        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", id);
            t.putString("type", type.name());
            t.putString("title", title);
            if (owner != null) t.putUUID("owner", owner);
            if (parent != null) t.putUUID("parent", parent);
            if (root != null) t.putUUID("root", root);
            t.putLong("at", createdAt);
            return t;
        }

        static Entry load(CompoundTag t) {
            return new Entry(t.getUUID("id"), DocumentType.byName(t.getString("type")), t.getString("title"),
                    t.hasUUID("owner") ? t.getUUID("owner") : null, t.hasUUID("parent") ? t.getUUID("parent") : null,
                    t.hasUUID("root") ? t.getUUID("root") : null, t.getLong("at"));
        }

        static Entry of(Document d) {
            DocumentLineage l = d.lineage();
            return new Entry(d.id(), d.type(), d.title(), d.owner(), l == null ? null : l.parent(),
                    l == null ? null : l.root(), d.createdAt());
        }
    }

    private final Map<UUID, Entry> index = new LinkedHashMap<>();
    private final Map<String, ImageInfo> images = new LinkedHashMap<>();
    private final Map<UUID, Document> loaded = new HashMap<>();
    private final Set<UUID> dirtyDocs = new HashSet<>();
    private Path dir;

    public DocumentStorage() {
    }

    public DocumentStorage(Path dir) {
        this.dir = dir;
    }

    public static DocumentStorage get(MinecraftServer server) {
        DocumentStorage s = server.overworld().getDataStorage().computeIfAbsent(DocumentStorage::load, DocumentStorage::new, DATA_NAME);
        if (s.dir == null) s.dir = server.getWorldPath(LevelResource.ROOT).resolve(CloseLook.MODID);
        return s;
    }

    public Path documentsDir() {
        return dir.resolve("documents");
    }

    public Path imagesDir() {
        return dir.resolve("images");
    }

    // ------------------------------------------------------------------ documentos

    public boolean exists(UUID id) {
        return id != null && index.containsKey(id);
    }

    public Entry entry(UUID id) {
        return id == null ? null : index.get(id);
    }

    /** Documento completo, lido do arquivo na primeira consulta. */
    public Document get(UUID id) {
        if (id == null || !index.containsKey(id)) return null;
        Document d = loaded.get(id);
        if (d != null) return d;
        Path file = documentsDir().resolve(id + ".dat");
        try {
            if (!Files.exists(file)) return null;
            d = Document.load(NbtIo.readCompressed(file.toFile()));
            loaded.put(id, d);
            return d;
        } catch (IOException | RuntimeException e) {
            CloseLook.LOGGER.error("Close Look: não foi possível ler o documento {}", id, e);
            return null;
        }
    }

    /** Registra um documento novo ou alterado; o arquivo é gravado no próximo salvamento. */
    public void put(Document d) {
        index.put(d.id(), Entry.of(d));
        loaded.put(d.id(), d);
        dirtyDocs.add(d.id());
        setDirty();
    }

    /** Índice de todos os documentos (para o painel da DM). */
    public java.util.Collection<Entry> entries() {
        return java.util.Collections.unmodifiableCollection(index.values());
    }

    public java.util.Collection<ImageInfo> images() {
        return java.util.Collections.unmodifiableCollection(images.values());
    }

    public int countOwnedBy(UUID player) {
        int n = 0;
        for (Entry e : index.values()) if (player.equals(e.owner())) n++;
        return n;
    }

    /** Cópias feitas diretamente a partir do documento. */
    public List<Entry> childrenOf(UUID id) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : index.values()) if (id.equals(e.parent())) out.add(e);
        return out;
    }

    // ------------------------------------------------------------------ imagens

    public ImageInfo image(String hash) {
        return hash == null ? null : images.get(hash);
    }

    public int imagesUploadedBy(UUID player) {
        int n = 0;
        for (ImageInfo i : images.values()) if (player.equals(i.uploader())) n++;
        return n;
    }

    /** Guarda o arquivo da imagem (se ainda não existir) e registra quem enviou primeiro. */
    public ImageInfo storeImage(ImageStore.Prepared img, UUID uploader, long now) throws IOException {
        ImageInfo existing = images.get(img.hash());
        ImageStore.write(imagesDir(), img);
        if (existing != null) return existing;
        ImageInfo info = new ImageInfo(img.hash(), uploader, img.width(), img.height(), img.png().length, now);
        images.put(info.hash(), info);
        setDirty();
        return info;
    }

    public byte[] readImage(String hash) throws IOException {
        return ImageStore.read(imagesDir(), hash);
    }

    // ------------------------------------------------------------------ gravação

    /** Grava os arquivos dos documentos alterados (escrita atômica: arquivo temporário + troca). */
    public void flushDocuments() {
        if (dirtyDocs.isEmpty()) return;
        Path docs = documentsDir();
        try {
            Files.createDirectories(docs);
        } catch (IOException e) {
            CloseLook.LOGGER.error("Close Look: não foi possível criar {}", docs, e);
            return;
        }
        for (UUID id : new ArrayList<>(dirtyDocs)) {
            Document d = loaded.get(id);
            if (d == null) {
                dirtyDocs.remove(id);
                continue;
            }
            Path tmp = docs.resolve(id + ".tmp");
            try {
                NbtIo.writeCompressed(d.save(), tmp.toFile());
                Files.move(tmp, docs.resolve(id + ".dat"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                dirtyDocs.remove(id);
            } catch (IOException e) {
                try {
                    Files.move(tmp, docs.resolve(id + ".dat"), StandardCopyOption.REPLACE_EXISTING);
                    dirtyDocs.remove(id);
                } catch (IOException e2) {
                    CloseLook.LOGGER.error("Close Look: falha ao gravar o documento {}", id, e2);
                }
            }
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        flushDocuments();
        tag.putInt("format", FORMAT);
        ListTag docs = new ListTag();
        for (Entry e : index.values()) docs.add(e.save());
        tag.put("documents", docs);
        ListTag imgs = new ListTag();
        for (ImageInfo i : images.values()) imgs.add(i.save());
        tag.put("images", imgs);
        return tag;
    }

    public static DocumentStorage load(CompoundTag tag) {
        DocumentStorage s = new DocumentStorage();
        s.read(tag);
        return s;
    }

    /** Usado pelos testes: carrega o índice apontando para uma pasta específica. */
    public static DocumentStorage load(CompoundTag tag, Path dir) {
        DocumentStorage s = new DocumentStorage(dir);
        s.read(tag);
        return s;
    }

    private void read(CompoundTag tag) {
        ListTag docs = tag.getList("documents", Tag.TAG_COMPOUND);
        for (int i = 0; i < docs.size(); i++) {
            Entry e = Entry.load(docs.getCompound(i));
            index.put(e.id(), e);
        }
        ListTag imgs = tag.getList("images", Tag.TAG_COMPOUND);
        for (int i = 0; i < imgs.size(); i++) {
            ImageInfo info = ImageInfo.load(imgs.getCompound(i));
            images.put(info.hash(), info);
        }
    }

    /** Gravação atômica com cópia da versão anterior (ver {@link br.com.closelook.core.SafeData}). */
    @Override
    public void save(java.io.File file) {
        br.com.closelook.core.SafeData.write(this, file);
    }
}
