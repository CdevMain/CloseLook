package br.com.closelook.block;

import java.util.List;

/**
 * Formatos de quadro. Para 2 linhas usa-se BOTTOM/TOP; para 3 linhas BOTTOM/MIDDLE/TOP.
 * A linha lógica do enum {@link BoardPart} é convertida para a altura real em {@link #heightOf}.
 */
public enum BoardSize {
    TWO_BY_TWO(2, 2, List.of(BoardPart.BOTTOM_LEFT, BoardPart.BOTTOM_RIGHT, BoardPart.TOP_LEFT, BoardPart.TOP_RIGHT)),
    TWO_BY_THREE(2, 3, List.of(BoardPart.BOTTOM_LEFT, BoardPart.BOTTOM_RIGHT, BoardPart.MIDDLE_LEFT, BoardPart.MIDDLE_RIGHT,
            BoardPart.TOP_LEFT, BoardPart.TOP_RIGHT)),
    /** 1 de altura, 2 de largura. */
    ONE_BY_TWO(2, 1, List.of(BoardPart.BOTTOM_LEFT, BoardPart.BOTTOM_RIGHT)),
    /** 2 de altura, 4 de largura. */
    TWO_BY_FOUR(4, 2, List.of(BoardPart.BOTTOM_LEFT, BoardPart.BOTTOM_RIGHT, BoardPart.BOTTOM_3, BoardPart.BOTTOM_4,
            BoardPart.TOP_LEFT, BoardPart.TOP_RIGHT, BoardPart.TOP_3, BoardPart.TOP_4));

    public final int width;
    public final int height;
    public final List<BoardPart> parts;

    BoardSize(int width, int height, List<BoardPart> parts) {
        this.width = width;
        this.height = height;
        this.parts = parts;
    }

    /** Altura (em blocos, a partir da origem) de uma parte neste formato. */
    public int heightOf(BoardPart part) {
        if (height == 1) return 0;
        if (height == 2) return part.row == 0 ? 0 : 1;
        return part.row;
    }

    public BoardPart origin() {
        return BoardPart.BOTTOM_LEFT;
    }
}
