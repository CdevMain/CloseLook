package br.com.closelook.sharing;

/**
 * Permissões individuais de uma investigação. Permissões {@code ownerOnly} nunca podem ser
 * concedidas a participantes: pertencem exclusivamente ao proprietário (e à administração do servidor).
 */
public enum InvestigationPermission {
    VIEW(false),
    ADD_ELEMENTS(false),
    EDIT_ELEMENTS(false),
    MOVE_ELEMENTS(false),
    CREATE_NOTES(false),
    CREATE_RELATIONS(false),
    ATTACH_DOCUMENTS(false),
    MANAGE_DOCUMENTS(false),
    MANAGE_MEMBERS(false),
    INVITE(false),
    EDIT_SETTINGS(true),
    CHANGE_PERMISSIONS(true),
    DELETE_ARCHIVE(true),
    TRANSFER_OWNERSHIP(true);

    private final boolean ownerOnly;

    InvestigationPermission(boolean ownerOnly) {
        this.ownerOnly = ownerOnly;
    }

    public boolean isOwnerOnly() {
        return ownerOnly;
    }

    public String translationKey() {
        return "closelook.permission." + name().toLowerCase();
    }

    public static InvestigationPermission byName(String name) {
        try {
            return valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
