package br.com.closelook.client;

import br.com.closelook.CloseLook;
import br.com.closelook.document.DocumentType;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.registry.ModItems;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Configuração do cliente: o modelo do item documento varia conforme o tipo (predicado closelook:doc_type). */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ClientModEvents {
    private ClientModEvents() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemProperties.register(ModItems.DOCUMENT.get(), CloseLook.id("doc_type"),
                    (stack, level, entity, seed) -> {
                        DocumentType type = DocumentItem.cachedType(stack);
                        return type == null ? 0f : (type.ordinal() + 1) / 10f;
                    });
            // Carta: estilo (liso, coração, foguinho), lacre (nenhum, lacrada, rompida) e carimbo escolhem o modelo.
            ItemProperties.register(ModItems.LETTER.get(), CloseLook.id("letter"), (stack, level, entity, seed) -> {
                int st = br.com.closelook.item.LetterItem.style(stack).ordinal();
                int se = br.com.closelook.item.LetterItem.seal(stack).ordinal();
                int sp = br.com.closelook.item.LetterItem.stamp(stack) != null ? 1 : 0;
                return (st * 6 + se * 2 + sp + 1) / 32f;
            });
            net.minecraft.client.gui.screens.MenuScreens.register(br.com.closelook.registry.ModMenus.RECORDER.get(),
                    br.com.closelook.client.audio.RecorderScreen::new);
            net.minecraft.client.gui.screens.MenuScreens.register(br.com.closelook.registry.ModMenus.TAPE_DECK.get(),
                    br.com.closelook.client.audio.TapeDeckScreen::new);
            for (var vessel : java.util.List.of(ModItems.TEST_TUBE.get(), ModItems.SEASONING_VIAL.get()))
                ItemProperties.register(vessel, CloseLook.id("liquid"), (stack, level, entity, seed) ->
                        br.com.closelook.world.Drink.filled(stack) ? 1f : 0f);
            for (var cup : ModItems.DRINKWARE.values())
                ItemProperties.register(cup.get(), CloseLook.id("liquid"), (stack, level, entity, seed) ->
                        br.com.closelook.world.Drink.filled(stack) ? 1f : br.com.closelook.world.Drink.dirty(stack) ? 0.5f : 0f);
            for (var t : ModItems.TABLEWARE.values())
                ItemProperties.register(t.get(), CloseLook.id("liquid"), (stack, level, entity, seed) ->
                        br.com.closelook.world.Drink.filled(stack) || br.com.closelook.item.TablewareItem.servings(stack) > 0
                                || !br.com.closelook.item.TablewareItem.flower(stack).isEmpty()
                                || br.com.closelook.item.TablewareItem.count(stack, br.com.closelook.item.TablewareItem.CIGARS) > 0
                                || br.com.closelook.item.TablewareItem.count(stack, br.com.closelook.item.TablewareItem.BUTTS) > 0 ? 1f
                                : br.com.closelook.world.Drink.dirty(stack) ? 0.5f : 0f);
            for (var b : ModItems.LIQUOR.values())
                ItemProperties.register(b.get(), CloseLook.id("empty"), (stack, level, entity, seed) ->
                        br.com.closelook.item.LiquorItem.doses(stack) > 0 ? 0f : 1f);
            ItemProperties.register(ModItems.CIGAR.get(), CloseLook.id("lit"), (stack, level, entity, seed) ->
                    br.com.closelook.item.CigarItem.lit(stack) ? 1f : 0f);
            ItemProperties.register(ModItems.CHARACTER_SHEET.get(), CloseLook.id("filled"),
                    (stack, level, entity, seed) -> br.com.closelook.item.CharacterSheetItem.isBlank(stack) ? 0f : 1f);
            ItemProperties.register(ModItems.ARCHIVE_FOLDER.get(), CloseLook.id("filled"),
                    (stack, level, entity, seed) -> br.com.closelook.item.ArchiveFolderItem.isBlank(stack) ? 0f : 1f);
        });
    }

    @SubscribeEvent
    public static void onRegisterRenderers(net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(br.com.closelook.registry.ModEntities.WALL_DOCUMENT.get(), br.com.closelook.client.world.WallDocumentRenderer::new);
        event.registerEntityRenderer(br.com.closelook.registry.ModEntities.DOCUMENT_PILE.get(), br.com.closelook.client.world.DocumentPileRenderer::new);
        event.registerEntityRenderer(br.com.closelook.registry.ModEntities.PLACED_CASSETTE.get(), br.com.closelook.client.world.PlacedCassetteRenderer::new);
        event.registerEntityRenderer(br.com.closelook.registry.ModEntities.PHOTO_FRAME.get(), br.com.closelook.client.world.PhotoFrameRenderer::new);
        event.registerEntityRenderer(br.com.closelook.registry.ModEntities.CHAIR_SEAT.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerBlockEntityRenderer(br.com.closelook.registry.ModBlockEntities.LAB_ANALYZER.get(), br.com.closelook.client.world.LabAnalyzerRenderer::new);
        event.registerBlockEntityRenderer(br.com.closelook.registry.ModBlockEntities.SWIVEL_CHAIR.get(), br.com.closelook.client.world.SwivelChairRenderer::new);
    }

    /** Fumaça fininha do charuto. */
    @SubscribeEvent
    public static void onRegisterParticles(net.minecraftforge.client.event.RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(br.com.closelook.registry.ModParticles.CIGAR_SMOKE.get(), CigarSmokeParticle.Provider::new);
    }

    /** Assentos das cadeiras giratórias: modelos extras, desenhados girados pelo renderizador do bloco. */
    @SubscribeEvent
    public static void onRegisterModels(net.minecraftforge.client.event.ModelEvent.RegisterAdditional event) {
        for (br.com.closelook.block.SwivelChairBlock.Style st : br.com.closelook.block.SwivelChairBlock.Style.values())
            event.register(br.com.closelook.client.world.SwivelChairRenderer.seatModel(st));
        for (br.com.closelook.item.DrinkwareItem.Kind k : br.com.closelook.item.DrinkwareItem.Kind.values())
            event.register(br.com.closelook.client.world.PlacedCassetteRenderer.worldModel(k));
        for (br.com.closelook.item.TablewareItem.Kind k : br.com.closelook.item.TablewareItem.Kind.values())
            event.register(br.com.closelook.client.world.TablewareRender.model(k.id));
        for (br.com.closelook.item.LiquorItem.Liquor l : br.com.closelook.item.LiquorItem.Liquor.values())
            event.register(br.com.closelook.client.world.TablewareRender.model(br.com.closelook.client.world.TablewareRender.bottleModel(l)));
        for (String extra : br.com.closelook.client.world.TablewareRender.EXTRA_MODELS)
            event.register(br.com.closelook.client.world.TablewareRender.model(extra));
    }

    @SubscribeEvent
    public static void onRegisterKeys(net.minecraftforge.client.event.RegisterKeyMappingsEvent event) {
        event.register(br.com.closelook.client.world.ChairInput.SWIVEL);
    }

    @SubscribeEvent
    public static void onRegisterOverlays(net.minecraftforge.client.event.RegisterGuiOverlaysEvent event) {
        event.registerAbove(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.CROSSHAIR.id(), "paper_tooltip",
                new br.com.closelook.client.world.PaperTooltipOverlay());
    }

    /** Pacotes de recursos recarregados: as máscaras de pixel dos sprites são refeitas a partir das novas texturas. */
    @SubscribeEvent
    public static void onReloadListeners(net.minecraftforge.client.event.RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) rm ->
                br.com.closelook.client.document.SpriteMasks.clear());
    }

    @SubscribeEvent
    public static void onItemColors(net.minecraftforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 0 && stack.getItem() instanceof net.minecraft.world.item.DyeableLeatherItem d
                ? d.getColor(stack) | 0xFF000000 : -1, ModItems.PORTABLE_RECORDER.get());
        // Carta: camada 0 é a cor do envelope; camada 3 é a tinta do carimbo.
        event.register((stack, layer) -> {
            if (layer == 0) return br.com.closelook.item.LetterItem.color(stack) | 0xFF000000;
            if (layer == 3) {
                var st = br.com.closelook.item.LetterItem.stamp(stack);
                return st == null ? -1 : st.getInt("color") | 0xFF000000;
            }
            return -1;
        }, ModItems.LETTER.get());
        // Copos: camada 1 é o líquido, com a cor da bebida (ou do resto seco, mais escuro).
        java.util.List<net.minecraft.world.item.Item> liquidItems = new java.util.ArrayList<>();
        ModItems.DRINKWARE.values().forEach(i -> liquidItems.add(i.get()));
        liquidItems.add(ModItems.TEST_TUBE.get());
        liquidItems.add(ModItems.SEASONING_VIAL.get());
        liquidItems.forEach(item -> event.register((stack, layer) -> {
            if (layer != 1) return -1;
            int c = br.com.closelook.client.world.DrinkColor.liquid(stack);
            if (c == -1) {
                c = br.com.closelook.client.world.DrinkColor.residue(stack);
                if (c != -1) c = ((c >> 17 & 0x7F) << 16) | ((c >> 9 & 0x7F) << 8) | (c >> 1 & 0x7F);
            }
            return c == -1 ? -1 : c | 0xFF000000;
        }, item));
        // Guardanapo: a cor do tingimento; prato/pote/talher sujo: o resto (camada 1).
        event.register((stack, layer) -> layer == 0 ? br.com.closelook.item.TablewareItem.color(stack) | 0xFF000000 : -1,
                ModItems.TABLEWARE.get(br.com.closelook.item.TablewareItem.Kind.NAPKIN).get());
        event.register((stack, layer) -> {
            if (layer != 1) return -1;
            int c = br.com.closelook.client.world.DrinkColor.liquid(stack);
            if (c == -1) c = br.com.closelook.client.world.DrinkColor.residue(stack);
            return c == -1 ? -1 : c | 0xFF000000;
        }, ModItems.TABLEWARE.get(br.com.closelook.item.TablewareItem.Kind.JUG).get(),
                ModItems.TABLEWARE.get(br.com.closelook.item.TablewareItem.Kind.PLATE).get(),
                ModItems.TABLEWARE.get(br.com.closelook.item.TablewareItem.Kind.BOWL).get());
        ModItems.CASSETTES.forEach((tier, item) -> event.register((stack, layer) -> layer == 0
                ? ((br.com.closelook.item.CassetteItem) stack.getItem()).getColor(stack) | 0xFF000000
                : layer == 1 ? tier.reelColor | 0xFF000000 : -1, item.get()));
    }

    @SubscribeEvent
    public static void onBlockColors(net.minecraftforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> tint == 0 && level != null && pos != null
                && level.getBlockEntity(pos) instanceof br.com.closelook.block.RecorderBlockEntity be ? be.color() | 0xFF000000
                : tint == 0 ? br.com.closelook.item.PortableRecorderItem.DEFAULT_COLOR | 0xFF000000 : -1, br.com.closelook.registry.ModBlocks.RECORDER.get());
    }
}
