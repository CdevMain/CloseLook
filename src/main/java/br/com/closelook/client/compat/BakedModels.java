package br.com.closelook.client.compat;

import br.com.closelook.CloseLook;
import br.com.closelook.compat.CompatLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;

/** Classifica um modelo: do Minecraft/Close Look é nativo, de outro mod é genérico, ausente é não suportado. */
final class BakedModels {
    private BakedModels() {
    }

    static CompatLevel level(BakedModel model, ResourceLocation key) {
        if (model == null || model == Minecraft.getInstance().getModelManager().getMissingModel()) return CompatLevel.UNSUPPORTED;
        String ns = key.getNamespace();
        return ns.equals("minecraft") || ns.equals(CloseLook.MODID) ? CompatLevel.NATIVE : CompatLevel.GENERIC;
    }
}
