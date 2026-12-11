package br.com.closelook.compat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Onde um jogador pode carregar itens além do inventário comum (Curios, mochilas, caixas). Usado pelo
 * rastreamento de lore para "ver" objetos onde quer que estejam.
 */
public interface InventoryAdapter {
    String id();

    CompatLevel level();

    /**
     * Visita as pilhas. {@code live} diz se a pilha é a original (pode receber a etiqueta de contorno) ou uma
     * leitura de conteúdo guardado (só observação).
     */
    void forEach(ServerPlayer player, StackVisitor visitor);

    @FunctionalInterface
    interface StackVisitor {
        void visit(ItemStack stack, boolean live);
    }
}
