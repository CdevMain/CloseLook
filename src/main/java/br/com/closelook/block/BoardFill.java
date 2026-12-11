package br.com.closelook.block;

import net.minecraft.util.StringRepresentable;

/** Aparência do quadro conforme a quantidade real de elementos da investigação vinculada. */
public enum BoardFill implements StringRepresentable {
    EMPTY, PARTIAL, FULL;

    public static final int FULL_THRESHOLD = 8;

    public static BoardFill of(int elementCount) {
        if (elementCount <= 0) return EMPTY;
        return elementCount < FULL_THRESHOLD ? PARTIAL : FULL;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase();
    }
}
