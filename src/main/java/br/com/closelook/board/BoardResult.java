package br.com.closelook.board;

/** Status de uma operação no quadro e as mudanças que ela produziu (vazio se falhou). */
public record BoardResult(BoardStatus status, BoardDelta delta) {
    public static BoardResult fail(BoardStatus status) {
        return new BoardResult(status, new BoardDelta());
    }

    public static BoardResult ok(BoardDelta delta) {
        return new BoardResult(BoardStatus.OK, delta);
    }
}
