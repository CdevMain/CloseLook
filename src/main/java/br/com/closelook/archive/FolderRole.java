package br.com.closelook.archive;

/** Acesso de um participante a uma pasta compartilhada: consultar ou também organizar. */
public enum FolderRole {
    READ, EDIT;

    public String translationKey() {
        return "closelook.folder.role." + name().toLowerCase();
    }

    public static FolderRole byName(String n) {
        try {
            return valueOf(n);
        } catch (IllegalArgumentException | NullPointerException e) {
            return READ;
        }
    }
}
