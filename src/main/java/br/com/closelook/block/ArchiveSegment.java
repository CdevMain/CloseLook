package br.com.closelook.block;

import net.minecraft.util.StringRepresentable;

/** Posição de um bloco de Arquivo na pilha (só muda o modelo: tampo em cima, rodapé embaixo). */
public enum ArchiveSegment implements StringRepresentable {
    SINGLE, BOTTOM, MIDDLE, TOP;

    public static ArchiveSegment of(boolean below, boolean above) {
        return below ? (above ? MIDDLE : TOP) : (above ? BOTTOM : SINGLE);
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase();
    }
}
