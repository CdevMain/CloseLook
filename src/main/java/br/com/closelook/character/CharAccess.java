package br.com.closelook.character;

/** Acesso resolvido no servidor a uma ficha. {@code boardManage}: MANAGE_DOCUMENTS no quadro do contexto. */
public record CharAccess(CharacterSheet sheet, boolean read, boolean edit) {
    public static final CharAccess NONE = new CharAccess(null, false, false);
}
