package br.com.closelook.sharing;

/** Resultado de uma operação de compartilhamento; cada valor tem uma mensagem traduzida. */
public enum SharingResult {
    OK,
    NOT_FOUND,
    DISABLED,
    NO_PERMISSION,
    SELF,
    IS_OWNER,
    ALREADY_MEMBER,
    ALREADY_INVITED,
    NOT_MEMBER,
    NOT_INVITEE,
    MEMBER_LIMIT,
    ROLE_NOT_ALLOWED,
    PERMISSION_NOT_ALLOWED,
    CONFIRMATION_MISMATCH,
    TARGET_LIMIT_REACHED;

    public boolean ok() {
        return this == OK;
    }

    public String translationKey() {
        return "closelook.sharing." + name().toLowerCase();
    }
}
