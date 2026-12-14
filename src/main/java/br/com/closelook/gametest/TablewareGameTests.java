package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.entity.TablewareActions;
import br.com.closelook.item.CigarItem;
import br.com.closelook.item.DrinkwareItem;
import br.com.closelook.item.SampleItem;
import br.com.closelook.item.TablewareItem;
import br.com.closelook.item.TablewareItem.Kind;
import br.com.closelook.registry.ModEntities;
import br.com.closelook.registry.ModItems;
import br.com.closelook.world.Drink;
import br.com.closelook.world.Washing;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class TablewareGameTests {
    private static final String EMPTY = "empty";

    private TablewareGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static ItemStack of(Kind k) {
        return new ItemStack(ModItems.TABLEWARE.get(k).get());
    }

    @GameTest(template = EMPTY)
    public static void sinksFromAnyModAreRecognized(GameTestHelper h) {
        for (String yes : new String[]{"kitchen_sink", "sink", "oak_sink_cabinet", "bathroom_sinks", "pia_cozinha", "marble_basin", "lavabo"})
            check(h, Washing.isSink(new ResourceLocation("somemod", yes)), "pia: " + yes);
        for (String no : new String[]{"zinc_block", "pink_wool", "basinet", "stone", "piano"})
            check(h, !Washing.isSink(new ResourceLocation("somemod", no)), "não é pia: " + no);
        BlockPos rel = new BlockPos(1, 1, 1);
        h.setBlock(rel, Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        check(h, Washing.washesAt(h.getLevel(), h.absolutePos(rel)), "caldeirão com água lava");
        h.setBlock(rel, Blocks.CAULDRON);
        check(h, !Washing.washesAt(h.getLevel(), h.absolutePos(rel)), "caldeirão vazio não lava");
        h.setBlock(rel, Blocks.WATER);
        check(h, Washing.washesAt(h.getLevel(), h.absolutePos(rel)), "água lava");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void plateFoodPoisonEatAndWash(GameTestHelper h) {
        Player p = h.makeMockPlayer();
        p.getFoodData().setFoodLevel(20);
        ItemStack plate = of(Kind.PLATE);
        ItemStack carrots = new ItemStack(Items.CARROT, 3);
        check(h, TablewareItem.putFood(p, plate, carrots), "comida vai para o prato");
        check(h, Drink.filled(plate) && Drink.contents(plate).is(Items.CARROT) && carrots.getCount() == 2, "uma cenoura no prato");
        check(h, !TablewareItem.putFood(p, plate, carrots), "prato ocupado não aceita outra");
        check(h, plate.getMaxStackSize() == 1 && of(Kind.PLATE).getMaxStackSize() == 16, "cheio não empilha");
        // veneno do frasco pequeno
        ItemStack vial = new ItemStack(ModItems.SEASONING_VIAL.get());
        Drink.fill(vial, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.POISON));
        Drink.setFiller(vial, "Envenenador");
        check(h, br.com.closelook.item.LiquidVesselItem.seasonFrom(p, vial, plate), "veneno na comida");
        check(h, Drink.additives(plate).size() == 1, "tempero registrado");
        // come mesmo sem fome; o veneno age; o prato fica sujo com quem comeu
        check(h, TablewareItem.eat(p, plate), "comeu");
        check(h, p.hasEffect(MobEffects.POISON), "veneno fez efeito");
        check(h, !Drink.filled(plate) && Drink.dirty(plate), "prato sujo depois de comer");
        Drink.Residue r = Drink.residue(plate);
        check(h, r != null && r.drink().is(Items.CARROT) && r.drinker().equals(p.getName().getString()), "resto com a comida e quem comeu");
        // amostra: comida em quadrados, com o veneno e o DNA
        SampleItem.Data d = br.com.closelook.core.LabService.sampleOf(plate, p.getRandom());
        check(h, d != null && d.source() == SampleItem.Source.FOOD && d.liquids().size() == 2 && d.dnaName().equals(p.getName().getString()),
                "amostra de comida com veneno e DNA");
        check(h, !TablewareItem.putFood(p, plate, carrots), "prato sujo não recebe comida");
        check(h, Washing.washable(plate), "prato sujo pode ser lavado");
        Drink.wash(plate);
        check(h, !Drink.dirty(plate) && !Washing.washable(plate) && TablewareItem.putFood(p, plate, carrots), "lavado volta a servir");
        // copo sujo também lava
        ItemStack cup = new ItemStack(ModItems.DRINKWARE.get(DrinkwareItem.Kind.GLASS).get());
        Drink.fill(cup, new ItemStack(Items.HONEY_BOTTLE));
        DrinkwareItem.drink(p, cup);
        check(h, Washing.washable(cup), "copo sujo pode ser lavado");
        Drink.wash(cup);
        check(h, !Drink.dirty(cup), "copo lavado");
        try {
            byte[] squares = br.com.closelook.core.LabVisualizer.png(h.getLevel().getServer(), java.util.List.of(new int[]{1, 2}), "", true);
            byte[] circles = br.com.closelook.core.LabVisualizer.png(h.getLevel().getServer(), java.util.List.of(new int[]{1, 2}), "", false);
            check(h, squares.length > 0 && !java.util.Arrays.equals(squares, circles), "comida desenhada em quadrados");
        } catch (java.io.IOException e) {
            h.fail("visualizador: " + e);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void jugFillsCupsAndVaseTakesFlowers(GameTestHelper h) {
        Player p = h.makeMockPlayer();
        ItemStack jug = of(Kind.JUG);
        ItemStack honey = new ItemStack(Items.HONEY_BOTTLE, 2);
        check(h, TablewareItem.fillJug(p, jug, honey), "jarra enche");
        check(h, TablewareItem.servings(jug) == TablewareItem.JUG_SERVINGS && honey.getCount() == 1, "4 doses, gasta uma bebida");
        check(h, !TablewareItem.fillJug(p, jug, honey), "jarra cheia não enche de novo");
        ItemStack glass = new ItemStack(ModItems.DRINKWARE.get(DrinkwareItem.Kind.GLASS).get());
        for (int i = 0; i < TablewareItem.JUG_SERVINGS; i++) {
            ItemStack full = TablewareItem.pour(p, jug, glass);
            check(h, Drink.filled(full) && Drink.contents(full).is(Items.HONEY_BOTTLE), "copo servido " + i);
        }
        check(h, TablewareItem.servings(jug) == 0 && !Drink.filled(jug) && TablewareItem.pour(p, jug, glass).isEmpty(), "jarra vazia");
        ItemStack vase = of(Kind.CERAMIC_VASE);
        check(h, TablewareItem.isFlower(new ItemStack(Items.POPPY)) && TablewareItem.isFlower(new ItemStack(Items.OAK_SAPLING))
                && !TablewareItem.isFlower(new ItemStack(Items.STONE)), "as mesmas plantas do vaso do Minecraft");
        TablewareItem.setFlower(vase, new ItemStack(Items.POPPY));
        check(h, TablewareItem.flower(vase).is(Items.POPPY) && vase.getMaxStackSize() == 1, "flor no vaso");
        ItemStack napkin = of(Kind.NAPKIN);
        check(h, TablewareItem.color(napkin) == TablewareItem.WHITE, "guardanapo branco");
        TablewareItem.setColor(napkin, br.com.closelook.item.LetterItem.mix(null,
                java.util.List.of(net.minecraft.world.item.DyeColor.RED, net.minecraft.world.item.DyeColor.BLUE)));
        check(h, TablewareItem.color(napkin) != TablewareItem.WHITE, "guardanapo tingido");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void liquorBottlesPourWithoutEffects(GameTestHelper h) {
        Player p = h.makeMockPlayer();
        ItemStack whisky = new ItemStack(ModItems.LIQUOR.get(br.com.closelook.item.LiquorItem.Liquor.WHISKY).get(), 2);
        check(h, br.com.closelook.item.LiquorItem.doses(whisky) == 8 && whisky.getMaxStackSize() == 16, "garrafas fechadas cheias empilham");
        check(h, !Drink.pourable(whisky), "garrafa não se esvazia de uma vez num copo");
        ItemStack bottle = whisky.split(1);
        ItemStack glass = new ItemStack(ModItems.DRINKWARE.get(DrinkwareItem.Kind.WHISKY).get());
        ItemStack full = br.com.closelook.item.LiquorItem.pour(p, bottle, glass);
        check(h, Drink.filled(full) && Drink.contents(full).getItem() == bottle.getItem(), "copo de whisky servido");
        check(h, br.com.closelook.item.LiquorItem.doses(bottle) == 7 && bottle.getMaxStackSize() == 1, "garrafa aberta: 7 doses, não empilha");
        check(h, br.com.closelook.item.LiquorItem.pour(p, bottle, full).isEmpty(), "copo cheio não recebe dose");
        // sem um mod de efeitos, bebida alcoólica não faz nada (com o Bob Effects, ver os testes dele)
        var rules = br.com.closelook.api.DrinkRules.ACTIVE[0];
        br.com.closelook.api.DrinkRules.ACTIVE[0] = null;
        try {
            DrinkwareItem.drink(p, full);
            for (int i = 0; i < 5; i++) br.com.closelook.item.LiquorItem.drink(p, br.com.closelook.item.LiquorItem.Liquor.WHISKY);
        } finally {
            br.com.closelook.api.DrinkRules.ACTIVE[0] = rules;
        }
        check(h, p.getActiveEffects().isEmpty(), "bebida alcoólica sem efeitos");
        check(h, Drink.dirty(full), "copo sujo depois de beber");
        // na mesa: copo vazio na mão recebe dose da garrafa; sentado bebe no gargalo
        PlacedCassetteEntity onTable = new PlacedCassetteEntity(ModEntities.PLACED_CASSETTE.get(), h.getLevel());
        onTable.setStack(bottle);
        ItemStack wine = new ItemStack(ModItems.DRINKWARE.get(DrinkwareItem.Kind.WINE).get());
        p.setItemInHand(InteractionHand.MAIN_HAND, wine);
        check(h, TablewareActions.interact(onTable, p, InteractionHand.MAIN_HAND, wine, onTable.stack()), "serve da garrafa na mesa");
        check(h, Drink.filled(p.getMainHandItem()) && br.com.closelook.item.LiquorItem.doses(onTable.stack()) == 6, "taça cheia, garrafa com 6");
        PlacedCassetteEntity cup = new PlacedCassetteEntity(ModEntities.PLACED_CASSETTE.get(), h.getLevel());
        cup.setStack(new ItemStack(ModItems.DRINKWARE.get(DrinkwareItem.Kind.WHISKY).get()));
        ItemStack vodka = new ItemStack(ModItems.LIQUOR.get(br.com.closelook.item.LiquorItem.Liquor.VODKA).get());
        check(h, TablewareActions.interact(cup, p, InteractionHand.MAIN_HAND, vodka, cup.stack()) && Drink.filled(cup.stack()),
                "garrafa na mão enche o copo na mesa");
        check(h, br.com.closelook.item.LiquorItem.doses(vodka) == 7, "vodka com 7 doses");
        check(h, !TablewareActions.interact(onTable, p, InteractionHand.MAIN_HAND, ItemStack.EMPTY, onTable.stack()), "em pé, mão vazia: pega a garrafa");
        var boat = EntityType.BOAT.create(h.getLevel());
        boat.moveTo(h.absolutePos(new BlockPos(1, 1, 1)).getCenter());
        h.getLevel().addFreshEntity(boat);
        p.startRiding(boat, true);
        check(h, TablewareActions.interact(onTable, p, InteractionHand.MAIN_HAND, ItemStack.EMPTY, onTable.stack())
                && br.com.closelook.item.LiquorItem.doses(onTable.stack()) == 5, "sentado bebe no gargalo");
        p.stopRiding();
        boat.discard();
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void placeSettingOnNapkin(GameTestHelper h) {
        Player p = h.makeMockPlayer();
        h.setBlock(new BlockPos(2, 1, 2), Blocks.OAK_PLANKS);
        BlockPos table = h.absolutePos(new BlockPos(2, 1, 2));
        double top = table.getY() + 1;
        var level = h.getLevel();
        var center = new net.minecraft.world.phys.Vec3(table.getX() + 0.5, top, table.getZ() + 0.5);
        check(h, PlacedCassetteEntity.placeAt(level, p, of(Kind.NAPKIN), table, top, center).consumesAction(), "guardanapo na mesa");
        check(h, PlacedCassetteEntity.placeAt(level, p, of(Kind.PLATE), table, top, center).consumesAction(), "prato em cima do guardanapo");
        check(h, PlacedCassetteEntity.placeAt(level, p, of(Kind.CUTLERY), table, top, center.add(0.3, 0, 0)).consumesAction(), "talheres ao lado do prato");
        check(h, !PlacedCassetteEntity.placeAt(level, p, of(Kind.NAPKIN), table, top, center).consumesAction(), "guardanapo não vai em cima de outro");
        check(h, !PlacedCassetteEntity.placeAt(level, p, new ItemStack(ModItems.CIGAR.get()), table, top, center).consumesAction(), "charuto não vai em cima do prato");
        var all = level.getEntitiesOfClass(PlacedCassetteEntity.class, new net.minecraft.world.phys.AABB(table).inflate(1));
        PlacedCassetteEntity napkin = all.stream().filter(o -> TablewareItem.is(o.stack(), Kind.NAPKIN)).findFirst().orElseThrow();
        PlacedCassetteEntity plate = all.stream().filter(o -> TablewareItem.is(o.stack(), Kind.PLATE)).findFirst().orElseThrow();
        check(h, all.size() == 3, "3 peças na mesa: " + all.size());
        check(h, Math.abs(plate.getY() - (top + PlacedCassetteEntity.NAPKIN_HEIGHT)) < 1e-3, "prato fica na altura do guardanapo");
        check(h, Math.abs(plate.restingY() - plate.getY()) < 1e-3, "prato apoiado no guardanapo");
        napkin.discard();
        check(h, Math.abs(plate.restingY() - top) < 1e-3, "sem guardanapo, o prato desce para a mesa");
        all.forEach(o -> o.discard());
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void seatedEatingAndCigars(GameTestHelper h) {
        Player p = h.makeMockPlayer();
        BlockPos table = h.absolutePos(new BlockPos(2, 1, 2));
        h.setBlock(new BlockPos(2, 1, 2), Blocks.OAK_PLANKS);
        PlacedCassetteEntity plate = new PlacedCassetteEntity(ModEntities.PLACED_CASSETTE.get(), h.getLevel());
        ItemStack ps = of(Kind.PLATE);
        TablewareItem.putFood(p, ps, new ItemStack(Items.BREAD));
        plate.setStack(ps);
        plate.refreshDimensions();
        plate.moveTo(table.getX() + 0.5, table.getY() + 1, table.getZ() + 0.5, 0, 0);
        h.getLevel().addFreshEntity(plate);
        PlacedCassetteEntity fork = new PlacedCassetteEntity(ModEntities.PLACED_CASSETTE.get(), h.getLevel());
        fork.setStack(of(Kind.CUTLERY));
        fork.refreshDimensions();
        fork.moveTo(table.getX() + 0.85, table.getY() + 1, table.getZ() + 0.5, 0, 0);
        h.getLevel().addFreshEntity(fork);
        // em pé, mão vazia: não come (pega o prato, como os outros objetos)
        check(h, !TablewareActions.interact(plate, p, InteractionHand.MAIN_HAND, ItemStack.EMPTY, plate.stack()), "em pé não come da mesa");
        var boat = EntityType.BOAT.create(h.getLevel());
        boat.moveTo(table.getX() + 0.5, table.getY() + 1, table.getZ() + 1.5, 0, 0);
        h.getLevel().addFreshEntity(boat);
        p.startRiding(boat, true);
        check(h, TablewareActions.seated(p), "sentado");
        check(h, TablewareActions.interact(plate, p, InteractionHand.MAIN_HAND, ItemStack.EMPTY, plate.stack()), "sentado come da mesa");
        check(h, Drink.dirty(plate.stack()) && !Drink.filled(plate.stack()), "prato na mesa ficou sujo");
        check(h, Drink.dirty(fork.stack()), "talher ao lado ficou sujo");
        p.stopRiding();
        // caixa de charutos e cinzeiro
        PlacedCassetteEntity box = new PlacedCassetteEntity(ModEntities.PLACED_CASSETTE.get(), h.getLevel());
        ItemStack bs = of(Kind.CIGAR_BOX);
        TablewareItem.setCount(bs, TablewareItem.CIGARS, 2);
        box.setStack(bs);
        check(h, !TablewareItem.isOpen(box.stack()), "caixa nova vem fechada");
        check(h, TablewareActions.interact(box, p, InteractionHand.MAIN_HAND, ItemStack.EMPTY, box.stack())
                && TablewareItem.isOpen(box.stack()) && p.getMainHandItem().isEmpty(), "mão vazia abre a caixa");
        check(h, box.getBbHeight() > 0.5f, "aberta, a tampa em pé fica clicável");
        check(h, TablewareActions.interact(box, p, InteractionHand.MAIN_HAND, ItemStack.EMPTY, box.stack()), "pega um charuto");
        ItemStack cigar = p.getMainHandItem();
        check(h, cigar.is(ModItems.CIGAR.get()) && TablewareItem.count(box.stack(), TablewareItem.CIGARS) == 1, "charuto na mão, 1 na caixa");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        TablewareActions.interact(box, p, InteractionHand.MAIN_HAND, ItemStack.EMPTY, box.stack());
        check(h, TablewareItem.count(box.stack(), TablewareItem.CIGARS) == 0 && p.getMainHandItem().is(ModItems.CIGAR.get()), "pega o último");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check(h, TablewareActions.interact(box, p, InteractionHand.MAIN_HAND, ItemStack.EMPTY, box.stack())
                && !TablewareItem.isOpen(box.stack()), "vazia, o clique fecha a caixa");
        ItemStack s = cigar;
        for (int i = 0; i < CigarItem.PUFFS; i++) s = s.getItem().finishUsingItem(s, h.getLevel(), p);
        check(h, s.is(ModItems.CIGAR_BUTT.get()), "depois de 8 tragadas vira bituca");
        PlacedCassetteEntity tray = new PlacedCassetteEntity(ModEntities.PLACED_CASSETTE.get(), h.getLevel());
        tray.setStack(of(Kind.ASHTRAY));
        check(h, TablewareActions.interact(tray, p, InteractionHand.MAIN_HAND, s, tray.stack()), "bituca no cinzeiro");
        check(h, TablewareItem.count(tray.stack(), TablewareItem.BUTTS) == 1, "cinzeiro com 1 bituca");
        ItemStack lit = new ItemStack(ModItems.CIGAR.get());
        lit.getOrCreateTag().putInt(CigarItem.TAG, 2);
        check(h, CigarItem.lit(lit), "charuto aceso");
        check(h, TablewareActions.interact(tray, p, InteractionHand.MAIN_HAND, lit, tray.stack()) && lit.isEmpty(), "charuto aceso apoiado");
        check(h, CigarItem.puffs(TablewareItem.resting(tray.stack())) == 2, "apoiado guarda as tragadas");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check(h, TablewareActions.interact(tray, p, InteractionHand.MAIN_HAND, ItemStack.EMPTY, tray.stack())
                && CigarItem.lit(p.getMainHandItem()) && TablewareItem.resting(tray.stack()).isEmpty(), "pega o charuto de volta");
        plate.discard();
        fork.discard();
        boat.discard();
        h.succeed();
    }
}
