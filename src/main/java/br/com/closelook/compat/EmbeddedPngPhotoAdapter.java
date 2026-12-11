package br.com.closelook.compat;

import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * Leitura genérica de fotografias: procura no NBT do item (até 4 níveis) uma imagem PNG gravada
 * como vetor de bytes, formato usado por vários mods de câmera que guardam a foto no próprio item.
 * Mods que guardam a imagem só em arquivos do servidor precisam de um adaptador nativo.
 */
public final class EmbeddedPngPhotoAdapter implements CameraAdapter {
    private static final byte[] MAGIC = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
    private static final int MAX_DEPTH = 4;

    @Override
    public String id() {
        return "closelook:embedded_png";
    }

    @Override
    public CompatLevel level() {
        return CompatLevel.GENERIC;
    }

    @Override
    public boolean matches(ItemStack stack) {
        return stack.getTag() != null && find(stack.getTag(), 0) != null;
    }

    @Override
    public byte[] png(ItemStack stack) {
        return stack.getTag() == null ? null : find(stack.getTag(), 0);
    }

    private static byte[] find(Tag tag, int depth) {
        if (depth > MAX_DEPTH) return null;
        if (tag instanceof ByteArrayTag b) return isPng(b.getAsByteArray()) ? b.getAsByteArray() : null;
        if (tag instanceof CompoundTag c) {
            for (String key : c.getAllKeys()) {
                byte[] found = find(c.get(key), depth + 1);
                if (found != null) return found;
            }
        } else if (tag instanceof ListTag l) {
            for (Tag t : l) {
                byte[] found = find(t, depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    static boolean isPng(byte[] data) {
        if (data.length < MAGIC.length) return false;
        for (int i = 0; i < MAGIC.length; i++) if (data[i] != MAGIC[i]) return false;
        return true;
    }
}
