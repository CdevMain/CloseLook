package br.com.closelook.board;

/** Resultado de uma operação no quadro; cada valor tem mensagem traduzida. */
public enum BoardStatus {
    OK, NOT_FOUND, NO_PERMISSION, LIMIT_REACHED, INVALID, CONFLICT, ALREADY_DONE;

    public boolean ok() {
        return this == OK;
    }

    public String translationKey() {
        return "closelook.board.status." + name().toLowerCase();
    }
}
