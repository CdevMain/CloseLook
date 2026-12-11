package br.com.closelook.world;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/** Entidade que expõe papéis no mundo (documento na parede ou pilha de documentos). */
public interface PaperHolder {
    List<PaperSheet> sheets();

    @Nullable
    default PaperSheet sheet(UUID document) {
        for (PaperSheet s : sheets()) if (s.document().equals(document)) return s;
        return null;
    }

    /** Troca o papel (cache atualizado) mantendo a posição na pilha. */
    void replace(PaperSheet sheet);

    /** Retira o papel; a entidade some quando fica vazia. */
    @Nullable
    PaperSheet remove(UUID document);
}
