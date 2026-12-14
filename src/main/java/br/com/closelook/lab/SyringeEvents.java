package br.com.closelook.lab;

import br.com.closelook.CloseLook;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Com a seringa na mão, clicar em alguém é sempre usar a seringa (e não, por exemplo, abrir a troca de um aldeão). */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SyringeEvents {
    private SyringeEvents() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntity(PlayerInteractEvent.EntityInteract e) {
        if (!(e.getItemStack().getItem() instanceof SyringeItem s) || !(e.getTarget() instanceof LivingEntity who) || e.getEntity().isSpectator()) return;
        InteractionResult r = s.interactLivingEntity(e.getItemStack(), e.getEntity(), who, e.getHand());
        if (!r.consumesAction()) return;
        e.setCanceled(true);
        e.setCancellationResult(r);
    }
}
