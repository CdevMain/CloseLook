package br.com.closelook.document;

/**
 * Acesso resolvido no servidor a um documento: leitura e edição. Ver
 * {@link br.com.closelook.core.DocumentAccess} para as regras.
 */
public record DocAccess(Document document, boolean read, boolean edit) {
    public static final DocAccess NONE = new DocAccess(null, false, false);
}
