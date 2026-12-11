package br.com.closelook.investigation;

/** Tipos de elementos que podem ser inseridos no quadro investigativo. */
public enum ElementType {
    BOOK, PHOTO, NOTE, PAGE, DOCUMENT, CHARACTER, ITEM, BLOCK;

    public String translationKey() {
        return "closelook.element." + name().toLowerCase();
    }

    public static ElementType byName(String name) {
        try {
            return valueOf(name);
        } catch (IllegalArgumentException e) {
            return NOTE;
        }
    }
}
