package br.com.closelook.block;

import net.minecraft.util.StringRepresentable;

/** Metades da mesa de investigação 2x1. MAIN guarda o block entity e define o drop. */
public enum DeskPart implements StringRepresentable {
    MAIN, SIDE;

    @Override
    public String getSerializedName() {
        return name().toLowerCase();
    }
}
