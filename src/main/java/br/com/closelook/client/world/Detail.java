package br.com.closelook.client.world;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Quanto detalhe vale a pena desenhar, pela distância até a câmera (a luneta e o zoom aproximam). */
public final class Detail {
    private Detail() {
    }

    public static boolean within(Vec3 at, double blocks) {
        // na região pronta o detalhe não custa nada por quadro
        if (StaticMeshes.baking()) return true;
        Minecraft mc = Minecraft.getInstance();
        double r = blocks;
        if (mc.player != null && mc.player.isScoping()) r *= 4;
        return mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(at) <= r * r;
    }

    public static boolean within(BlockPos at, double blocks) {
        return within(Vec3.atCenterOf(at), blocks);
    }
}
