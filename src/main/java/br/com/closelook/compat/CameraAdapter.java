package br.com.closelook.compat;

import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * CameraAdapter: reconhece fotografias de mods de câmera. {@link #png} roda só no servidor e devolve os bytes da
 * imagem (que ainda passam pela validação do {@code ImageStore}).
 */
public interface CameraAdapter {
    String id();

    CompatLevel level();

    boolean matches(ItemStack stack);

    @Nullable
    byte[] png(ItemStack stack);

    /**
     * Versão com o jogador do servidor, para mods que guardam a imagem em arquivo no mundo e só deixam o
     * identificador no item. O padrão ignora o jogador.
     */
    @Nullable
    default byte[] png(ItemStack stack, @Nullable net.minecraft.server.level.ServerPlayer player) {
        return png(stack);
    }
}
