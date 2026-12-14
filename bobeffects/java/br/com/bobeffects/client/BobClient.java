package br.com.bobeffects.client;

import br.com.bobeffects.BobEffects;
import br.com.bobeffects.CigaretteItem;
import br.com.bobeffects.GlassesItem;
import br.com.bobeffects.RollingPaperItem;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = BobEffects.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class BobClient {
    private BobClient() {
    }

    @SubscribeEvent
    public static void onSetup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> {
            ItemProperties.register(BobEffects.GLASSES.get(), BobEffects.id("strap"), (s, level, who, seed) -> GlassesItem.hasStrap(s) ? 1 : 0);
            ItemProperties.register(BobEffects.CIGARETTE.get(), BobEffects.id("lit"), (s, level, who, seed) -> CigaretteItem.puffs(s) > 0 ? 1 : 0);
            ItemProperties.register(BobEffects.ROLLING_PAPER.get(), BobEffects.id("roll"), (s, level, who, seed) -> RollingPaperItem.stage(s, who) / (float) RollingPaperItem.STAGES);
        });
    }

    /** Modelos deitados do cigarro, que o Close Look desenha na mesa e no cinzeiro. */
    @SubscribeEvent
    public static void onModels(net.minecraftforge.client.event.ModelEvent.RegisterAdditional e) {
        for (String m : new String[]{"cigarette_lying", "cigarette_lit_lying", "cigarette_butt_lying"}) e.register(BobEffects.id("block/" + m));
    }

    @SubscribeEvent
    public static void onColors(RegisterColorHandlersEvent.Item e) {
        e.register((s, layer) -> layer == 0 ? ((GlassesItem) s.getItem()).getColor(s) : -1, BobEffects.GLASSES.get());
    }

    @SubscribeEvent
    public static void onReload(RegisterClientReloadListenersEvent e) {
        e.registerReloadListener((ResourceManagerReloadListener) rm -> Vision.reload());
    }
}
