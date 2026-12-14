package br.com.bobeffects;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.EnumMap;
import java.util.Map;

/**
 * Efeitos de tela: o que uma pessoa doente sente (febre, tontura, dor, fraqueza, calafrio) e a miopia, que os óculos
 * corrigem. Cada um é um efeito comum do Minecraft — serve em comandos, poções e em qualquer mod — e também uma etiqueta
 * ({@code /tag jogador add myopia}) para quem deve senti-lo sempre. Funciona sozinho; o Close Look o aproveita se existir.
 */
@Mod(BobEffects.MODID)
public final class BobEffects {
    public static final String MODID = "bobeffects";

    private static final DeferredRegister<MobEffect> EFFECT_REG = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, MODID);
    private static final DeferredRegister<Potion> POTION_REG = DeferredRegister.create(ForgeRegistries.POTIONS, MODID);
    private static final DeferredRegister<Item> ITEM_REG = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPE_REG = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, MODID);
    private static final DeferredRegister<CreativeModeTab> TAB_REG = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final Map<Symptom, RegistryObject<MobEffect>> EFFECTS = new EnumMap<>(Symptom.class);
    public static final Map<Symptom, RegistryObject<Potion>> POTIONS = new EnumMap<>(Symptom.class);

    public static final Map<Substance, RegistryObject<MobEffect>> DEPENDENCE = new EnumMap<>(Substance.class);
    /** Lugares para as doenças da administração ({@code disease_1} a {@code disease_16}). */
    public static final java.util.List<RegistryObject<MobEffect>> DISEASES = new java.util.ArrayList<>();
    private static final DeferredRegister<Block> BLOCK_REG = DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);

    static {
        for (int i = 0; i < Disease.SLOTS; i++) {
            int slot = i;
            DISEASES.add(EFFECT_REG.register("disease_" + (i + 1), () -> new DiseaseEffect(slot)));
        }
        for (Substance s : Substance.values()) DEPENDENCE.put(s, EFFECT_REG.register(s.id + "_dependence", () -> new DependenceEffect(s)));
        for (Symptom s : Symptom.values()) {
            EFFECTS.put(s, EFFECT_REG.register(s.id, () -> new SymptomEffect(s)));
            POTIONS.put(s, POTION_REG.register(s.id, () -> new Potion("bobeffects." + s.id, new MobEffectInstance(EFFECTS.get(s).get(), 20 * 90))));
        }
    }

    public static final RegistryObject<Item> GLASSES = ITEM_REG.register("glasses", () -> new GlassesItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Block> MIST_BUSH = BLOCK_REG.register("mist_bush", () -> new MistBushBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.PLANT).randomTicks().noCollission().instabreak().sound(SoundType.SWEET_BERRY_BUSH).pushReaction(PushReaction.DESTROY)));
    public static final RegistryObject<Item> MISTLEAF = ITEM_REG.register("mistleaf", () -> new DoseItem.Leaf(MIST_BUSH.get(), food(1, Symptom.CALM, 10)));
    public static final RegistryObject<Item> DRIED_MISTLEAF = ITEM_REG.register("dried_mistleaf", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> CIGARETTE = ITEM_REG.register("cigarette",
            () -> net.minecraftforge.fml.ModList.get().isLoaded("closelook") ? CloseLookBridge.cigarette(false) : new CigaretteItem(new Item.Properties()));
    public static final RegistryObject<Item> CIGARETTE_BUTT = ITEM_REG.register("cigarette_butt",
            () -> net.minecraftforge.fml.ModList.get().isLoaded("closelook") ? CloseLookBridge.cigarette(true) : new Item(new Item.Properties()));
    public static final RegistryObject<Item> ROLLING_PAPER = ITEM_REG.register("rolling_paper", () -> new RollingPaperItem(new Item.Properties()));
    public static final RegistryObject<Item> BROWNIE = ITEM_REG.register("mist_brownie", () -> new DoseItem(Substance.LEAF, 8, food(5, Symptom.CALM, 90)));
    public static final RegistryObject<Item> CREPE = ITEM_REG.register("mist_crepe", () -> new DoseItem(Substance.LEAF, 8, food(6, Symptom.CALM, 60)));
    public static final RegistryObject<Item> CANDY = ITEM_REG.register("candy", () -> new DoseItem(Substance.CANDY, 30, food(0, Symptom.EUPHORIA, 75)));
    public static final RegistryObject<Item> CRYSTAL = ITEM_REG.register("crystal", () -> new DoseItem(Substance.CRYSTAL, 40, food(0, Symptom.HALLUCINATION, 100)));

    private static Item.Properties food(int hunger, Symptom s, int seconds) {
        var f = new FoodProperties.Builder().nutrition(hunger).saturationMod(0.4f).alwaysEat()
                .effect(() -> new MobEffectInstance(EFFECTS.get(s).get(), 20 * seconds), 1f);
        if (hunger < 2) f.fast();
        return new Item.Properties().food(f.build());
    }

    public static final RegistryObject<RecipeSerializer<StrapRecipe>> STRAP = RECIPE_REG.register("strap_glasses",
            () -> new SimpleCraftingRecipeSerializer<>(StrapRecipe::new));
    public static final RegistryObject<CreativeModeTab> TAB = TAB_REG.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.bobeffects")).icon(() -> new ItemStack(BobEffects.GLASSES.get())).displayItems((p, out) -> {
                out.accept(BobEffects.GLASSES.get());
                out.accept(GlassesItem.strapped(new ItemStack(BobEffects.GLASSES.get())));
                for (var i : java.util.List.of(MISTLEAF, DRIED_MISTLEAF, ROLLING_PAPER, CIGARETTE, CIGARETTE_BUTT, BROWNIE, CREPE, CANDY, CRYSTAL)) out.accept(i.get());
                for (Symptom s : Symptom.values()) out.accept(PotionUtils.setPotion(new ItemStack(Items.POTION), POTIONS.get(s).get()));
            }).build());

    public BobEffects() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        EFFECT_REG.register(bus);
        POTION_REG.register(bus);
        BLOCK_REG.register(bus);
        ITEM_REG.register(bus);
        RECIPE_REG.register(bus);
        TAB_REG.register(bus);
        Network.register();
        if (net.minecraftforge.fml.ModList.get().isLoaded("closelook")) {
            CloseLookBridge.connect();
            bus.addListener((net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(CloseLookBridge::chemistry));
        }
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, BobConfig.SERVER_SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, BobConfig.CLIENT_SPEC);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
}
