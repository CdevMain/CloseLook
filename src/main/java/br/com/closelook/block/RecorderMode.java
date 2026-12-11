package br.com.closelook.block;

import net.minecraft.util.StringRepresentable;

public enum RecorderMode implements StringRepresentable {
    IDLE, RECORDING, PLAYING;

    @Override
    public String getSerializedName() {
        return name().toLowerCase();
    }
}
