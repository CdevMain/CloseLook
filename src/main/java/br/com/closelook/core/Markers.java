package br.com.closelook.core;

import br.com.closelook.CloseLook;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.ImageStore;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Marcadores de quem faz o servidor: todo PNG da pasta {@code config/closelook/marcadores} (e os que vierem no jar, em
 * {@code closelook_marcadores}) entra na grade de marcas do editor. A imagem vai para o depósito comum, pelo hash.
 */
public final class Markers {
    public static final int MAX = 200;
    private static final int MAX_FILE = 8 * 1024 * 1024, MAX_SIDE = 4096;
    /** Dono das imagens dos marcadores: não contam no limite de ninguém. */
    private static final UUID OWNER = new UUID(0, 0x4D41524BL);

    public record Marker(String name, String hash, int width, int height) {
    }

    private record Seen(long size, long time, Marker marker) {
    }

    private static Map<String, Seen> files = new HashMap<>();
    private static Set<String> hashes = Set.of();
    private static DocumentStorage from;

    private Markers() {
    }

    public static Path folder() {
        return FMLPaths.CONFIGDIR.get().resolve("closelook").resolve("marcadores");
    }

    /** Este hash é de um marcador que está na pasta agora? */
    public static boolean has(String hash) {
        return hashes.contains(hash);
    }

    public static synchronized void clear() {
        files = new HashMap<>();
        hashes = Set.of();
        from = null;
    }

    /** Relê a pasta; só abre de novo os arquivos que mudaram. */
    public static synchronized List<Marker> scan(MinecraftServer server) {
        DocumentStorage docs = DocumentStorage.get(server);
        if (from != docs) clear();
        from = docs;
        Path dir = folder();
        try {
            if (!Files.isDirectory(dir)) {
                Files.createDirectories(dir);
                Files.writeString(dir.resolve("LEIA-ME.txt"), "Ponha aqui qualquer PNG: ele aparece no editor de papel, em Marca/sprite.\nPut any PNG here: it shows up in the paper editor, under Mark/sprite.\n");
            }
        } catch (IOException e) {
            CloseLook.LOGGER.warn("Close Look: a pasta de marcadores {} não pôde ser criada", dir, e);
        }
        Map<String, Seen> now = new HashMap<>();
        List<Marker> out = new ArrayList<>();
        var mod = ModList.get().getModFileById(CloseLook.MODID);
        if (mod != null) read(docs, mod.getFile().findResource("closelook_marcadores"), "jar:", now, out);
        read(docs, dir, "", now, out);
        files = now;
        hashes = out.stream().map(Marker::hash).collect(Collectors.toUnmodifiableSet());
        return out;
    }

    private static void read(DocumentStorage docs, Path dir, String prefix, Map<String, Seen> now, List<Marker> out) {
        if (!Files.isDirectory(dir)) return;
        List<Path> found;
        try (var s = Files.walk(dir, 4)) {
            found = s.filter(f -> f.getFileName() != null && f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png") && Files.isRegularFile(f))
                    .sorted(Comparator.comparing(f -> f.toString().toLowerCase(Locale.ROOT))).toList();
        } catch (IOException | RuntimeException e) {
            CloseLook.LOGGER.warn("Close Look: a pasta de marcadores {} não pôde ser lida", dir, e);
            return;
        }
        for (Path f : found) {
            if (out.size() >= MAX) return;
            String key = prefix + f;
            try {
                long size = Files.size(f), time = Files.getLastModifiedTime(f).toMillis();
                Seen old = files.get(key);
                if (old == null || old.size != size || old.time != time) old = new Seen(size, time, load(docs, f, size));
                now.put(key, old);
                if (old.marker != null) out.add(old.marker);
            } catch (IOException | RuntimeException e) {
                CloseLook.LOGGER.warn("Close Look: marcador {} não pôde ser lido", f, e);
            }
        }
    }

    private static Marker load(DocumentStorage docs, Path f, long size) throws IOException {
        String file = f.getFileName().toString(), name = file.substring(0, file.length() - 4).replace('_', ' ').strip();
        if (name.length() > 40) name = name.substring(0, 40);
        try {
            if (size > MAX_FILE) throw new IOException("mais de 8 MB");
            var img = ImageStore.prepare(fit(Files.readAllBytes(f)));
            var info = docs.storeImage(img, OWNER, System.currentTimeMillis());
            return new Marker(name, info.hash(), info.width(), info.height());
        } catch (IOException | ImageStore.ImageException e) {
            CloseLook.LOGGER.warn("Close Look: {} não é um PNG que sirva de marcador ({})", file, e.getMessage());
            return null;
        }
    }

    /** Encolhe o que passa do limite das imagens dos papéis, em dimensão ou em tamanho. */
    private static byte[] fit(byte[] data) throws IOException {
        int w, h;
        BufferedImage img;
        try (var in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            var readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IOException("não é uma imagem");
            var r = readers.next();
            try {
                r.setInput(in, true, true);
                w = r.getWidth(0);
                h = r.getHeight(0);
                if (w > MAX_SIDE || h > MAX_SIDE) throw new IOException("mais de " + MAX_SIDE + " pixels");
                if (Math.max(w, h) <= ImageStore.MAX_DIMENSION && data.length <= ImageStore.MAX_UPLOAD_BYTES) return data;
                img = r.read(0);
            } finally {
                r.dispose();
            }
        }
        for (int side = ImageStore.MAX_DIMENSION; side >= 64; side = side * 3 / 4) {
            double k = Math.min(1, side / (double) Math.max(w, h));
            int tw = Math.max(1, (int) Math.round(w * k)), th = Math.max(1, (int) Math.round(h * k));
            // pela metade de cada vez: de uma vez só, o desenho fica serrilhado
            BufferedImage now = img;
            while (now.getWidth() > tw || now.getHeight() > th) now = scale(now, Math.max(tw, now.getWidth() / 2), Math.max(th, now.getHeight() / 2));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(now, "png", out);
            if (out.size() <= ImageStore.MAX_UPLOAD_BYTES) return out.toByteArray();
        }
        throw new IOException("grande demais");
    }

    private static BufferedImage scale(BufferedImage from, int w, int h) {
        BufferedImage to = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = to.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(from, 0, 0, w, h, null);
        g.dispose();
        return to;
    }
}
