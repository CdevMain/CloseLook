package br.com.closelook;

import br.com.closelook.config.CloseLookConfig;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.registry.ModBlockEntities;
import br.com.closelook.registry.ModBlocks;
import br.com.closelook.registry.ModCreativeTabs;
import br.com.closelook.registry.ModItems;
import br.com.closelook.registry.ModRecipes;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Ponto de entrada do Close Look.
 * <p>
 * Os sistemas de servidor (investigações, permissões, persistência) ficam em {@code core},
 * {@code investigation} e {@code sharing}; o cliente fica isolado em {@code client} e só é
 * alcançado via handlers de pacote protegidos por {@code DistExecutor}.
 */
@Mod(CloseLook.MODID)
public final class CloseLook {

    public static final String MODID = "closelook";
    public static final Logger LOGGER = LogUtils.getLogger();

    public CloseLook() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();

        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modBus);
        br.com.closelook.lab.Lab.register(modBus);
        br.com.closelook.carry.Carry.register(modBus);
        br.com.closelook.money.Cash.register(modBus);
        br.com.closelook.gametest.JackStandIn.register(modBus);
        br.com.closelook.registry.ModEntities.ENTITY_TYPES.register(modBus);
        ModCreativeTabs.TABS.register(modBus);
        ModRecipes.SERIALIZERS.register(modBus);
        br.com.closelook.registry.ModSounds.SOUNDS.register(modBus);
        br.com.closelook.registry.ModMenus.MENUS.register(modBus);
        br.com.closelook.registry.ModParticles.PARTICLES.register(modBus);
        modBus.addListener((net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent e) ->
                e.enqueueWork(br.com.closelook.compat.CompatRegistry::loadOptional));

        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, CloseLookConfig.SERVER_SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, CloseLookConfig.CLIENT_SPEC);

        NetworkHandler.register();
        LOGGER.info("Close Look inicializado");
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
}
