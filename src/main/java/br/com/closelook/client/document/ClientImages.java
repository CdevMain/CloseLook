package br.com.closelook.client.document;

import br.com.closelook.CloseLook;
import br.com.closelook.core.ImageTransfer;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SImageUpload;
import br.com.closelook.network.packets.C2SRequestImage;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Imagens no cliente: baixadas sob demanda pelo hash (só quando aparecem na tela), guardadas como
 * texturas dinâmicas durante a sessão; e envio em partes de um PNG escolhido pelo jogador.
 */
public final class ClientImages {
    public enum State {LOADING, READY, FAILED}

    public static final class Entry {
        public State state = State.LOADING;
        public ResourceLocation texture;
        public int width, height;
        ByteArrayOutputStream data = new ByteArrayOutputStream(0);
        int received;
        long requestedAt;
        int attempts;
        long lastUsed;
        long failedAt;
        boolean decoding;
    }

    public record UploadResult(boolean ok, String hash, int width, int height, String errorKey) {
    }

    private static final Map<String, Entry> CACHE = new HashMap<>();
    private static final Map<Integer, Consumer<UploadResult>> UPLOADS = new HashMap<>();
    private static int nextUpload = 1;

    private static final long RETRY_MS = 4000;
    private static final int MAX_ATTEMPTS = 4;
    /** Falha não é para sempre: depois deste tempo a imagem é pedida de novo. */
    private static final long FAILED_RETRY_MS = 30_000;
    /** Limite de texturas na memória de vídeo; as que ficaram sem uso há mais tempo saem primeiro. */
    private static final int MAX_CACHED = 128;
    private static final long MAX_BYTES = 160L * 1024 * 1024;
    private static final long IDLE_MS = 60_000;
    private static long lastSweep;

    private ClientImages() {
    }

    /** Estado da imagem; na primeira consulta pede ao servidor informando o documento por onde é vista. */
    public static Entry get(String hash, DocContext ctx) {
        Entry e = find(hash, ctx);
        br.com.closelook.client.world.StaticMeshes.image(hash, ctx, e);
        return e;
    }

    private static Entry find(String hash, DocContext ctx) {
        Entry e = CACHE.get(hash);
        long now = net.minecraft.Util.getMillis();
        sweep(now);
        if (e == null) {
            e = new Entry();
            CACHE.put(hash, e);
        } else {
            e.lastUsed = now;
            if (e.state == State.FAILED && now - e.failedAt >= FAILED_RETRY_MS) {
                e.state = State.LOADING;
                e.attempts = 0;
            }
            if (e.decoding || e.state != State.LOADING || now - e.requestedAt < RETRY_MS) return e;
            // Jogo pausado (single player): o servidor está parado e não responde; não conta como tentativa.
            if (Minecraft.getInstance().isPaused()) {
                e.requestedAt = now;
                return e;
            }
            if (e.attempts >= MAX_ATTEMPTS) {
                // Sem resposta depois de várias tentativas: mostra falha em vez de "…" para sempre.
                e.state = State.FAILED;
                e.failedAt = now;
                CloseLook.LOGGER.warn("Close Look: imagem {} sem resposta do servidor", hash);
                return e;
            }
        }
        // Primeiro pedido, ou resposta que não chegou: pede de novo.
        e.requestedAt = now;
        e.lastUsed = now;
        e.attempts++;
        e.received = 0;
        e.data.reset();
        NetworkHandler.sendToServer(new C2SRequestImage(hash, ctx));
        return e;
    }

