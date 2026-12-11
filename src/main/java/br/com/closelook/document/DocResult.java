package br.com.closelook.document;

import br.com.closelook.board.BoardStatus;

/** Resultado de uma operação do Document Engine: o status e o documento resultante. */
public record DocResult(BoardStatus status, Document document) {
    public static DocResult fail(BoardStatus status) {
        return new DocResult(status, null);
    }

    public static DocResult ok(Document document) {
        return new DocResult(BoardStatus.OK, document);
    }

    public boolean ok() {
        return status.ok();
    }
}
