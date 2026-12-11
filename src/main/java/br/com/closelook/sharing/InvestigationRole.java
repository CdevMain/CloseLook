package br.com.closelook.sharing;

import java.util.EnumSet;
import java.util.Set;

import static br.com.closelook.sharing.InvestigationPermission.*;

/**
 * Papéis de uma investigação e suas permissões padrão. O proprietário não é um papel de
 * participante: é a identidade {@code owner} da investigação, com controle total.
 * Administradores só gerenciam participantes e convidam quando essas permissões forem concedidas.
 */
public enum InvestigationRole {
    ADMIN(EnumSet.of(VIEW, ADD_ELEMENTS, EDIT_ELEMENTS, MOVE_ELEMENTS, CREATE_NOTES, CREATE_RELATIONS,
            ATTACH_DOCUMENTS, MANAGE_DOCUMENTS)),
    EDITOR(EnumSet.of(VIEW, ADD_ELEMENTS, EDIT_ELEMENTS, MOVE_ELEMENTS, CREATE_NOTES, CREATE_RELATIONS,
            ATTACH_DOCUMENTS)),
    READER(EnumSet.of(VIEW));

    private final Set<InvestigationPermission> defaults;

    InvestigationRole(EnumSet<InvestigationPermission> defaults) {
        this.defaults = java.util.Collections.unmodifiableSet(defaults);
    }

    public Set<InvestigationPermission> defaults() {
        return defaults;
    }

    public String translationKey() {
        return "closelook.role." + name().toLowerCase();
    }

    public static InvestigationRole byName(String name) {
        try {
            return valueOf(name);
        } catch (IllegalArgumentException e) {
            return READER;
        }
    }
}
