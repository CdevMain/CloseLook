package br.com.closelook.character;

import br.com.closelook.board.BoardStatus;

/** Resultado de uma operação sobre uma ficha. */
public record CharResult(BoardStatus status, CharacterSheet sheet) {
    public static CharResult ok(CharacterSheet c) {
        return new CharResult(BoardStatus.OK, c);
    }

    public static CharResult fail(BoardStatus s) {
        return new CharResult(s, null);
    }

    public boolean ok() {
        return status.ok();
    }
}
