package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.block.LabAnalyzerBlockEntity;
import br.com.closelook.core.LabService;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.item.RealBookItem;
import br.com.closelook.item.SampleItem;
import br.com.closelook.lab.BurnerBlock;
import br.com.closelook.lab.BurnerBlockEntity;
import br.com.closelook.lab.CentrifugeBlockEntity;
import br.com.closelook.lab.Chemistry;
import br.com.closelook.lab.DropperItem;
import br.com.closelook.lab.Lab;
import br.com.closelook.lab.LabWork;
import br.com.closelook.lab.Reaction;
import br.com.closelook.lab.MedicineItem;
import br.com.closelook.lab.PillItem;
import br.com.closelook.lab.SlideItem;
import br.com.closelook.lab.StripTest;
import br.com.closelook.lab.SyringeItem;
import br.com.closelook.lab.Traces;
import br.com.closelook.lab.TubeRackItem;
import br.com.closelook.registry.ModBlocks;
import br.com.closelook.registry.ModEntities;
import br.com.closelook.registry.ModItems;
import br.com.closelook.world.Drink;
import br.com.closelook.world.Liquids;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Química do laboratório: ferver, misturar, antídoto, dose, comprimido, seringa, conta-gotas, coletor e comparação. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class ChemistryGameTests {
    private static final String EMPTY = "empty";

    private ChemistryGameTests() {
    }

    private static void check(GameTestHelper h, boolean ok, String message) {
        if (!ok) h.fail(message);
    }

    private static ServerPlayer player(GameTestHelper h, String name) {
        ServerPlayer p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
        p.getInventory().clearContent();
        p.removeAllEffects();
        p.setShiftKeyDown(false);
        Vec3 at = h.absoluteVec(new Vec3(1.5, 2, 1.5));
        p.setPos(at.x, at.y, at.z);
        return p;
    }

    private static ItemStack potion(Potion p) {
        return PotionUtils.setPotion(new ItemStack(Items.POTION), p);
    }

    private static ItemStack tube(ItemStack drink) {
        ItemStack t = new ItemStack(ModItems.TEST_TUBE.get());
        Drink.fill(t, drink);
        return t;
    }

    private static ItemStack extract(MobEffect... effects) {
        List<MobEffectInstance> l = new ArrayList<>();
        for (MobEffect e : effects) l.add(new MobEffectInstance(e, 600));
        return Chemistry.extract(l);
    }

    private static List<MobEffect> kinds(ItemStack s) {
        return Chemistry.effects(s).stream().map(MobEffectInstance::getEffect).toList();
    }

    private static void both(ServerPlayer p, ItemStack main, ItemStack off) {
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, main);
        p.setItemInHand(InteractionHand.OFF_HAND, off);
        p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
    }

    private static PlacedCassetteEntity put(GameTestHelper h, ItemStack s) {
        PlacedCassetteEntity e = new PlacedCassetteEntity(ModEntities.PLACED_CASSETTE.get(), h.getLevel());
        e.setStack(s);
        Vec3 at = h.absoluteVec(new Vec3(1.5, 2, 1.5));
        e.moveTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(e);
        return e;
    }

    @GameTest(template = EMPTY, timeoutTicks = BurnerBlockEntity.BURNT + 100)
    public static void burnerDistillsAndBurns(GameTestHelper h) {
        ServerPlayer p = player(h, "Chem1");
        BlockPos at = new BlockPos(1, 2, 1);
        h.setBlock(at, Lab.BURNER.get());
        var b = (BurnerBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(at));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TEST_TUBE.get()));
        b.interact(p, InteractionHand.MAIN_HAND);
        check(h, b.tube().isEmpty(), "tubo vazio não entra");
        p.setItemInHand(InteractionHand.MAIN_HAND, tube(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE)));
        b.interact(p, InteractionHand.MAIN_HAND);
        check(h, !b.tube().isEmpty() && p.getMainHandItem().isEmpty() && !b.lit(), "prende o tubo");
        b.interact(p, InteractionHand.MAIN_HAND);
        check(h, !b.lit(), "sem botijão não acende");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Lab.GAS_CANISTER.get()));
        b.interact(p, InteractionHand.MAIN_HAND);
        check(h, !b.gas().isEmpty() && p.getMainHandItem().isEmpty(), "encaixa o botijão");
        b.interact(p, InteractionHand.MAIN_HAND);
        check(h, b.lit(), "acende");
        h.runAfterDelay(BurnerBlockEntity.READY + 5, () -> {
            ItemStack in = Drink.contents(b.tube());
            check(h, Chemistry.kind(in) == Chemistry.Kind.EXTRACT && kinds(in).containsAll(List.of(MobEffects.REGENERATION, MobEffects.ABSORPTION,
                    MobEffects.DAMAGE_RESISTANCE, MobEffects.FIRE_RESISTANCE)), "sobraram os atributos da maçã");
        });
        h.runAfterDelay(BurnerBlockEntity.BURNT + 10, () -> {
            check(h, Chemistry.kind(Drink.contents(b.tube())) == Chemistry.Kind.WASTE && !b.lit(), "esquecido no fogo, queimou");
            b.interact(p, InteractionHand.MAIN_HAND);
            check(h, b.lit() || !p.getMainHandItem().isEmpty(), "dá para tirar o tubo");
            int left = br.com.closelook.lab.GasCanisterItem.left(b.gas()), full = br.com.closelook.lab.GasCanisterItem.SECONDS;
            check(h, left < full && left > full - 40, "a chama gasta gás: " + left);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setShiftKeyDown(true);
            b.interact(p, InteractionHand.MAIN_HAND);
            p.setShiftKeyDown(false);
            check(h, b.gas().isEmpty() && br.com.closelook.lab.GasCanisterItem.left(p.getMainHandItem()) == left, "agachado tira o botijão com o que sobrou");
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COAL, 2));
            p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
            check(h, br.com.closelook.lab.GasCanisterItem.left(p.getMainHandItem()) == full && p.getOffhandItem().getCount() == 1, "carvão enche");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public static void extractsMixAndCounteract(GameTestHelper h) {
        ItemStack poison = Chemistry.distill(tube(potion(Potions.POISON)));
        check(h, kinds(poison).equals(List.of(MobEffects.POISON)), "veneno isolado da poção");
        check(h, Chemistry.distill(tube(potion(Potions.WATER))).isEmpty(), "água evapora");
        check(h, Chemistry.kind(Chemistry.distill(tube(new ItemStack(Items.MILK_BUCKET)))) == Chemistry.Kind.BASE, "leite vira base");
        // a chave refaz o produto igual
        ItemStack again = Chemistry.fromKey(Chemistry.key(poison));
        check(h, again != null && Chemistry.key(again).equals(Chemistry.key(poison)), "a chave guarda tudo");
        check(h, StripTest.read(StripTest.substances(tube(poison))).contains(StripTest.Kind.POISON), "a tira reconhece o extrato");
        // a mistura segue a mesma reação da lâmina, para todos os pares do jogo
        for (MobEffect a : List.of(MobEffects.POISON, MobEffects.LUCK, MobEffects.NIGHT_VISION, MobEffects.REGENERATION, MobEffects.MOVEMENT_SPEED))
            for (MobEffect b : List.of(MobEffects.WEAKNESS, MobEffects.DAMAGE_BOOST, MobEffects.INVISIBILITY, MobEffects.JUMP)) {
                Chemistry.Mix m = Chemistry.mix(extract(a), extract(b));
                boolean stable = Reaction.outcome(Chemistry.code(a), List.of(Chemistry.code(b))) == Reaction.Outcome.STABLE
                        && Reaction.outcome(Chemistry.code(b), List.of(Chemistry.code(a))) == Reaction.Outcome.STABLE;
                check(h, stable == (m.outcome() == Chemistry.Outcome.MIXED), "a lâmina prevê a mistura");
                if (stable) check(h, kinds(m.result()).containsAll(List.of(a, b)), "ficam os dois");
            }
        Chemistry.Mix cure = Chemistry.mix(Chemistry.base(), poison);
        check(h, cure.outcome() == Chemistry.Outcome.ANTIDOTE && Chemistry.cures(cure.result()).equals(List.of(MobEffects.POISON)), "antídoto do veneno");
        check(h, Chemistry.mix(cure.result(), poison).outcome() == Chemistry.Outcome.NEUTRALIZED, "antídoto anula o veneno");
        check(h, Chemistry.mix(cure.result(), extract(MobEffects.LUCK)).outcome() == Chemistry.Outcome.SPOILED, "antídoto errado estraga");
        check(h, Chemistry.mix(Chemistry.waste(), poison).outcome() == Chemistry.Outcome.SPOILED, "resíduo estraga tudo");
        // centrífuga separa em tubos puros
        check(h, Chemistry.split(tube(extract(MobEffects.POISON, MobEffects.LUCK))).size() == 2, "dois compostos, dois tubos");
        check(h, Chemistry.split(tube(poison)).isEmpty(), "o que é puro não separa");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void dosedFoodPillAndSyringeWork(GameTestHelper h) {
        ServerPlayer p = player(h, "Chem2"), victim = player(h, "Chem3");
        // luck na maçã encantada: continua com o que tinha e ganha o resto
        ItemStack t = tube(extract(MobEffects.LUCK));
        both(p, t, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
        ItemStack apple = p.getInventory().items.stream().filter(s -> s.is(Items.ENCHANTED_GOLDEN_APPLE)).findFirst().orElse(ItemStack.EMPTY);
        check(h, !Drink.additives(apple).isEmpty() && p.getOffhandItem().isEmpty() && !Drink.filled(p.getMainHandItem()), "a dose foi para a maçã");
        victim.setItemInHand(InteractionHand.MAIN_HAND, apple);
        victim.startUsingItem(InteractionHand.MAIN_HAND);
        net.minecraftforge.event.ForgeEventFactory.onItemUseFinish(victim, apple.copy(), 0, apple.finishUsingItem(victim.level(), victim));
        check(h, victim.hasEffect(MobEffects.LUCK) && victim.hasEffect(MobEffects.FIRE_RESISTANCE), "sorte junto com os da maçã");
        // comprimido
        victim.removeAllEffects();
        both(p, tube(extract(MobEffects.NIGHT_VISION)), new ItemStack(Items.SUGAR, 2));
        ItemStack pill = p.getInventory().items.stream().filter(s -> s.is(Lab.PILL.get())).findFirst().orElse(ItemStack.EMPTY);
        check(h, !pill.isEmpty() && p.getOffhandItem().getCount() == 1, "açúcar e extrato viram comprimido");
        pill.finishUsingItem(victim.level(), victim);
        check(h, victim.hasEffect(MobEffects.NIGHT_VISION), "o comprimido faz efeito");
        // seringa com antídoto
        victim.addEffect(new MobEffectInstance(MobEffects.POISON, 600));
        both(p, new ItemStack(Lab.SYRINGE.get()), tube(Chemistry.antidote(List.of(MobEffects.POISON))));
        ItemStack syringe = p.getMainHandItem();
        check(h, syringe.getItem() instanceof SyringeItem && Drink.filled(syringe), "a seringa puxou");
        check(h, syringe.interactLivingEntity(p, victim, InteractionHand.MAIN_HAND).consumesAction() && victim.hasEffect(MobEffects.POISON), "começa a aplicar em alguém");
        p.getMainHandItem().finishUsingItem(h.getLevel(), p);
        check(h, !victim.hasEffect(MobEffects.POISON), "o antídoto tirou o veneno");
        ItemStack after = p.getMainHandItem();
        check(h, !Drink.filled(after) && LabService.sampleOf(after, p.getRandom()).dnaName().equals("Chem3"), "a seringa usada guarda o DNA");
        check(h, !Drink.filled(LabWork.discard(after)) && !Drink.dirty(LabWork.discard(after)), "a lixeira devolve limpa");
        check(h, LabWork.discard(new ItemStack(Items.DIAMOND)) == null, "a lixeira não come outras coisas");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void dropperRackAndCollector(GameTestHelper h) {
        ServerPlayer p = player(h, "Chem4");
        ItemStack poison = extract(MobEffects.POISON);
        both(p, new ItemStack(Lab.DROPPER.get()), tube(poison));
        check(h, DropperItem.drops(p.getMainHandItem()) == DropperItem.DROPS && !Drink.filled(p.getOffhandItem()), "puxou tudo do tubo");
        ItemStack slide = new ItemStack(Lab.SLIDE.get());
        check(h, SlideItem.load(slide, p.getMainHandItem(), p) && DropperItem.drops(p.getMainHandItem()) == DropperItem.DROPS - 1, "uma gota na lâmina");
        // suporte: cada furo guarda um tubo
        PlacedCassetteEntity rack = put(h, new ItemStack(Lab.TUBE_RACK.get()));
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, tube(poison));
        Vec3 hole = new Vec3((TubeRackItem.holeX(4) - 8) / 16, 0.2, 0);
        rack.interactAt(p, hole, InteractionHand.MAIN_HAND);
        rack.interact(p, InteractionHand.MAIN_HAND);
        check(h, Drink.filled(TubeRackItem.tubes(rack.stack()).get(4)) && p.getMainHandItem().isEmpty(), "entrou no furo clicado");
        rack.interactAt(p, hole, InteractionHand.MAIN_HAND);
        rack.interact(p, InteractionHand.MAIN_HAND);
        check(h, TubeRackItem.tubes(rack.stack()).get(4).isEmpty() && Drink.filled(p.getMainHandItem()), "saiu do mesmo furo");
        // coletor em garrafas, poções, baldes, jarra e comida
        for (ItemStack s : List.of(potion(Potions.HEALING), new ItemStack(Items.MILK_BUCKET), new ItemStack(Items.BREAD), new ItemStack(Items.HONEY_BOTTLE), tube(poison))) {
            SampleItem.Data d = LabService.sampleOf(s, p.getRandom());
            check(h, d != null && !d.liquids().isEmpty(), "coleta de " + s);
        }
        // bolo servido e água do mundo
        h.setBlock(new BlockPos(1, 2, 2), Blocks.CAKE);
        BlockPos cake = h.absolutePos(new BlockPos(1, 2, 2));
        both(p, new ItemStack(Items.AIR), ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.SAMPLE_COLLECTOR.get(), 2));
        p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(cake), Direction.UP, cake, false));
        ItemStack sample = p.getInventory().items.stream().filter(s -> s.is(ModItems.SAMPLE.get())).findFirst().orElse(ItemStack.EMPTY);
        check(h, !sample.isEmpty() && SampleItem.read(sample).source() == SampleItem.Source.DISH, "amostra do bolo");
        check(h, h.getLevel().getBlockState(cake).getValue(net.minecraft.world.level.block.CakeBlock.BITES) == 0, "sem comer o bolo");
        // passa do prazo
        long now = h.getLevel().getGameTime();
        check(h, !SampleItem.spoiled(sample, now + 24000) && SampleItem.spoiled(sample, now + 24000L * 21), "estraga depois de vinte dias");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void samplesRevealWhatTheyShare(GameTestHelper h) {
        ServerPlayer p = player(h, "Chem5");
        // alguém pôs veneno no pão: a amostra do pão e o extrato de uma poção conhecida têm a mesma fileira
        ItemStack bread = new ItemStack(Items.BREAD);
        Drink.dose(bread, extract(MobEffects.POISON), "x");
        ItemStack sample = new ItemStack(ModItems.SAMPLE.get());
        SampleItem.write(sample, LabService.sampleOf(bread, p.getRandom()));
        ItemStack known = tube(Chemistry.distill(tube(potion(Potions.POISON))));
        var a = Traces.of(sample);
        var b = Traces.of(known);
        int[] pairs = Traces.pairs(a, b);
        check(h, a.size() == 2 && b.size() == 1 && java.util.Arrays.stream(pairs).filter(x -> x > 0).count() == 1, "um composto em comum");
        check(h, b.get(0).whole() && b.get(0).compound(), "fervido, mostra tudo");
        var raw = Traces.of(potion(Potions.POISON));
        check(h, raw.stream().anyMatch(t -> t.compound() && !t.whole()), "crua, só metade das cores");
        check(h, java.util.Arrays.stream(Traces.pairs(Traces.of(new ItemStack(Items.BREAD)), b)).sum() == 0, "pão limpo não combina");
        check(h, java.util.Arrays.equals(Liquids.colorCode(Chemistry.key(Chemistry.extract(List.of(new MobEffectInstance(MobEffects.POISON, 33, 2))))),
                Chemistry.code(MobEffects.POISON)), "força e tempo não mudam o código");
        check(h, Traces.note(p, sample, known), "anota");
        ItemStack paper = p.getInventory().items.stream().filter(s -> s.is(ModItems.DOCUMENT.get())).findFirst().orElse(ItemStack.EMPTY);
        Document d = DocumentStorage.get(p.server).get(DocumentItem.documentId(paper));
        check(h, d != null && d.pages().get(0).layers.size() == 3, "folha com texto, desenho e conclusão");
        check(h, !Traces.note(p, new ItemStack(Items.STICK), known), "graveto não se compara");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void centrifugeShowsProgressAndTwinBooksPart(GameTestHelper h) {
        ServerPlayer p = player(h, "Chem6");
        h.setBlock(new BlockPos(1, 2, 1), Lab.CENTRIFUGE.get());
        var c = (CentrifugeBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(1, 2, 1)));
        check(h, c.percent() == -1, "parada, a tela fica apagada");
        p.setItemInHand(InteractionHand.MAIN_HAND, tube(extract(MobEffects.POISON, MobEffects.LUCK)));
        c.interact(p, InteractionHand.MAIN_HAND);
        check(h, c.percent() == 0, "começou do zero");
        for (int i = 0; i < CentrifugeBlockEntity.SPIN_TICKS / 2; i++) c.tick();
        check(h, c.percent() >= 49 && c.percent() <= 51, "na metade: " + c.percent());
        for (int i = 0; i < CentrifugeBlockEntity.SPIN_TICKS; i++) c.tick();
        check(h, c.percent() == 100 && c.output().size() == 2, "pronta, com um tubo de cada");
        // o mesmo livro clonado no criativo: cada item fica com os marcadores dele
        ItemStack book = new ItemStack(ModItems.REAL_BOOK.get());
        book.getOrCreateTagElement("closelook_book").putUUID("copy", UUID.randomUUID());
        RealBookItem.setBookmarks(book, 3);
        p.getInventory().clearContent();
        p.getInventory().setItem(0, book);
        p.getInventory().setItem(1, book.copy());
        check(h, RealBookItem.copyId(book) != null, "livro de teste válido");
        RealBookItem.separateTwins(p.getInventory(), p.level());
        ItemStack a = p.getInventory().getItem(0), b = p.getInventory().getItem(1);
        check(h, !RealBookItem.copyId(a).equals(RealBookItem.copyId(b)), "dois livros, dois exemplares");
        check(h, a.getTag().toString().contains("bookmarks") && !b.getTag().toString().contains("bookmarks"), "a cópia não herda marcadores");
        h.succeed();
    }

    /** Agitador: igual com igual fortalece até III, água enfraquece e alonga, e o resto mistura como sempre. */
    @GameTest(template = EMPTY)
    public static void stirrerChangesStrengthAndTime(GameTestHelper h) {
        BlockPos pos = new BlockPos(1, 2, 1);
        h.setBlock(pos, br.com.closelook.lab.Lab.STIRRER.get());
        var be = (br.com.closelook.lab.StirrerBlockEntity) h.getBlockEntity(pos);
        ServerPlayer p = player(h, "Agitadora");
        ItemStack speed = extract(MobEffects.MOVEMENT_SPEED);
        for (int i = 0; i < 3; i++) {
            p.setItemInHand(InteractionHand.MAIN_HAND, tube(speed));
            be.interact(p, InteractionHand.MAIN_HAND);
            check(h, !Drink.filled(p.getMainHandItem()), "o tubo " + i + " foi para o copo");
            if (i > 0) be.finish();
        }
        MobEffectInstance e = Chemistry.effects(be.content()).get(0);
        check(h, e.getAmplifier() == 2 && e.getDuration() == 600, "três tubos iguais dão força III: " + e);
        p.setItemInHand(InteractionHand.MAIN_HAND, tube(speed));
        be.interact(p, InteractionHand.MAIN_HAND);
        check(h, Drink.filled(p.getMainHandItem()) && be.percent() == 100, "passando de III, não gasta o tubo");
        p.setItemInHand(InteractionHand.MAIN_HAND, potion(Potions.WATER));
        be.interact(p, InteractionHand.MAIN_HAND);
        be.finish();
        e = Chemistry.effects(be.content()).get(0);
        check(h, p.getMainHandItem().is(Items.GLASS_BOTTLE) && e.getAmplifier() == 1 && e.getDuration() == 1200, "água: força II e o dobro do tempo: " + e);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TEST_TUBE.get()));
        be.interact(p, InteractionHand.MAIN_HAND);
        check(h, be.content().isEmpty() && kinds(Drink.contents(p.getMainHandItem())).contains(MobEffects.MOVEMENT_SPEED), "o tubo vazio recolhe");
        check(h, Chemistry.dilute(speed).isEmpty() && Chemistry.dilute(Chemistry.base()).isEmpty(), "no mais fraco, água não muda nada");
        check(h, Chemistry.kind(br.com.closelook.lab.StirrerBlockEntity.stir(Chemistry.base(), speed)) == Chemistry.Kind.ANTIDOTE, "base e extrato dão antídoto");
        h.succeed();
    }

    /** Prensa: tubo e açúcar rendem quatro; com corante, a cor é a do corante. Quebrada, devolve o que dá. */
    @GameTest(template = EMPTY)
    public static void pillPressMakesABatch(GameTestHelper h) {
        BlockPos pos = new BlockPos(1, 2, 1);
        h.setBlock(pos, br.com.closelook.lab.Lab.PILL_PRESS.get());
        var be = (br.com.closelook.lab.PillPressBlockEntity) h.getBlockEntity(pos);
        ServerPlayer p = player(h, "Prensadora");
        be.interact(p, InteractionHand.MAIN_HAND);
        check(h, be.progress() < 0, "vazia não prensa");
        for (ItemStack s : List.of(tube(potion(Potions.POISON)), tube(Chemistry.antidote(List.of(MobEffects.POISON))), new ItemStack(Items.SUGAR), new ItemStack(Items.RED_DYE), ItemStack.EMPTY)) {
            p.setItemInHand(InteractionHand.MAIN_HAND, s);
            be.interact(p, InteractionHand.MAIN_HAND);
            if (s.getItem() == ModItems.TEST_TUBE.get() && Drink.contents(s).is(Items.POTION) && !Chemistry.isChemical(Drink.contents(s))) check(h, be.product().isEmpty(), "sem ferver não entra");
        }
        check(h, be.progress() >= 0, "começou a prensar");
        be.finish();
        p.getInventory().clearContent();
        be.interact(p, InteractionHand.MAIN_HAND);
        ItemStack pills = p.getInventory().items.stream().filter(s -> s.is(Lab.PILL.get())).findFirst().orElse(ItemStack.EMPTY);
        check(h, pills.getCount() == 4 && PillItem.dye(pills) != -1, "quatro comprimidos pintados: " + pills);
        p.addEffect(new MobEffectInstance(MobEffects.POISON, 600));
        pills.getItem().finishUsingItem(pills, h.getLevel(), p);
        check(h, !p.hasEffect(MobEffects.POISON) && be.output().isEmpty(), "o comprimido cura");
        h.succeed();
    }

    /** Frasco, caixinha e xarope: enchem, têm rótulo, contam as doses do dia e não aceitam mistura. */
    @GameTest(template = EMPTY)
    public static void medicinePackagesKeepDosesAndLabel(GameTestHelper h) {
        ServerPlayer p = player(h, "Farmacêutica");
        ItemStack pill = new ItemStack(Lab.PILL.get(), 40), other = new ItemStack(Lab.PILL.get());
        Drink.fill(pill, Chemistry.antidote(List.of(MobEffects.POISON)));
        Drink.fill(other, extract(MobEffects.POISON));
        p.getInventory().clearContent();
        both(p, new ItemStack(Lab.PILL_BOTTLE.get(), 3), pill);
        ItemStack bottle = p.getMainHandItem();
        check(h, MedicineItem.count(bottle) == 32 && bottle.getCount() == 1 && p.getOffhandItem().getCount() == 8, "cabem 32 e sobram 8: " + MedicineItem.count(bottle));
        check(h, p.getInventory().countItem(Lab.PILL_BOTTLE.get()) == 3, "os outros frascos continuam vazios no inventário");
        check(h, MedicineItem.put(bottle, other) == 0, "um tipo por frasco");
        MedicineItem.setLabel(bottle, MedicineItem.Label.load(new MedicineItem.Label("Ana\n§cPaula", "Antiveneno", "1 comprimido", 99, "Dra. Lu", "x".repeat(200), 0).save()), p.getRandom());
        var l = MedicineItem.label(bottle);
        check(h, l.patient().equals("AnacPaula") && l.perDay() == 12 && l.note().length() == 64 && l.serial() >= 100000, "rótulo limpo e dentro dos limites: " + l);
        MedicineItem.setLabel(bottle, new MedicineItem.Label("Ana", "Antiveneno", "1 comprimido", 2, "", "", 0), p.getRandom());
        check(h, MedicineItem.label(bottle).serial() == l.serial(), "o número da receita não muda");
        p.addEffect(new MobEffectInstance(MobEffects.POISON, 600));
        MedicineItem.take(bottle, p);
        MedicineItem.take(bottle, p);
        check(h, !p.hasEffect(MobEffects.POISON) && !p.hasEffect(MobEffects.CONFUSION) && MedicineItem.count(bottle) == 30, "duas doses: cura e nada mais");
        MedicineItem.take(bottle, p);
        check(h, p.hasEffect(MobEffects.CONFUSION), "a terceira do dia passa do rótulo");
        check(h, MedicineItem.today(bottle, h.getLevel().getDayTime() / 24000 + 1) == 0, "no outro dia a conta recomeça");
        check(h, StripTest.substances(bottle).size() == 1 && br.com.closelook.core.LabService.sampleOf(bottle, p.getRandom()) != null, "dá para testar o que há dentro");
        int before = MedicineItem.count(bottle);
        check(h, MedicineItem.takeOut(bottle).is(Lab.PILL.get()) && MedicineItem.count(bottle) == before - 1, "tira um");

        both(p, new ItemStack(Lab.SYRUP_BOTTLE.get()), tube(extract(MobEffects.REGENERATION)));
        ItemStack syrup = p.getMainHandItem();
        check(h, MedicineItem.count(syrup) == 4 && !Drink.filled(p.getOffhandItem()), "um tubo, quatro doses");
        for (int i = 0; i < 4; i++) MedicineItem.take(syrup, p);
        check(h, p.hasEffect(MobEffects.REGENERATION) && MedicineItem.count(syrup) == 0 && MedicineItem.pill(syrup).isEmpty(), "toma até acabar");

        var placed = put(h, new ItemStack(Lab.MEDICINE_BOX.get()));
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, pill.copyWithCount(5));
        placed.interact(p, InteractionHand.MAIN_HAND);
        check(h, MedicineItem.count(placed.stack()) == 5 && p.getMainHandItem().isEmpty(), "enche na mesa");
        p.setShiftKeyDown(true);
        placed.interact(p, InteractionHand.MAIN_HAND);
        p.setShiftKeyDown(false);
        check(h, MedicineItem.count(placed.stack()) == 4 && p.getMainHandItem().is(Lab.PILL.get()), "agachado tira um");
        h.succeed();
    }

    /** O guia médico tem receita, fica deitado na mesa e entra na estante. */
    @GameTest(template = EMPTY)
    public static void medicalGuideIsCraftableAndPlaceable(GameTestHelper h) {
        var r = h.getLevel().getRecipeManager().byKey(CloseLook.id("medical_guide")).orElse(null);
        ItemStack made = r == null ? ItemStack.EMPTY : r.getResultItem(h.getLevel().registryAccess());
        check(h, made.is(Lab.MEDICAL_GUIDE.get()), "receita: " + made);
        check(h, br.com.closelook.entity.PlacedCassetteEntity.placeable(made), "vai na mesa");
        check(h, made.is(net.minecraft.tags.ItemTags.create(CloseLook.id("shelf_books"))), "vai na estante");
        h.succeed();
    }

    /** Um nome cujo sangue é deste tipo. */
    private static String named(br.com.closelook.lab.BloodType t) {
        for (int i = 0; i < 5000; i++) if (br.com.closelook.lab.BloodType.of("Sangue" + i) == t) return "Sangue" + i;
        throw new IllegalStateException();
    }

    private static ItemStack bloodOf(GameTestHelper h, ServerPlayer from) {
        ItemStack s = new ItemStack(Lab.SYRINGE.get());
        from.setItemInHand(InteractionHand.MAIN_HAND, s);
        SyringeItem.draw(from, InteractionHand.MAIN_HAND, from);
        return from.getMainHandItem();
    }

    @GameTest(template = EMPTY)
    public static void transfusionDependsOnBloodType(GameTestHelper h) {
        ServerPlayer o = player(h, named(br.com.closelook.lab.BloodType.O)), b = player(h, named(br.com.closelook.lab.BloodType.B));
        ServerPlayer a = player(h, named(br.com.closelook.lab.BloodType.A));
        a.setHealth(10);
        SyringeItem.inject(bloodOf(h, o), a);
        check(h, a.hasEffect(MobEffects.REGENERATION) && !a.hasEffect(MobEffects.POISON) && a.getHealth() > 10, "O serve para A");
        a.removeAllEffects();
        b.addEffect(new MobEffectInstance(MobEffects.GLOWING, 600));
        SyringeItem.inject(bloodOf(h, b), a);
        check(h, a.hasEffect(MobEffects.POISON) && a.hasEffect(MobEffects.WEAKNESS), "B em A é rejeitado");
        check(h, a.hasEffect(MobEffects.GLOWING), "o que havia no sangue vai junto");
        h.succeed();
    }

    /** Sangue da seringa, passando pelo tubo, chega à lâmina como sangue da pessoa, com DNA. */
    @GameTest(template = EMPTY)
    public static void bloodThroughTubeIsDnaOnTheSlide(GameTestHelper h) {
        ServerPlayer p = player(h, "Sangria");
        p.addEffect(new MobEffectInstance(MobEffects.HUNGER, 600));
        ItemStack syringe = bloodOf(h, p), slide = new ItemStack(Lab.SLIDE.get());
        ItemStack viaTube = tube(Drink.contents(syringe));
        check(h, SlideItem.load(slide, viaTube, p), "pinga do tubo");
        var d = SlideItem.sample(slide);
        check(h, d != null && d.blood() && d.dnaName().equals("Sangria"), "é sangue, com o DNA: " + d);
        check(h, br.com.closelook.lab.MicroscopeBlockEntity.symptoms(slide).contains(MobEffects.HUNGER), "o que havia no sangue continua visível");
        ItemStack direct = new ItemStack(Lab.SLIDE.get());
        check(h, SlideItem.load(direct, syringe, p) && SlideItem.sample(direct).blood(), "direto da seringa também");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void stackedSlidesComeApart(GameTestHelper h) {
        ServerPlayer p = player(h, "Laminas");
        ItemStack pile = new ItemStack(Lab.SLIDE.get()), top = new ItemStack(Lab.SLIDE.get());
        SlideItem.load(top, tube(extract(MobEffects.POISON)), p);
        check(h, SlideItem.pileUp(pile, top, 5) && SlideItem.stacked(pile).size() == 1, "empilha");
        both(p, pile, ItemStack.EMPTY);
        int slides = 0, loaded = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.is(Lab.SLIDE.get())) continue;
            slides += s.getCount();
            check(h, SlideItem.stacked(s).isEmpty(), "nenhuma continua em cima de outra");
            if (!SlideItem.isEmpty(s)) loaded++;
        }
        check(h, slides == 2 && loaded >= 1, "duas separadas, com o que tinham: " + slides + "/" + loaded);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void syrupTakesLiquidsAndBoxTakesPills(GameTestHelper h) {
        ServerPlayer p = player(h, "Farmacia");
        ItemStack pill = new ItemStack(Lab.PILL.get()), syrup = new ItemStack(Lab.SYRUP_BOTTLE.get()), box = new ItemStack(Lab.MEDICINE_BOX.get());
        Drink.fill(pill, extract(MobEffects.POISON));
        check(h, !MedicineItem.fill(p, syrup, pill.copy()) && MedicineItem.count(syrup) == 0, "xarope recusa comprimido");
        check(h, MedicineItem.fill(p, syrup, tube(extract(MobEffects.POISON))) && MedicineItem.count(syrup) == MedicineItem.DOSES_PER_TUBE, "xarope aceita líquido");
        check(h, !MedicineItem.fill(p, box, tube(extract(MobEffects.POISON))) && MedicineItem.count(box) == 0, "caixinha recusa líquido");
        check(h, MedicineItem.fill(p, box, pill.copy()) && MedicineItem.count(box) == 1, "caixinha aceita comprimido");
        for (var i : List.of(Lab.PILL_BOTTLE.get(), Lab.MEDICINE_BOX.get(), Lab.SYRUP_BOTTLE.get())) {
            ItemStack dyed = net.minecraft.world.item.DyeableLeatherItem.dyeArmor(new ItemStack(i), List.of((net.minecraft.world.item.DyeItem) Items.GREEN_DYE));
            check(h, !dyed.isEmpty() && i.getColor(dyed) != i.getColor(new ItemStack(i)), "tinge " + i);
            check(h, new ItemStack(i).is(net.minecraft.tags.ItemTags.create(new net.minecraft.resources.ResourceLocation("minecraft", "dyeable"))) || dyed.hasTag(), "aceita corante");
        }
        int poison = Chemistry.antidoteColor(List.of(MobEffects.POISON)), speed = Chemistry.antidoteColor(List.of(MobEffects.MOVEMENT_SPEED)), wither = Chemistry.antidoteColor(List.of(MobEffects.WITHER));
        check(h, poison != speed && speed != wither && poison != wither, "cada antídoto com a sua cor");
        h.succeed();
    }

    /** O vírus inteiro: montar, colher, infectar, passar pelo sangue, curar e vacinar. */
    @GameTest(template = EMPTY)
    public static void virusSpreadsHealsAndVaccinates(GameTestHelper h) {
        ServerPlayer p = player(h, "Virologista"), ill = player(h, "Paciente"), safe = player(h, "Vacinado");
        BlockPos at = new BlockPos(1, 2, 1);
        h.setBlock(at, Lab.MICROSCOPE.get());
        var m = (br.com.closelook.lab.MicroscopeBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(at));
        ItemStack slide = new ItemStack(Lab.SLIDE.get());
        SlideItem.load(slide, tube(extract(MobEffects.HUNGER)), p);
        p.setItemInHand(InteractionHand.MAIN_HAND, slide);
        m.interact(p, InteractionHand.MAIN_HAND);
        check(h, !m.slide().isEmpty(), "lâmina no microscópio");
        int c = br.com.closelook.lab.MicroscopeBlockEntity.palette(m.slide()).iterator().next();
        var wanted = new br.com.closelook.lab.Virus("Teste", br.com.closelook.lab.Virus.Shape.SPHERE, c, c, c, 12, 4, "");
        check(h, m.build(p, wanted), "monta");
        p.getInventory().clearContent();
        check(h, !m.collect(p), "sem tubo não colhe");
        p.getInventory().add(new ItemStack(ModItems.TEST_TUBE.get()));
        check(h, m.collect(p), "colhe");
        ItemStack culture = ItemStack.EMPTY;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (Drink.filled(p.getInventory().getItem(i))) culture = Drink.contents(p.getInventory().getItem(i));
        var v = Chemistry.virus(culture);
        check(h, v != null && Chemistry.kind(culture) == Chemistry.Kind.CULTURE, "tubo com a cultura");
        for (ServerPlayer x : List.of(ill, safe)) {
            x.getPersistentData().remove("closelook_infections");
            x.getPersistentData().getCompound("PlayerPersisted").remove("closelook_immune");
        }
        ItemStack vaccine = Chemistry.mix(culture, Chemistry.base()).result();
        check(h, Chemistry.kind(vaccine) == Chemistry.Kind.VACCINE, "cultura e base: vacina");
        Chemistry.apply(safe, vaccine);
        Chemistry.apply(safe, culture);
        check(h, br.com.closelook.lab.Infection.in(safe) == null, "vacinado não pega");
        Chemistry.apply(ill, culture);
        check(h, br.com.closelook.lab.Infection.in(ill) != null && !ill.hasEffect(MobEffects.HUNGER), "pega, ainda sem sintoma");
        for (int i = 0; i <= br.com.closelook.lab.Infection.incubation(v); i++) br.com.closelook.lab.Infection.second(ill);
        check(h, ill.hasEffect(MobEffects.HUNGER), "passada a incubação, vêm os sintomas");
        check(h, Chemistry.virus(Chemistry.blood(ill)) != null, "o sangue leva o vírus");
        ItemStack cure = Chemistry.antidote(List.of(MobEffects.HUNGER));
        int doses = br.com.closelook.lab.Infection.doses(v);
        for (int i = 0; i < doses; i++) {
            check(h, br.com.closelook.lab.Infection.in(ill) != null, "ainda doente antes da dose " + (i + 1));
            Chemistry.apply(ill, cure);
        }
        check(h, br.com.closelook.lab.Infection.in(ill) == null && br.com.closelook.lab.Infection.immune(ill, v), "curado e imune");
        h.succeed();
    }
}
