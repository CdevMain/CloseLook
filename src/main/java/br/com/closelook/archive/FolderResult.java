package br.com.closelook.archive;

import br.com.closelook.board.BoardStatus;

/** Resultado de uma operação sobre pasta; {@code entry} é a entrada afetada (quando houver). */
public record FolderResult(BoardStatus status, ArchiveFolder folder, FolderEntry entry) {
    public static FolderResult ok(ArchiveFolder f, FolderEntry e) {
        return new FolderResult(BoardStatus.OK, f, e);
    }

    public static FolderResult fail(BoardStatus s) {
        return new FolderResult(s, null, null);
    }

    public boolean ok() {
        return status.ok();
    }
}
