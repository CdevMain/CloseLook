package br.com.bobeffects.client;

import br.com.bobeffects.BobEffects;
import br.com.bobeffects.Symptom;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Bêbado não anda reto: ao andar, os passos puxam para um lado e para o outro. Parado, fica onde está. */
@Mod.EventBusSubscriber(modid = BobEffects.MODID, value = Dist.CLIENT)
public final class Stagger {
    private Stagger() {
    }

    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent e) {
        float drunk = Symptom.DRUNK.felt(e.getEntity());
        var in = e.getInput();
        if (drunk <= 0 || in.forwardImpulse == 0 && in.leftImpulse == 0) return;
        float t = e.getEntity().tickCount;
        in.leftImpulse = Mth.clamp(in.leftImpulse + drunk * 0.55f * (Mth.sin(t * 0.07f) + 0.5f * Mth.sin(t * 0.19f)), -1, 1);
    }
}
