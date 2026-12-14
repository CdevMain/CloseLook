package br.com.closelook.core;

import br.com.closelook.CloseLook;
import br.com.closelook.document.DocAccess;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.ImageInfo;
import br.com.closelook.document.ImageStore;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.S2CImageData;
import br.com.closelook.network.packets.S2CImageUploadResult;
import net.minecraft.server.level.ServerPlayer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Transferência de imagens em partes. Envio: o cliente manda o PNG em pedaços (pacotes
 * cliente→servidor têm limite de 32 KiB); o servidor junta, valida, regrava e guarda pelo hash.
 * Download: só é enviado a quem pode ler um documento que usa a imagem, ou a quem a enviou.
 */
public final class ImageTransfer {
    public static final int UPLOAD_CHUNK = 30_000;
    /** Pedaços pequenos: pacotes grandes (centenas de KB) se perdem no caminho em alguns ambientes, sem erro no log. */
    public static final int DOWNLOAD_CHUNK = 30_000;
    private static final int MAX_PARTS = ImageStore.MAX_UPLOAD_BYTES / UPLOAD_CHUNK + 1;

    private static final class Pending {
        final int uploadId, parts, totalBytes;
        int received;
        final ByteArrayOutputStream data = new ByteArrayOutputStream();

        Pending(int uploadId, int parts, int totalBytes) {
            this.uploadId = uploadId;
            this.parts = parts;
            this.totalBytes = totalBytes;
        }
    }

    private static final Map<UUID, Pending> UPLOADS = new ConcurrentHashMap<>();
    /**
     * Download espaçado: no máximo {@link #CHUNKS_PER_TICK} pedaços por jogador a cada tick. Fotos de câmera têm
     * 7–8 pedaços; mandar tudo no mesmo instante fazia parte deles sumir no caminho e a imagem nunca completava.
     */
    private static final Map<UUID, java.util.ArrayDeque<S2CImageData>> OUTBOX = new ConcurrentHashMap<>();
    public static final int CHUNKS_PER_TICK = 2;

    private ImageTransfer() {
    }

    public static void forget(UUID player) {
        UPLOADS.remove(player);
        OUTBOX.remove(player);
    }

    public static void clear() {
        UPLOADS.clear();
        OUTBOX.clear();
        LOGGED.clear();
        Markers.clear();
    }

