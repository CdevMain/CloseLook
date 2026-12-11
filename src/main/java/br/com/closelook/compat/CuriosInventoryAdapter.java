package br.com.closelook.compat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Slots do Curios como parte do que o jogador carrega (pilhas originais). */
public final class CuriosInventoryAdapter implements InventoryAdapter {
    private final CuriosAdapter curios;

    public CuriosInventoryAdapter(CuriosAdapter curios) {
        this.curios = curios;
    }

    @Override
    public String id() {
        return "curios:equipped";
    }

    @Override
    public CompatLevel level() {
        return CompatLevel.NATIVE;
    }

    @Override
    public void forEach(ServerPlayer player, StackVisitor visitor) {
        for (ItemStack s : curios.equipped(player)) {
            if (s.isEmpty()) continue;
            visitor.visit(s, true);
            VanillaInventoryAdapter.boxContents(s, visitor);
        }
    }
}
