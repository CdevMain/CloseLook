package br.com.closelook.client.board;

import br.com.closelook.config.CloseLookConfig;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Estado de visualização do quadro por investigação, mantido no cliente durante a sessão:
 * zoom, posição do canvas, seleção, grupos recolhidos e busca. Sobrevive a abrir outras telas
 * (detalhes, participantes, editores) e voltar ao quadro.
 */
public final class BoardViewState {
    public static final float MIN_ZOOM = 0.25f;
    public static final float MAX_ZOOM = 3f;
    private static final Map<UUID, BoardViewState> STATES = new HashMap<>();

    public float zoom;
    public float panX;
    public float panY;
    public boolean initialized;
    public UUID selected;
    public UUID selectedRelation;
    public final Set<UUID> collapsed = new HashSet<>();
    /** Seleção múltipla (Ctrl + clique): os elementos se movem juntos. */
    public final Set<UUID> multi = new java.util.LinkedHashSet<>();
    public String search = "";

    private BoardViewState() {
        zoom = CloseLookConfig.CLIENT.defaultZoom.get().floatValue();
    }

    public static BoardViewState of(UUID investigation) {
        return STATES.computeIfAbsent(investigation, k -> new BoardViewState());
    }

    /** Ao sair do mundo/servidor o estado é descartado. */
    public static void clearAll() {
        STATES.clear();
    }
}