    /** Chamado a cada tick do servidor: envia os próximos pedaços de imagem de cada jogador. */
    public static void tick(net.minecraft.server.MinecraftServer server) {
        if (OUTBOX.isEmpty()) return;
        var it = OUTBOX.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            java.util.ArrayDeque<S2CImageData> q = e.getValue();
            synchronized (q) {
                for (int i = 0; i < CHUNKS_PER_TICK && !q.isEmpty(); i++) {
                    S2CImageData m = q.poll();
                    if (m.part() == m.parts() - 1 && logOnce("sent" + m.hash()))
                        CloseLook.LOGGER.info("Close Look: imagem {} enviada ({} partes)", m.hash(), m.parts());
                    NetworkHandler.sendTo(p, m);
                }
                if (q.isEmpty()) it.remove();
            }
        }
    }

    /** Põe a imagem em pedaços na fila do jogador (um pedido repetido da mesma imagem recomeça do zero). */
    public static int enqueue(UUID player, String hash, byte[] data, int width, int height) {
        int parts = Math.max(1, (data.length + DOWNLOAD_CHUNK - 1) / DOWNLOAD_CHUNK);
        java.util.ArrayDeque<S2CImageData> q = OUTBOX.computeIfAbsent(player, k -> new java.util.ArrayDeque<>());
        synchronized (q) {
            q.removeIf(m -> m.hash().equals(hash));
            for (int i = 0; i < parts; i++) {
                byte[] chunk = Arrays.copyOfRange(data, i * DOWNLOAD_CHUNK, Math.min(data.length, (i + 1) * DOWNLOAD_CHUNK));
                q.add(new S2CImageData(hash, i, parts, width, height, chunk));
            }
        }
        return parts;
    }

    /** Pedaços ainda na fila de um jogador (testes). */
    public static int queued(UUID player) {
        var q = OUTBOX.get(player);
        return q == null ? 0 : q.size();
    }

    private static void fail(ServerPlayer player, int uploadId, String key) {
        UPLOADS.remove(player.getUUID());
        NetworkHandler.sendTo(player, new S2CImageUploadResult(uploadId, false, "", 0, 0, key));
    }

    public static void receive(ServerPlayer player, int uploadId, int part, int parts, int totalBytes, byte[] chunk) {
        UUID id = player.getUUID();
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        SharingManager.Actor actor = SharingManager.Actor.of(storage, player);
        if (part == 0) {
            if (actor.editLocked()) {
                fail(player, uploadId, "closelook.board.status.no_permission");
                return;
            }
            if (parts <= 0 || parts > MAX_PARTS || totalBytes <= 0 || totalBytes > ImageStore.MAX_UPLOAD_BYTES) {
                fail(player, uploadId, "closelook.image.too_large");
                return;
            }
            DocumentStorage docs = DocumentStorage.get(player.server);
            if (!actor.serverAdmin() && docs.imagesUploadedBy(id) >= ImageStore.MAX_IMAGES_PER_PLAYER) {
                fail(player, uploadId, "closelook.image.limit");
                return;
            }
            UPLOADS.put(id, new Pending(uploadId, parts, totalBytes));
        }
        Pending p = UPLOADS.get(id);
        if (p == null || p.uploadId != uploadId || part != p.received || chunk.length > UPLOAD_CHUNK) {
            fail(player, uploadId, "closelook.image.bad_format");
            return;
        }
        p.data.writeBytes(chunk);
        p.received++;
        if (p.data.size() > p.totalBytes) {
            fail(player, uploadId, "closelook.image.too_large");
            return;
        }
        if (p.received < p.parts) return;
        UPLOADS.remove(id);
        try {
            ImageStore.Prepared img = ImageStore.prepare(p.data.toByteArray());
            ImageInfo info = DocumentStorage.get(player.server).storeImage(img, id, System.currentTimeMillis());
            NetworkHandler.sendTo(player, new S2CImageUploadResult(uploadId, true, info.hash(), info.width(), info.height(), ""));
        } catch (ImageStore.ImageException e) {
            fail(player, uploadId, "closelook.image." + e.problem.name().toLowerCase());
        } catch (IOException e) {
            CloseLook.LOGGER.error("Close Look: falha ao gravar imagem", e);
            fail(player, uploadId, "closelook.image.io");
        }
    }

    /** Envia a imagem se o jogador puder vê-la; caso contrário avisa a falha (o cliente para de pedir). */
    /** Se o jogador pode baixar a imagem: quem enviou, ou quem lê um documento/ficha que a usa pelo contexto. */
    public static boolean allowed(ServerPlayer player, String hash, DocContext ctx) {
        DocumentStorage docs = DocumentStorage.get(player.server);
        ImageInfo info = docs.image(hash);
        if (info == null) return false;
        if (player.getUUID().equals(info.uploader())) return true;
        // Administração vê tudo (cards do painel da DM).
        if (SharingManager.Actor.of(InvestigationStorage.get(player.server), player).serverAdmin()) return true;
        if (ctx == null) return false;
        DocAccess acc = DocumentAccess.resolve(player, ctx);
        if (acc != null && acc.read() && acc.document() != null && DocumentManager.references(acc.document(), hash)) return true;
        // O mesmo contexto pode apontar para uma ficha de personagem (foto da ficha).
        var ch = CharacterAccess.resolve(player, ctx);
        return ch != null && ch.sheet() != null && CharacterManager.references(ch.sheet(), hash);
    }

    /** Registro de diagnóstico (no máximo um por imagem a cada 20 s). */
    private static final Map<String, Long> LOGGED = new ConcurrentHashMap<>();

    static boolean logOnce(String key) {
        long now = System.currentTimeMillis();
        Long last = LOGGED.get(key);
        if (last != null && now - last < 20_000) return false;
        if (LOGGED.size() > 2000) LOGGED.clear();
        LOGGED.put(key, now);
        return true;
    }

    public static void request(ServerPlayer player, String hash, DocContext ctx) {
        if (logOnce("req" + hash))
            CloseLook.LOGGER.info("Close Look: pedido da imagem {} por {} (contexto {})", hash, player.getGameProfile().getName(),
                    ctx == null ? "nenhum" : ctx.kind());
        var books = br.com.closelook.book.BookStorage.get(player.server);
        if (books.hasImage(hash)) {
            try {
                enqueue(player.getUUID(), hash, books.image(hash), 0, 0);
                return;
            } catch (IOException e) {
                CloseLook.LOGGER.warn("Close Look: imagem de livro {} não pôde ser lida", hash, e);
            }
        }
        DocumentStorage docs = DocumentStorage.get(player.server);
        ImageInfo info = docs.image(hash);
        boolean allowed;
        try {
            allowed = info != null && Markers.has(hash) || allowed(player, hash, ctx);
        } catch (RuntimeException e) {
            // Nunca deixar o cliente esperando para sempre: falha vira "✕" e fica no log.
            CloseLook.LOGGER.warn("Close Look: falha ao autorizar imagem {}", hash, e);
            allowed = false;
        }
        if (!allowed) {
            CloseLook.LOGGER.info("Close Look: imagem {} recusada para {} (registro {}, contexto {})", hash,
                    player.getGameProfile().getName(), info == null ? "inexistente" : "ok", ctx == null ? "nenhum" : ctx.kind());
            NetworkHandler.sendTo(player, new S2CImageData(hash, 0, 0, 0, 0, new byte[0]));
            return;
        }
        try {
            enqueue(player.getUUID(), hash, docs.readImage(hash), info.width(), info.height());
        } catch (IOException e) {
            CloseLook.LOGGER.warn("Close Look: imagem {} não encontrada no disco", hash);
            NetworkHandler.sendTo(player, new S2CImageData(hash, 0, 0, 0, 0, new byte[0]));
        }
    }
}
