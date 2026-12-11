package br.com.closelook.compat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Itens equipados em slots do Curios. Só existe implementação quando o Curios está instalado. */
public interface CuriosAdapter {
    /** Pilhas originais dos slots equipados (lista vazia se o jogador não tiver inventário Curios). */
    List<ItemStack> equipped(LivingEntity entity);
}
