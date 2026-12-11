package br.com.closelook.block;

import net.minecraft.util.StringRepresentable;

/**
 * Partes de um quadro investigativo. {@code col} cresce para a direita de quem olha o quadro,
 * {@code row} cresce para cima. BOTTOM_LEFT é a origem (block entity e drop).
 * As linhas MIDDLE existem para a variante 2x3; as colunas 3 e 4, para o quadro 2x4.
 */
public enum BoardPart implements StringRepresentable {
    BOTTOM_LEFT(0, 0), BOTTOM_RIGHT(1, 0),
    MIDDLE_LEFT(0, 1), MIDDLE_RIGHT(1, 1),
    TOP_LEFT(0, 2), TOP_RIGHT(1, 2),
    // Colunas extras do quadro 2x4 (4 de largura, 2 de altura).
    BOTTOM_3(2, 0), BOTTOM_4(3, 0),
    TOP_3(2, 2), TOP_4(3, 2);

    public final int col;
    public final int row;

    BoardPart(int col, int row) {
        this.col = col;
        this.row = row;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase();
    }
}
