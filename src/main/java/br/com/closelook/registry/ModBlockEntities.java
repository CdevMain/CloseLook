package br.com.closelook.registry;

import br.com.closelook.CloseLook;
import br.com.closelook.block.InvestigationBoardBlockEntity;
import br.com.closelook.block.InvestigationDeskBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, CloseLook.MODID);

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<InvestigationDeskBlockEntity>> INVESTIGATION_DESK =
            BLOCK_ENTITIES.register("investigation_desk", () -> BlockEntityType.Builder
                    .of(InvestigationDeskBlockEntity::new, ModBlocks.allDesks().toArray(new net.minecraft.world.level.block.Block[0])).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<InvestigationBoardBlockEntity>> INVESTIGATION_BOARD =
            BLOCK_ENTITIES.register("investigation_board", () -> BlockEntityType.Builder
                    .of(InvestigationBoardBlockEntity::new, ModBlocks.INVESTIGATION_BOARD.get(),
                            ModBlocks.INVESTIGATION_BOARD_1X2.get(), ModBlocks.INVESTIGATION_BOARD_2X4.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<br.com.closelook.block.ArchiveBlockEntity>> ARCHIVE =
            BLOCK_ENTITIES.register("archive", () -> BlockEntityType.Builder
                    .of(br.com.closelook.block.ArchiveBlockEntity::new, ModBlocks.allArchives().toArray(new net.minecraft.world.level.block.Block[0])).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<br.com.closelook.block.RecorderBlockEntity>> RECORDER =
            BLOCK_ENTITIES.register("recorder", () -> BlockEntityType.Builder
                    .of(br.com.closelook.block.RecorderBlockEntity::new, ModBlocks.RECORDER.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<br.com.closelook.block.LabAnalyzerBlockEntity>> LAB_ANALYZER =
            BLOCK_ENTITIES.register("lab_analyzer", () -> BlockEntityType.Builder
                    .of(br.com.closelook.block.LabAnalyzerBlockEntity::new, ModBlocks.LAB_ANALYZER.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<br.com.closelook.block.SwivelChairBlockEntity>> SWIVEL_CHAIR =
            BLOCK_ENTITIES.register("swivel_chair", () -> BlockEntityType.Builder.of(br.com.closelook.block.SwivelChairBlockEntity::new,
                    ModBlocks.CHAIRS.values().stream().map(RegistryObject::get).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<br.com.closelook.block.TapeDeckBlockEntity>> TAPE_DECK =
            BLOCK_ENTITIES.register("tape_deck", () -> BlockEntityType.Builder
                    .of(br.com.closelook.block.TapeDeckBlockEntity::new, ModBlocks.TAPE_DECK.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<br.com.closelook.block.TypewriterBlockEntity>> TYPEWRITER =
            BLOCK_ENTITIES.register("typewriter", () -> BlockEntityType.Builder
                    .of(br.com.closelook.block.TypewriterBlockEntity::new, ModBlocks.TYPEWRITER.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<br.com.closelook.block.BookShelfBlockEntity>> BOOK_SHELF =
            BLOCK_ENTITIES.register("book_shelf", () -> BlockEntityType.Builder.of(br.com.closelook.block.BookShelfBlockEntity::new,
                    ModBlocks.BOOK_SHELVES.values().stream().map(RegistryObject::get).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));

    private ModBlockEntities() {
    }
}
