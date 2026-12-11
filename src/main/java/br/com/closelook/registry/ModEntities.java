package br.com.closelook.registry;

import br.com.closelook.CloseLook;
import br.com.closelook.entity.DocumentPileEntity;
import br.com.closelook.entity.WallDocumentEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, CloseLook.MODID);

    public static final RegistryObject<EntityType<WallDocumentEntity>> WALL_DOCUMENT = ENTITY_TYPES.register("wall_document",
            () -> EntityType.Builder.<WallDocumentEntity>of(WallDocumentEntity::new, MobCategory.MISC).sized(0.5f, 0.5f)
                    .clientTrackingRange(10).updateInterval(Integer.MAX_VALUE).build("wall_document"));

    public static final RegistryObject<EntityType<DocumentPileEntity>> DOCUMENT_PILE = ENTITY_TYPES.register("document_pile",
            () -> EntityType.Builder.<DocumentPileEntity>of(DocumentPileEntity::new, MobCategory.MISC).sized(0.75f, 0.1f)
                    .clientTrackingRange(10).updateInterval(Integer.MAX_VALUE).build("document_pile"));

    public static final RegistryObject<EntityType<br.com.closelook.entity.PlacedCassetteEntity>> PLACED_CASSETTE = ENTITY_TYPES.register("placed_cassette",
            () -> EntityType.Builder.<br.com.closelook.entity.PlacedCassetteEntity>of(br.com.closelook.entity.PlacedCassetteEntity::new, MobCategory.MISC)
                    .sized(0.45f, 0.08f).clientTrackingRange(10).updateInterval(Integer.MAX_VALUE).build("placed_cassette"));

    public static final RegistryObject<EntityType<br.com.closelook.entity.PhotoFrameEntity>> PHOTO_FRAME = ENTITY_TYPES.register("photo_frame",
            () -> EntityType.Builder.<br.com.closelook.entity.PhotoFrameEntity>of(br.com.closelook.entity.PhotoFrameEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f).clientTrackingRange(10).updateInterval(Integer.MAX_VALUE).build("photo_frame"));

    public static final RegistryObject<EntityType<br.com.closelook.entity.ChairSeatEntity>> CHAIR_SEAT = ENTITY_TYPES.register("chair_seat",
            () -> EntityType.Builder.<br.com.closelook.entity.ChairSeatEntity>of(br.com.closelook.entity.ChairSeatEntity::new, MobCategory.MISC)
                    .sized(0.01f, 0.01f).noSummon().clientTrackingRange(10).updateInterval(Integer.MAX_VALUE).build("chair_seat"));

    private ModEntities() {
    }
}
