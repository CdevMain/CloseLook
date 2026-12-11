package br.com.closelook.compat;

import br.com.closelook.CloseLook;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.awt.image.BufferedImage;
import java.util.UUID;

/**
 * Mod "Camera" (henkelmax): o item {@code camera:image} guarda só o UUID da foto
 * ({@code image.image_id_most/least}); a imagem fica no mundo e é lida pelo próprio mod
 * ({@code ImageTools.loadImage(ServerPlayer, UUID)}, por reflexão).
 */
public final class CameraModPhotoAdapter implements CameraAdapter {
    private static final ResourceLocation ITEM = new ResourceLocation("camera", "image");

    @Override
    public String id() {
        return "camera:image";
    }

    @Override
    public CompatLevel level() {
        return CompatLevel.NATIVE;
    }

    @Override
    public boolean matches(ItemStack stack) {
        return ITEM.equals(ForgeRegistries.ITEMS.getKey(stack.getItem())) && imageId(stack) != null;
    }

    @Nullable
    static UUID imageId(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains("image", Tag.TAG_COMPOUND)) return null;
        CompoundTag img = tag.getCompound("image");
        if (!img.contains("image_id_most") || !img.contains("image_id_least")) return null;
        return new UUID(img.getLong("image_id_most"), img.getLong("image_id_least"));
    }

    @Override
    public byte[] png(ItemStack stack) {
        return null;
    }

    @Override
    public byte[] png(ItemStack stack, @Nullable ServerPlayer player) {
        UUID id = imageId(stack);
        if (id == null || player == null) return null;
        try {
            Class<?> tools = Class.forName("de.maxhenkel.camera.ImageTools");
            Object img = tools.getMethod("loadImage", ServerPlayer.class, UUID.class).invoke(null, player, id);
            return PhotoImages.toPng(img instanceof BufferedImage b ? b : null);
        } catch (ReflectiveOperationException | LinkageError | java.io.IOException e) {
            CloseLook.LOGGER.warn("Close Look: não foi possível ler a foto {} do mod Camera", id, e);
            return null;
        }
    }
}
