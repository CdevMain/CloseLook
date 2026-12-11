package br.com.closelook.compat;

import br.com.closelook.CloseLook;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Mod "Camerapture": o item {@code camerapture:picture} guarda o UUID ({@code uuid}); a imagem fica em
 * {@code <mundo>/camerapture/<uuid>.webp} e é decodificada pelo próprio mod
 * ({@code ImageUtil.decodeImageFromWebP}, por reflexão).
 */
public final class CameraptureModPhotoAdapter implements CameraAdapter {
    private static final ResourceLocation ITEM = new ResourceLocation("camerapture", "picture");

    @Override
    public String id() {
        return "camerapture:picture";
    }

    @Override
    public CompatLevel level() {
        return CompatLevel.NATIVE;
    }

    @Override
    public boolean matches(ItemStack stack) {
        return ITEM.equals(ForgeRegistries.ITEMS.getKey(stack.getItem())) && pictureId(stack) != null;
    }

    @Nullable
    static UUID pictureId(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.hasUUID("uuid") ? tag.getUUID("uuid") : null;
    }

    @Override
    public byte[] png(ItemStack stack) {
        return null;
    }

    @Override
    public byte[] png(ItemStack stack, @Nullable ServerPlayer player) {
        UUID id = pictureId(stack);
        if (id == null || player == null) return null;
        Path file = player.server.getWorldPath(LevelResource.ROOT).resolve("camerapture").resolve(id + ".webp");
        try {
            if (!Files.isRegularFile(file)) return null;
            byte[] webp = Files.readAllBytes(file);
            Class<?> util = Class.forName("me.chrr.camerapture.util.ImageUtil");
            Object img = util.getMethod("decodeImageFromWebP", byte[].class).invoke(null, (Object) webp);
            return PhotoImages.toPng(img instanceof BufferedImage b ? b : null);
        } catch (ReflectiveOperationException | LinkageError | java.io.IOException e) {
            CloseLook.LOGGER.warn("Close Look: não foi possível ler a foto {} do Camerapture", id, e);
            return null;
        }
    }
}
