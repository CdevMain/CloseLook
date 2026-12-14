package br.com.closelook.world;

import net.minecraft.world.entity.Entity;

/**
 * Modo de interação de quem joga: desligado (o padrão), a mira atravessa os objetos postos no chão e na mesa, que assim
 * não ganham contorno nem são mexidos sem querer. Ler continua valendo sempre: papéis na parede e no chão, molduras de
 * parede e livros. Só existe no cliente de cada um; o servidor não sabe nem precisa saber.
 */
public final class InteractionMode {
    /** Mudado só pela tecla, no cliente. */
    public static volatile boolean on;

    private InteractionMode() {
    }

    /** O objeto pode ser mirado agora? No servidor, sempre. */
    public static boolean allows(Entity object, boolean readable) {
        return readable || on || !object.level().isClientSide;
    }
}
