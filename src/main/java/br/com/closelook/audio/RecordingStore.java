package br.com.closelook.audio;

import br.com.closelook.CloseLook;
import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/**
 * Gravações em {@code <mundo>/data/closelook/recordings/<id>.clrc}. Escrita atômica (arquivo temporário e troca),
 * cache pequeno das fitas em uso (as sujas nunca saem do cache antes de gravadas no disco) e gravação no salvamento
 * do mundo e ao desligar o servidor. Os arquivos ficam também cobertos pelo backup do mod (pasta data/closelook).
 */
public final class RecordingStore {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int CACHE = 24;
    private static final Map<MinecraftServer, RecordingStore> STORES = new WeakHashMap<>();

    private final Path dir;
    private final LinkedHashMap<UUID, Recording> cache = new LinkedHashMap<>(16, 0.75f, true);

    private RecordingStore(Path dir) {
        this.dir = dir;
    }

    public static synchronized RecordingStore get(MinecraftServer server) {
        return STORES.computeIfAbsent(server, s -> new RecordingStore(
                s.getWorldPath(LevelResource.ROOT).resolve("data").resolve(CloseLook.MODID).resolve("recordings")));
    }

    /** Esquece o servidor (ao desligar), depois de gravar tudo. */
    public static synchronized void close(MinecraftServer server) {
        RecordingStore s = STORES.remove(server);
        if (s != null) s.flush();
    }

    public Path dir() {
        return dir;
    }

    private Path file(UUID id) {
        return dir.resolve(id + ".clrc");
    }

    public synchronized Recording create(CassetteTier tier) {
        Recording r = new Recording(UUID.randomUUID(), tier.capacityMs);
        put(r);
        return r;
    }

    private void put(Recording r) {
        cache.put(r.id(), r);
        trim();
    }

    private void trim() {
        if (cache.size() <= CACHE) return;
        Iterator<Map.Entry<UUID, Recording>> it = cache.entrySet().iterator();
        while (cache.size() > CACHE && it.hasNext()) {
            Recording r = it.next().getValue();
            // sem conseguir gravar, ou ainda gravando: fica na memória
            if (writing.containsKey(r.id()) || r.dirty() && !save(r)) continue;
            it.remove();
        }
    }

    @Nullable
    public synchronized Recording get(@Nullable UUID id) {
        if (id == null) return null;
        Recording r = cache.get(id);
        if (r != null) return r;
        Path f = file(id);
        if (!Files.isRegularFile(f)) return null;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(f)))) {
            r = Recording.read(in);
            put(r);
            return r;
        } catch (IOException e) {
            LOG.error("[CloseLook] gravação {} ilegível: {}", id, e.toString());
            return null;
        }
    }

    /** Cópia exata em um novo arquivo. */
    @Nullable
    public synchronized Recording copy(UUID source) {
        Recording r = get(source);
        if (r == null) return null;
        Recording c = r.copy(UUID.randomUUID());
        put(c);
        save(c);
        return c;
    }

    /** Número da última versão entregue para gravar e da última que chegou ao disco, por fita. */
    private final Map<UUID, Long> writing = new HashMap<>();
    private final Map<UUID, Long> onDisk = new HashMap<>();
    private final Object disk = new Object();
    private long version;

    private static byte[] bytes(Recording r) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream((int) Math.min(Recording.MAX_BYTES, r.bytes() + 4096));
        r.write(new DataOutputStream(buf));
        return buf.toByteArray();
    }

    /** Grava já: quem chama só segue com a fita no disco. */
    public synchronized boolean save(Recording r) {
        try {
            byte[] data = bytes(r);
            long v = ++version;
            r.clean();
            writing.remove(r.id());
            write(r.id(), data, v);
            return true;
        } catch (IOException e) {
            r.touch();
            LOG.error("[CloseLook] falha ao gravar a fita {}: {}", r.id(), e.toString());
            return false;
        }
    }

    private void write(UUID id, byte[] data, long v) throws IOException {
        synchronized (disk) {
            // uma versão mais nova já chegou ao disco: esta ficou para trás
            if (onDisk.getOrDefault(id, 0L) > v) return;
            Files.createDirectories(dir);
            Path tmp = dir.resolve(id + ".tmp");
            Files.write(tmp, data);
            try {
                Files.move(tmp, file(id), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file(id), StandardCopyOption.REPLACE_EXISTING);
            }
            onDisk.put(id, v);
        }
    }

    /** Ao desligar: tudo que mudou, e o que o salvamento automático ainda não terminou, vai para o disco agora. */
    public synchronized void flush() {
        for (Recording r : new ArrayList<>(cache.values())) if (r.dirty() || writing.containsKey(r.id())) save(r);
    }

    /** Salvamento automático: o disco trabalha em outra thread (uma fita longa tem vários megabytes). */
    public synchronized void flushLater() {
        for (Recording r : cache.values()) {
            if (!r.dirty()) continue;
            byte[] data;
            try {
                data = bytes(r);
            } catch (IOException e) {
                LOG.error("[CloseLook] falha ao gravar a fita {}: {}", r.id(), e.toString());
                continue;
            }
            long v = ++version;
            r.clean();
            writing.put(r.id(), v);
            net.minecraft.Util.ioPool().execute(() -> {
                boolean ok = true;
                try {
                    write(r.id(), data, v);
                } catch (IOException e) {
                    ok = false;
                    LOG.error("[CloseLook] falha ao gravar a fita {}: {}", r.id(), e.toString());
                }
                synchronized (this) {
                    if (!ok) r.touch(); // tenta de novo no próximo salvamento
                    writing.remove(r.id(), v);
                }
            });
        }
    }

    /** Ids de todas as gravações no disco e no cache (painel admin). */
    public synchronized List<UUID> ids() {
        Set<UUID> out = new LinkedHashSet<>(cache.keySet());
        if (Files.isDirectory(dir)) {
            try (Stream<Path> files = Files.list(dir)) {
                files.forEach(p -> {
                    String n = p.getFileName().toString();
                    if (!n.endsWith(".clrc")) return;
                    try {
                        out.add(UUID.fromString(n.substring(0, n.length() - 5)));
                    } catch (IllegalArgumentException ignored) {
                    }
                });
            } catch (IOException e) {
                LOG.warn("[CloseLook] não foi possível listar as gravações: {}", e.toString());
            }
        }
        return new ArrayList<>(out);
    }
}
