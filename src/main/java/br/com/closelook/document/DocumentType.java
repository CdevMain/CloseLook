package br.com.closelook.document;

import br.com.closelook.investigation.ElementType;

/**
 * Tipos de documento do Document Engine. Cada tipo tem papel próprio (textura em
 * textures/document/paper), dimensão de página e limite de páginas.
 */
public enum DocumentType {
    PRINTED_PAGE(ElementType.PAGE, 192, 256, DocumentRules.MAX_PAGES, false),
    HANDWRITTEN_PAGE(ElementType.PAGE, 192, 256, DocumentRules.MAX_PAGES, true),
    SMALL_NOTE(ElementType.DOCUMENT, 192, 256, 1, true),
    TORN_PAGE(ElementType.PAGE, 192, 256, 1, true),
    PHOTO(ElementType.PHOTO, 176, 200, 1, false),
    BOOK(ElementType.BOOK, 192, 256, DocumentRules.MAX_BOOK_PAGES, false),
    CUSTOM(ElementType.DOCUMENT, 192, 256, DocumentRules.MAX_PAGES, false),
    /** Transcrição: papel branco com linhas azuis, escrita à mão (ex.: transcrever uma fita cassete). */
    TRANSCRIPTION(ElementType.PAGE, 192, 256, DocumentRules.MAX_PAGES, true),
    /** Laudo do analisador de laboratório: papel timbrado próprio; só o laboratório (ou a administração) cria. */
    LAB_REPORT(ElementType.DOCUMENT, 192, 256, 1, false),
    /** Folha arrancada (ou cortada) de um livro importado: guarda a página como ela estava no livro. */
    BOOK_PAGE(ElementType.PAGE, 192, 256, 1, false);

    private final ElementType elementType;
    private final int pageWidth, pageHeight, maxPages;
    private final boolean handwritten;

    DocumentType(ElementType elementType, int pageWidth, int pageHeight, int maxPages, boolean handwritten) {
        this.elementType = elementType;
        this.pageWidth = pageWidth;
        this.pageHeight = pageHeight;
        this.maxPages = maxPages;
        this.handwritten = handwritten;
    }

    /** Tipo de elemento usado quando o documento é anexado ao quadro. */
    public ElementType elementType() { return elementType; }
    public int pageWidth() { return pageWidth; }
    public int pageHeight() { return pageHeight; }
    public int maxPages() { return maxPages; }
    /** Texto novo nasce com aparência manuscrita. */
    public boolean handwritten() { return handwritten; }
    public boolean isNotes() { return this == SMALL_NOTE; }
    /** Aparece na lista de papéis que um jogador cria (o laudo só sai do analisador; a folha, de um livro). */
    public boolean creatable() { return this != LAB_REPORT && this != BOOK_PAGE; }

    public String key() {
        return name().toLowerCase();
    }

    public String translationKey() {
        return "closelook.document.type." + key();
    }

    public static DocumentType byName(String name) {
        try {
            return valueOf(name);
        } catch (IllegalArgumentException | NullPointerException e) {
            return PRINTED_PAGE;
        }
    }
}