    public static void receive(String hash, int part, int parts, byte[] data) {
        Entry e = CACHE.get(hash);
        if (e == null) return; // ninguém espera mais por ela
        if (parts == 0) {
            if (e.state == State.LOADING) CloseLook.LOGGER.info("Close Look: o servidor recusou a imagem {}", hash);
            e.state = State.FAILED;
            e.failedAt = net.minecraft.Util.getMillis();
            return;
        }
        if (part == parts - 1 || part == 0)
            CloseLook.LOGGER.debug("Close Look: imagem {} parte {}/{} chegou (estado {}, recebidas {})", hash, part + 1, parts, e.state, e.received);
        if (e.state != State.LOADING || e.decoding) return;
        if (part == 0) {
            e.received = 0;
            e.data.reset();
        }
        if (part != e.received) return;
        e.data.writeBytes(data);
        e.received++;
        // Chegou um pedaço: o tempo para pedir de novo conta a partir daqui (imagens grandes chegam aos poucos).
        e.requestedAt = net.minecraft.Util.getMillis();
        if (e.received < parts) return;
        byte[] png = e.data.toByteArray();
        e.data = new ByteArrayOutputStream(0);
        e.decoding = true;
        Minecraft mc = Minecraft.getInstance();
        // Abrir uma imagem grande leva vários milissegundos: fora da thread do jogo, para não dar tranco.
        java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try {
                // Pelo stream: a versão que recebe byte[] usa a pilha de 64 KB e quebrava com imagem maior que isso.
                return NativeImage.read(new java.io.ByteArrayInputStream(png));
            } catch (IOException ex) {
                throw new java.util.concurrent.CompletionException(ex);
            }
        }, net.minecraft.Util.backgroundExecutor()).whenCompleteAsync((img, error) -> ready(hash, e, img, error), mc);
    }

    private static void ready(String hash, Entry e, NativeImage img, Throwable error) {
        e.decoding = false;
        if (CACHE.get(hash) != e) {
            // saiu do mundo, ou a imagem foi descartada enquanto abria
            if (img != null) img.close();
            return;
        }
        try {
            if (img == null) throw new IOException(error);
            e.width = img.getWidth();
            e.height = img.getHeight();
            e.texture = Minecraft.getInstance().getTextureManager()
                    .register("closelook_image_" + hash.substring(0, 12), new DynamicTexture(img));
            e.state = State.READY;
        } catch (IOException | RuntimeException ex) {
            CloseLook.LOGGER.warn("Close Look: imagem {} inválida", hash, ex);
            e.state = State.FAILED;
            e.failedAt = net.minecraft.Util.getMillis();
        }
    }

    /** Envia um PNG em partes; o resultado chega pelo callback. */
    public static void upload(byte[] png, Consumer<UploadResult> callback) {
        int id = nextUpload++;
        UPLOADS.put(id, callback);
        int chunk = ImageTransfer.UPLOAD_CHUNK;
        int parts = Math.max(1, (png.length + chunk - 1) / chunk);
        for (int i = 0; i < parts; i++)
            NetworkHandler.sendToServer(new C2SImageUpload(id, i, parts, png.length,
                    Arrays.copyOfRange(png, i * chunk, Math.min(png.length, (i + 1) * chunk))));
    }

    public static void uploadResult(int uploadId, boolean ok, String hash, int width, int height, String errorKey) {
        Consumer<UploadResult> cb = UPLOADS.remove(uploadId);
        if (ok) release(CACHE.remove(hash)); // força baixar a versão regravada pelo servidor
        if (cb != null) cb.accept(new UploadResult(ok, hash, width, height, errorKey));
    }

    private static void release(Entry e) {
        if (e != null && e.texture != null) Minecraft.getInstance().getTextureManager().release(e.texture);
    }

    /** Libera texturas sem uso quando o cache passa do limite (a imagem volta a ser pedida se aparecer de novo). */
    private static void sweep(long now) {
        if (now - lastSweep < 5000) return;
        lastSweep = now;
        long bytes = 0;
        for (Entry e : CACHE.values()) bytes += e.width * 4L * e.height;
        if (CACHE.size() <= MAX_CACHED && bytes <= MAX_BYTES) return;
        var it = CACHE.entrySet().iterator();
        while (it.hasNext() && (CACHE.size() > MAX_CACHED / 2 || bytes > MAX_BYTES / 2)) {
            Entry e = it.next().getValue();
            if (!e.decoding && now - e.lastUsed > IDLE_MS) {
                bytes -= e.width * 4L * e.height;
                release(e);
                it.remove();
            }
        }
    }

    /** Ao sair do mundo: libera as texturas. */
    public static void clear() {
        for (Entry e : CACHE.values())
            if (e.texture != null) Minecraft.getInstance().getTextureManager().release(e.texture);
        CACHE.clear();
        UPLOADS.clear();
    }
}
