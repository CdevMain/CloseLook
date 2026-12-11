package br.com.closelook.document;

/**
 * Origem do documento: original, cópia intacta ou cópia que já foi alterada depois de copiada.
 * Revisões são os estados anteriores guardados de cada documento ({@link DocumentRevision}).
 */
public enum DocumentState {
    ORIGINAL, COPY, ALTERED_COPY;

    public String translationKey() {
        return "closelook.document.state." + name().toLowerCase();
    }
}
