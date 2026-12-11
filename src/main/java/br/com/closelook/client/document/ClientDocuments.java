package br.com.closelook.client.document;

import br.com.closelook.network.DocContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.DocumentView;
import br.com.closelook.network.packets.C2SOpenDocument;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Conteúdo de documentos usado nas miniaturas do quadro. O quadro só traz a referência (UUID e
 * revisão); o conteúdo é pedido quando o elemento aparece e de novo quando a revisão muda.
 */
public final class ClientDocuments {
    private static final Map<UUID, DocumentView> CACHE = new HashMap<>();
    private static final Map<UUID, Integer> REQUESTED = new HashMap<>();

    private ClientDocuments() {
    }

    /** Quando a miniatura foi pedida: sem resposta em alguns segundos, pede de novo (a resposta pode ter se perdido). */
    private static final java.util.Map<UUID, Long> ASKED_AT = new java.util.HashMap<>();
    private static final long RETRY_MS = 5000;

    public static DocumentView preview(UUID docId, int revision, DocContext ctx) {
        DocumentView v = CACHE.get(docId);
        if (v != null && v.revision() >= revision) return v;
        long now = net.minecraft.Util.getMillis();
        boolean stale = now - ASKED_AT.getOrDefault(docId, 0L) > RETRY_MS && !net.minecraft.client.Minecraft.getInstance().isPaused();
        if (REQUESTED.getOrDefault(docId, -1) < revision || stale) {
            REQUESTED.put(docId, revision);
            ASKED_AT.put(docId, now);
            NetworkHandler.sendToServer(new C2SOpenDocument(ctx, true));
        }
        return v;
    }

    public static void put(DocumentView v) {
        DocumentView old = CACHE.get(v.id());
        if (!v.isRevision() && (old == null || old.revision() <= v.revision())) CACHE.put(v.id(), v);
    }

    public static void clear() {
        CACHE.clear();
        REQUESTED.clear();
        ASKED_AT.clear();
    }
}
