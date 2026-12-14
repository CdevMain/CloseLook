package br.com.bobeffects.gametest;

import br.com.bobeffects.Disease;
import br.com.bobeffects.Diseases;
import br.com.bobeffects.When;
import br.com.bobeffects.BobEffects;
import br.com.bobeffects.BobEvents;
import br.com.bobeffects.CigaretteItem;
import br.com.bobeffects.Drinks;
import br.com.bobeffects.GlassesItem;
import br.com.bobeffects.Habits;
import br.com.bobeffects.MistBushBlock;
import br.com.bobeffects.RollingPaperItem;
import br.com.bobeffects.Substance;
import br.com.bobeffects.Symptom;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(BobEffects.MODID)
@PrefixGameTestTemplate(false)
public final class BobGameTests {
    private static final String NS = "closelook", EMPTY = "empty";

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    private static Player player(GameTestHelper h) {
        Player p = h.makeMockPlayer();
        var at = h.absolutePos(new net.minecraft.core.BlockPos(1, 2, 1));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return p;
    }

    private static MobEffectInstance effect(Player p, Symptom s) {
        return p.getEffect(BobEffects.EFFECTS.get(s).get());
    }

    private static int disease(GameTestHelper h, int slot, String name, boolean progressive, br.com.bobeffects.Disease.Span span, int minutes, ItemStack cure, String... effects) {
        var parts = new java.util.ArrayList<br.com.bobeffects.Disease.Part>();
        for (String e : effects) parts.add(new br.com.bobeffects.Disease.Part(new net.minecraft.resources.ResourceLocation(e), 0));
        br.com.bobeffects.Diseases.set(h.getLevel().getServer(), slot, new br.com.bobeffects.Disease(name, new byte[256], parts, progressive, span, minutes, br.com.bobeffects.Disease.Sound.NORMAL, cure));
        return slot;
    }

    private static void years(Player p, int seconds) {
        for (int i = 0; i < seconds; i++) br.com.bobeffects.Diseases.tick(p);
    }

    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void diseaseProgressesAndAnyItemMayCure(GameTestHelper h) {
        int d = disease(h, 0, "Gripe da Neblina", true, br.com.bobeffects.Disease.Span.PERMANENT, 1, new ItemStack(Items.GOLDEN_CARROT), "minecraft:weakness", "minecraft:hunger", "minecraft:slowness");
        var ill = br.com.bobeffects.Diseases.effect(d);
        Player p = player(h);
        // por qualquer caminho e com qualquer duração, vira a doença inteira
        p.addEffect(new MobEffectInstance(ill, 40));
        years(p, 1);
        check(h, p.getEffect(ill).isInfiniteDuration() && !ill.getDisplayName().getString().contains("Gripe"), "fixa, e sem dizer o nome");
        var weak = net.minecraft.world.effect.MobEffects.WEAKNESS;
        var slow = net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN;
        check(h, p.hasEffect(weak) && !p.hasEffect(slow), "no começo, só o primeiro efeito");
        years(p, 60);
        check(h, p.hasEffect(slow) && p.getEffect(weak).getAmplifier() == 2, "no auge, todos e mais fortes: " + p.getActiveEffects());
        p.curePotionEffects(new ItemStack(Items.MILK_BUCKET));
        br.com.bobeffects.Diseases.consumed(p, new ItemStack(Items.CARROT));
        check(h, p.hasEffect(ill), "leite e outra comida não curam");
        net.minecraftforge.event.ForgeEventFactory.onItemUseFinish(p, new ItemStack(Items.GOLDEN_CARROT), 0, ItemStack.EMPTY);
        check(h, !p.hasEffect(ill), "a cura escolhida cura");
        h.runAfterDelay(3, () -> {
            check(h, !p.hasEffect(weak) && !p.hasEffect(slow), "e os efeitos dela vão embora");
            h.succeed();
        });
    }

    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void incurableStaysUntilAdminAndReturnsAfterDeath(GameTestHelper h) {
        int d = disease(h, 1, "Vírus", false, br.com.bobeffects.Disease.Span.INCURABLE, 5, new ItemStack(Items.APPLE), "minecraft:weakness");
        var ill = br.com.bobeffects.Diseases.effect(d);
        Player p = player(h);
        check(h, br.com.bobeffects.Diseases.infect(p, d), "pega");
        p.removeAllEffects();
        br.com.bobeffects.Diseases.consumed(p, new ItemStack(Items.APPLE));
        check(h, p.hasEffect(ill), "nada tira");
        Player q = player(h);
        q.getPersistentData().put(Player.PERSISTED_NBT_TAG, p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).copy());
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(q, false));
        check(h, q.hasEffect(ill), "volta depois da morte");
        check(h, br.com.bobeffects.Diseases.cure(p, d) && !p.hasEffect(ill), "a administração tira");
        br.com.bobeffects.Diseases.set(h.getLevel().getServer(), d, null);
        years(q, 1);
        check(h, !q.hasEffect(ill), "doença apagada: o doente melhora");
        h.succeed();
    }

    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void bloodOfTheSickLeadsToTheAntidote(GameTestHelper h) {
        int d = disease(h, 2, "Febre Roxa", false, br.com.bobeffects.Disease.Span.PERMANENT, 5, ItemStack.EMPTY, "minecraft:weakness");
        var ill = br.com.bobeffects.Diseases.effect(d);
        Player p = player(h);
        br.com.bobeffects.Diseases.infect(p, d);
        ItemStack tube = new ItemStack(br.com.closelook.registry.ModItems.TEST_TUBE.get());
        br.com.closelook.world.Drink.fill(tube, br.com.closelook.lab.Chemistry.blood(p));
        ItemStack extract = br.com.closelook.lab.Chemistry.distill(tube);
        ItemStack found = ItemStack.EMPTY;
        br.com.closelook.world.Drink.fill(tube, extract);
        for (ItemStack t : br.com.closelook.lab.Chemistry.split(tube)) {
            ItemStack in = br.com.closelook.world.Drink.contents(t);
            if (br.com.closelook.lab.Chemistry.effects(in).get(0).getEffect() == ill) found = in;
        }
        check(h, !found.isEmpty() && !found.getHoverName().getString().contains("Febre Roxa"), "a centrífuga separa a doença, sem dizer o nome: " + found.getHoverName().getString());
        var mix = br.com.closelook.lab.Chemistry.mix(found, br.com.closelook.lab.Chemistry.base());
        check(h, br.com.closelook.lab.Chemistry.cures(mix.result()).contains(ill), "com a base, sai o antídoto");
        br.com.closelook.lab.Chemistry.apply(p, mix.result());
        check(h, !p.hasEffect(ill), "e ele cura");
        h.succeed();
    }

    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void diseaseDataIsCleaned(GameTestHelper h) {
        var t = new net.minecraft.nbt.CompoundTag();
        check(h, br.com.bobeffects.Disease.load(t) == null, "sem nome não existe");
        t.putString("name", "  Peste%s\n muito comprida para caber em qualquer lugar  ");
        t.putByteArray("icon", new byte[]{99, -5});
        t.putInt("minutes", -3);
        var l = new net.minecraft.nbt.ListTag();
        for (String id : new String[]{"minecraft:speed", "minecraft:speed", "minecraft:instant_damage", "bobeffects:disease_3", "não é id", "modfora:coisa"}) {
            var x = new net.minecraft.nbt.CompoundTag();
            x.putString("id", id);
            x.putInt("lv", 50);
            l.add(x);
        }
        t.put("parts", l);
        var d = br.com.bobeffects.Disease.load(t);
        check(h, d.name().length() <= 32 && !d.name().contains("%") && d.icon().length == 256 && d.minutes() == 1, "nome, desenho e minutos consertados");
        check(h, d.parts().size() == 2 && d.parts().get(0).level() == 4 && d.parts().get(1).get() == null, "sem repetido, instantâneo nem outra doença: " + d.parts());
        var again = br.com.bobeffects.Disease.load(d.save());
        check(h, again.name().equals(d.name()) && again.parts().equals(d.parts()) && again.span() == d.span(), "salva e lê igual");
        h.succeed();
    }

    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void tagsBecomeSymptomsAndGlassesFixMyopia(GameTestHelper h) {
        Player p = player(h);
        for (Symptom s : Symptom.values()) {
            p.addTag(s.id);
            BobEvents.tags(p);
            check(h, effect(p, s) != null && effect(p, s).isInfiniteDuration() && s.felt(p) == 0.5f, s + " pela etiqueta");
            p.addTag(s.id + "_3");
            BobEvents.tags(p);
            check(h, effect(p, s).getAmplifier() == 2 && s.felt(p) == 1, s + " mais forte");
            p.removeTag(s.id + "_3");
            BobEvents.tags(p);
            check(h, effect(p, s).getAmplifier() == 0, s + " volta ao grau 1");
        }
        p.curePotionEffects(new ItemStack(Items.MILK_BUCKET));
        check(h, effect(p, Symptom.MYOPIA) != null && effect(p, Symptom.FEVER) == null, "leite passa a febre, não a miopia");
        BobEvents.tags(p);
        check(h, effect(p, Symptom.FEVER) != null, "com a etiqueta a febre volta");
        // óculos: clique direito põe, e a vista fica boa
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BobEffects.GLASSES.get()));
        p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
        check(h, GlassesItem.wearing(p), "no rosto");
        check(h, Symptom.MYOPIA.felt(p) == 0 && Symptom.FEVER.felt(p) > 0, "corrige só a miopia");
        p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        check(h, Symptom.MYOPIA.felt(p) > 0, "sem óculos embaça de novo");
        for (Symptom s : Symptom.values()) p.removeTag(s.id);
        BobEvents.tags(p);
        check(h, p.getActiveEffects().isEmpty(), "sem etiquetas, tudo normal");
        // o que veio de poção não some por falta de etiqueta
        p.addEffect(new MobEffectInstance(BobEffects.EFFECTS.get(Symptom.PAIN).get(), 200));
        BobEvents.tags(p);
        check(h, effect(p, Symptom.PAIN) != null, "poção fica");
        h.succeed();
    }

    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void drinksFollowTheirChanceAndResistance(GameTestHelper h) {
        Player p = player(h);
        var server = h.getLevel().getServer();
        Drinks d = Drinks.get(server);
        var rules = br.com.closelook.api.DrinkRules.active();
        check(h, rules != null && rules.drinks(server).contains("closelook:whisky") && rules.drinks(server).contains("minecraft:milk_bucket"), "bebidas no painel");
        check(h, d.rule("closelook:vodka").chance() > d.rule("closelook:beer").chance() && d.rule("minecraft:honey_bottle").chance() == 0, "padrões");
        check(h, d.rule("outro:plum_wine").chance() > 0 && d.rule("outro:ginger_tea").chance() == 0, "álcool de outros mods pela palavra inteira");
        var gin = br.com.closelook.item.LiquorItem.Liquor.GIN;
        d.set("closelook:gin", new Drinks.Rule(0, 1, ""));
        for (int i = 0; i < 50; i++) br.com.closelook.item.LiquorItem.drink(p, gin);
        check(h, p.getActiveEffects().isEmpty(), "0% nunca");
        d.set("closelook:gin", new Drinks.Rule(100, 1, "fever"));
        // pelo copo, como no jogo
        ItemStack cup = new ItemStack(br.com.closelook.registry.ModItems.DRINKWARE.get(br.com.closelook.item.DrinkwareItem.Kind.GLASS).get());
        br.com.closelook.world.Drink.fill(cup, new ItemStack(br.com.closelook.registry.ModItems.LIQUOR.get(gin).get()));
        br.com.closelook.item.DrinkwareItem.drink(p, cup);
        check(h, effect(p, Symptom.DRUNK) != null && effect(p, Symptom.DRUNK).getAmplifier() == 0 && effect(p, Symptom.FEVER) != null, "100% sempre, com o que vem junto");
        int first = effect(p, Symptom.DRUNK).getDuration();
        br.com.closelook.item.LiquorItem.drink(p, gin);
        br.com.closelook.item.LiquorItem.drink(p, gin);
        br.com.closelook.item.LiquorItem.drink(p, gin);
        check(h, effect(p, Symptom.DRUNK).getAmplifier() == 2 && effect(p, Symptom.DRUNK).getDuration() > first, "bebendo mais, piora");
        p.addTag(Drinks.RESISTANCE);
        BobEvents.tags(p);
        check(h, effect(p, Symptom.DRUNK) == null, "resistente fica sóbrio");
        p.removeAllEffects();
        br.com.closelook.item.LiquorItem.drink(p, gin);
        check(h, p.getActiveEffects().isEmpty(), "resistente não sente");
        p.removeTag(Drinks.RESISTANCE);
        d.set("closelook:gin", new Drinks.Rule(50, 1, ""));
        int drunk = 0;
        for (int i = 0; i < 400; i++) {
            br.com.closelook.item.LiquorItem.drink(p, gin);
            if (p.removeEffect(BobEffects.EFFECTS.get(Symptom.DRUNK).get())) drunk++;
        }
        check(h, drunk > 130 && drunk < 270, "metade das vezes: " + drunk + " de 400");
        // bebida tomada direto da mão (de outro mod ou do jogo)
        d.set("minecraft:milk_bucket", new Drinks.Rule(100, 2, ""));
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Finish(p, new ItemStack(Items.MILK_BUCKET), 0, new ItemStack(Items.BUCKET)));
        check(h, effect(p, Symptom.DRUNK) != null, "bebida da mão");
        var again = new net.minecraft.nbt.CompoundTag();
        check(h, d.save(again).getCompound("minecraft:milk_bucket").getInt("chance") == 100, "fica salvo no mundo");
        d.set("minecraft:milk_bucket", null);
        d.set("closelook:gin", null);
        check(h, d.rule("closelook:gin").chance() == 60 && d.rule("minecraft:milk_bucket").chance() == 0, "volta ao padrão");
        h.succeed();
    }

    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void habitGrowsFadesAndEndsInWithdrawal(GameTestHelper h) {
        Player p = player(h);
        // um cigarro só, e muito tempo depois outro: nada
        Habits.use(p, Substance.LEAF, 12);
        for (int i = 0; i < 60 * 15; i++) Habits.tick(p);
        check(h, Habits.level(p, Substance.LEAF) == 0 && !Habits.hooked(p, Substance.LEAF), "com tempo entre um e outro, não vicia");
        for (int i = 0; i < 5; i++) Habits.use(p, Substance.LEAF, 12);
        Habits.tick(p);
        check(h, Habits.hooked(p, Substance.LEAF), "muitos seguidos, vicia");
        // balinha e cristal viciam muito mais rápido, comidos de verdade
        for (var pair : java.util.Map.of(Substance.CANDY, BobEffects.CANDY, Substance.CRYSTAL, BobEffects.CRYSTAL).entrySet()) {
            for (int i = 0; i < 2; i++) new ItemStack(pair.getValue().get()).finishUsingItem(p.level(), p);
            Habits.tick(p);
            check(h, Habits.hooked(p, pair.getKey()), pair.getKey() + " com dois");
        }
        check(h, effect(p, Symptom.EUPHORIA) != null && effect(p, Symptom.HALLUCINATION) != null, "fazem efeito");
        check(h, Habits.stage(0, 60) == 0 && Habits.stage(20 * 60 * 10, 60) == 1 && Habits.stage(20 * 60 * 13, 60) == 2 && Habits.stage(20 * 60 * 20, 60) == 3, "a falta piora");
        check(h, Habits.stage(20 * 60 * 5, 100) == 1 && Habits.stage(20 * 60 * 5, 50) == 0, "quem usa mais aguenta menos");
        // leite não cura; usar de novo alivia
        p.curePotionEffects(new ItemStack(Items.MILK_BUCKET));
        check(h, Habits.hooked(p, Substance.LEAF), "leite não cura vício");
        Habits.withdraw(p, Substance.LEAF, 1);
        check(h, effect(p, Symptom.CHILLS) != null, "vontade dá calafrio");
        Habits.use(p, Substance.LEAF, 3);
        check(h, effect(p, Symptom.CHILLS) == null, "usar alivia");
        for (int i = 0; i < 60; i++) Habits.withdraw(p, Substance.LEAF, 3);
        check(h, effect(p, Symptom.PANIC) != null && effect(p, Symptom.PAIN) != null && effect(p, Symptom.FAINTNESS) != null && p.getFoodData().getFoodLevel() < 20, "crise completa");
        // calmante alivia a dor e o pânico
        float before = Symptom.PANIC.felt(p);
        p.addEffect(new MobEffectInstance(BobEffects.EFFECTS.get(Symptom.CALM).get(), 200));
        check(h, Symptom.PANIC.felt(p) < before, "calmante alivia");
        // sem usar por bastante tempo, passa sozinho
        Habits.set(p, Substance.LEAF, 12);
        for (int i = 0; i < 60 * 3; i++) Habits.tick(p);
        check(h, !Habits.hooked(p, Substance.LEAF) && Habits.level(p, Substance.LEAF) == 0, "passa com o tempo");
        // quem renasce continua dependente
        p.removeAllEffects();
        Habits.restore(p);
        Habits.tick(p);
        check(h, Habits.hooked(p, Substance.CANDY), "morrer não cura");
        p.addTag(Habits.RESISTANCE);
        Habits.tick(p);
        Habits.use(p, Substance.CANDY, 100);
        Habits.tick(p);
        check(h, !Habits.hooked(p, Substance.CANDY) && !Habits.hooked(p, Substance.CRYSTAL), "etiqueta de resistência");
        h.succeed();
    }

    private static ItemStack tube(ItemStack in) {
        ItemStack t = new ItemStack(br.com.closelook.registry.ModItems.TEST_TUBE.get());
        br.com.closelook.world.Drink.fill(t, in);
        return t;
    }

    private static ItemStack boil(ItemStack in) {
        return br.com.closelook.lab.Chemistry.distill(tube(in));
    }

    /** Da folha ao cristal, e do sangue ao antídoto, com a química do Close Look. */
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void leafBecomesDrugsAndBloodBecomesCure(GameTestHelper h) {
        Player p = player(h);
        var calm = BobEffects.EFFECTS.get(Symptom.CALM).get();
        ItemStack calmTube = boil(new ItemStack(BobEffects.MISTLEAF.get()));
        check(h, br.com.closelook.lab.Chemistry.effects(calmTube).get(0).getEffect() == calm, "folha fervida: calmante");
        ItemStack candyTube = boil(calmTube), crystalTube = boil(candyTube);
        check(h, br.com.closelook.lab.Chemistry.effects(candyTube).get(0).getEffect() == BobEffects.EFFECTS.get(Symptom.EUPHORIA).get()
                && br.com.closelook.lab.Chemistry.effects(crystalTube).get(0).getEffect() == BobEffects.EFFECTS.get(Symptom.HALLUCINATION).get(), "ferver de novo muda");
        ItemStack a = tube(candyTube), b = tube(crystalTube), c = tube(calmTube);
        br.com.closelook.lab.LabWork.press(p, a, new ItemStack(Items.SUGAR));
        br.com.closelook.lab.LabWork.press(p, b, new ItemStack(Items.AMETHYST_SHARD));
        br.com.closelook.lab.LabWork.press(p, c, new ItemStack(Items.SUGAR));
        check(h, p.getInventory().countItem(BobEffects.CANDY.get()) == 4 && p.getInventory().countItem(BobEffects.CRYSTAL.get()) == 2
                && p.getInventory().countItem(br.com.closelook.lab.Lab.PILL.get()) == 1, "balinha, cristal e remédio");
        // remédio também vicia, por injeção
        ItemStack medicine = br.com.closelook.lab.Chemistry.extract(java.util.List.of(new MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, 100)));
        for (int i = 0; i < 4; i++) {
            ItemStack syringe = new ItemStack(br.com.closelook.lab.Lab.SYRINGE.get());
            br.com.closelook.world.Drink.fill(syringe, medicine);
            br.com.closelook.lab.SyringeItem.inject(syringe, p);
        }
        Habits.set(p, Substance.LEAF, 80);
        Habits.tick(p);
        check(h, Habits.hooked(p, Substance.MEDICINE), "injeções seguidas viciam");
        p.removeEffect(net.minecraft.world.effect.MobEffects.REGENERATION);
        // sangue: outra pessoa colhe, e as cores batem com as da folha
        Player doctor = player(h);
        doctor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(br.com.closelook.lab.Lab.SYRINGE.get()));
        br.com.closelook.lab.SyringeItem.draw(doctor, InteractionHand.MAIN_HAND, p);
        ItemStack drawn = br.com.closelook.world.Drink.contents(doctor.getMainHandItem());
        check(h, br.com.closelook.lab.Chemistry.donor(drawn).equals(p.getName().getString()), "sangue com dono");
        var data = br.com.closelook.core.LabService.sampleOf(doctor.getMainHandItem(), h.getLevel().random);
        check(h, data != null && data.dnaName().equals(p.getName().getString()), "a amostra tem o DNA");
        int[] leaf = br.com.closelook.lab.Chemistry.code(calm);
        check(h, br.com.closelook.lab.Chemistry.compounds(data.liquids().get(0).key()).stream().anyMatch(x -> java.util.Arrays.equals(x, leaf)), "mesma fileira da folha");
        check(h, br.com.closelook.lab.Chemistry.effects(drawn).stream().anyMatch(x -> x.getEffect() == net.minecraft.world.effect.MobEffects.REGENERATION), "rastro do remédio");
        // seringa para o tubo, ferver, separar e juntar com a base
        doctor.setItemInHand(InteractionHand.OFF_HAND, doctor.getMainHandItem().copy());
        doctor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(br.com.closelook.registry.ModItems.TEST_TUBE.get()));
        doctor.getMainHandItem().use(doctor.level(), doctor, InteractionHand.MAIN_HAND);
        ItemStack vessel = doctor.getMainHandItem();
        check(h, !br.com.closelook.lab.Chemistry.donor(br.com.closelook.world.Drink.contents(vessel)).isEmpty(), "sangue no tubo");
        ItemStack extract = br.com.closelook.lab.Chemistry.distill(vessel);
        ItemStack cure = ItemStack.EMPTY;
        for (ItemStack part : br.com.closelook.lab.Chemistry.split(tube(extract))) {
            ItemStack in = br.com.closelook.world.Drink.contents(part);
            if (br.com.closelook.lab.Chemistry.effects(in).get(0).getEffect() == Substance.LEAF.effect().get())
                cure = br.com.closelook.lab.Chemistry.mix(br.com.closelook.lab.Chemistry.base(), in).result();
        }
        check(h, !cure.isEmpty(), "antídoto feito do sangue");
        ItemStack shot = new ItemStack(br.com.closelook.lab.Lab.SYRINGE.get());
        br.com.closelook.world.Drink.fill(shot, cure);
        br.com.closelook.lab.SyringeItem.inject(shot, p);
        Habits.tick(p);
        check(h, !Habits.hooked(p, Substance.LEAF) && Habits.level(p, Substance.LEAF) == 0 && Habits.hooked(p, Substance.MEDICINE), "cura só a da folha");
        // bebida com frequência também
        for (int i = 0; i < 5; i++) br.com.closelook.item.LiquorItem.drink(p, br.com.closelook.item.LiquorItem.Liquor.CACHACA);
        Habits.tick(p);
        check(h, Habits.hooked(p, Substance.ALCOHOL), "cachaça seguida vicia");
        h.succeed();
    }

    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void mistBushGrowsAndIsCut(GameTestHelper h) {
        var soil = new net.minecraft.core.BlockPos(1, 1, 1);
        h.setBlock(soil, net.minecraft.world.level.block.Blocks.GRASS_BLOCK);
        Player p = player(h);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BobEffects.MISTLEAF.get(), 2));
        var at = h.absolutePos(soil);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at).add(0, 0.5, 0), net.minecraft.core.Direction.UP, at, false);
        p.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(p, InteractionHand.MAIN_HAND, hit));
        var bush = soil.above();
        h.assertBlockPresent(BobEffects.MIST_BUSH.get(), bush);
        var pos = h.absolutePos(bush);
        var level = h.getLevel();
        for (int i = 0; i < 3; i++) ((MistBushBlock) BobEffects.MIST_BUSH.get()).performBonemeal(level, level.random, pos, level.getBlockState(pos));
        check(h, level.getBlockState(pos).getValue(MistBushBlock.AGE) == 3, "quatro estágios");
        level.getBlockState(pos).use(level, p, InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),
                net.minecraft.core.Direction.UP, pos, false));
        check(h, level.getBlockState(pos).getValue(MistBushBlock.AGE) == 1, "cortada, volta a crescer");
        int n = level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(2), i -> i.getItem().is(BobEffects.MISTLEAF.get()))
                .stream().mapToInt(i -> i.getItem().getCount()).sum();
        check(h, n >= 2 && n <= 3, "folhas cortadas: " + n);
        for (String r : new String[]{"dried_mistleaf", "dried_mistleaf_campfire", "dried_mistleaf_smoking", "rolling_paper", "mist_brownie", "mist_crepe"})
            check(h, level.getRecipeManager().byKey(BobEffects.id(r)).isPresent(), "receita " + r);
        // quatro tragadas e acabou
        ItemStack c = new ItemStack(BobEffects.CIGARETTE.get());
        for (int i = 0; i < CigaretteItem.PUFFS; i++) c = c.finishUsingItem(level, p);
        check(h, c.is(BobEffects.CIGARETTE_BUTT.get()) && effect(p, Symptom.CALM) != null && Habits.level(p, Substance.LEAF) == 12, "cigarro vira bituca");
        h.succeed();
    }

    /** Enrola com seda e fumo, acende, apoia no cinzeiro, pega de volta e apaga a bituca. */
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void paperRollsIntoCigaretteForTheAshtray(GameTestHelper h) {
        Player p = player(h);
        var level = h.getLevel();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BobEffects.ROLLING_PAPER.get(), 2));
        p.getMainHandItem().use(level, p, InteractionHand.MAIN_HAND);
        check(h, !p.isUsingItem(), "sem fumo não enrola");
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(BobEffects.DRIED_MISTLEAF.get(), 2));
        p.getMainHandItem().use(level, p, InteractionHand.MAIN_HAND);
        check(h, p.isUsingItem() && RollingPaperItem.stage(p.getUseItem(), p) == 1, "começa a enrolar");
        p.stopUsingItem();
        check(h, p.getMainHandItem().getCount() == 2 && p.getOffhandItem().getCount() == 2, "desistir não gasta");
        p.setItemInHand(InteractionHand.MAIN_HAND, p.getMainHandItem().finishUsingItem(level, p));
        check(h, p.getMainHandItem().getCount() == 1 && p.getOffhandItem().getCount() == 1 && p.getInventory().countItem(BobEffects.CIGARETTE.get()) == 1, "um cigarro por seda e fumo");
        p.setItemInHand(InteractionHand.MAIN_HAND, p.getMainHandItem().finishUsingItem(level, p));
        check(h, p.getMainHandItem().is(BobEffects.CIGARETTE.get()) && p.getOffhandItem().isEmpty(), "a última seda vira o cigarro na mão");
        ItemStack lit = p.getMainHandItem().finishUsingItem(level, p);
        check(h, br.com.closelook.item.CigarItem.lit(lit), "aceso");
        var table = new net.minecraft.core.BlockPos(1, 1, 1);
        h.setBlock(table, net.minecraft.world.level.block.Blocks.OAK_PLANKS);
        var at = h.absolutePos(table);
        ItemStack tray = new ItemStack(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation("closelook:ashtray")));
        br.com.closelook.entity.PlacedCassetteEntity.placeAt(level, p, tray, at, at.getY() + 1, net.minecraft.world.phys.Vec3.atCenterOf(at).add(0, 0.5, 0));
        var e = level.getEntitiesOfClass(br.com.closelook.entity.PlacedCassetteEntity.class, new net.minecraft.world.phys.AABB(at).inflate(1)).get(0);
        p.setItemInHand(InteractionHand.MAIN_HAND, lit);
        e.interact(p, InteractionHand.MAIN_HAND);
        check(h, p.getMainHandItem().isEmpty() && br.com.closelook.item.TablewareItem.resting(e.stack()).is(BobEffects.CIGARETTE.get()), "apoiado no cinzeiro");
        e.interact(p, InteractionHand.MAIN_HAND);
        check(h, p.getMainHandItem().is(BobEffects.CIGARETTE.get()), "de volta para a mão");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BobEffects.CIGARETTE_BUTT.get()));
        e.interact(p, InteractionHand.MAIN_HAND);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(br.com.closelook.registry.ModItems.CIGAR_BUTT.get()));
        e.interact(p, InteractionHand.MAIN_HAND);
        check(h, br.com.closelook.item.TablewareItem.butt(e.stack(), 0).is(BobEffects.CIGARETTE_BUTT.get())
                && br.com.closelook.item.TablewareItem.butt(e.stack(), 1).is(br.com.closelook.registry.ModItems.CIGAR_BUTT.get()), "cada bituca com a sua cara");
        e.discard();
        h.succeed();
    }

    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void hardHitsKnockGlassesOffUnlessStrapped(GameTestHelper h) {
        Player p = player(h);
        GlassesItem item = (GlassesItem) BobEffects.GLASSES.get();
        ItemStack g = new ItemStack(item);
        item.setColor(g, 0x3366AA);
        p.setItemSlot(EquipmentSlot.HEAD, g.copy());
        var src = p.damageSources().generic();
        MinecraftForge.EVENT_BUS.post(new LivingDamageEvent(p, src, 14));
        check(h, GlassesItem.wearing(p), "sete corações ainda não derrubam");
        MinecraftForge.EVENT_BUS.post(new LivingDamageEvent(p, src, 15));
        check(h, !GlassesItem.wearing(p), "mais de sete derrubam");
        var fallen = h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3), i -> i.getItem().is(item));
        check(h, fallen.size() == 1 && item.getColor(fallen.get(0).getItem()) == 0x3366AA, "caem no chão, com a cor");
        fallen.forEach(ItemEntity::discard);
        // com linha, na bancada
        var grid = new TransientCraftingContainer(new AbstractContainerMenu(null, 0) {
            @Override
            public ItemStack quickMoveStack(Player a, int b) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player a) {
                return true;
            }
        }, 3, 3);
        grid.setItem(0, g.copy());
        grid.setItem(4, new ItemStack(Items.STRING));
        var r = h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, h.getLevel());
        check(h, r.isPresent(), "receita do cordão");
        ItemStack tied = r.get().assemble(grid, h.getLevel().registryAccess());
        check(h, GlassesItem.hasStrap(tied) && item.getColor(tied) == 0x3366AA, "cordão, mesma cor");
        p.setItemSlot(EquipmentSlot.HEAD, tied);
        MinecraftForge.EVENT_BUS.post(new LivingDamageEvent(p, src, 19));
        check(h, GlassesItem.wearing(p), "com cordão nunca caem");
        h.succeed();
    }

    /** Cada efeito da doença espera a sua hora, clima ou lugar, e a condição sobrevive ao disco. */
    @GameTest(templateNamespace = NS, template = EMPTY, batch = "clima")
    public static void diseaseFollowsWeatherTimeAndPlace(GameTestHelper h) {
        var level = h.getLevel();
        long time = level.getDayTime();
        Player p = player(h);
        var eye = net.minecraft.core.BlockPos.containing(p.getEyePosition());
        try {
            long[][] hours = {{1000, 1, 0, 1, 0}, {8000, 0, 1, 1, 0}, {15000, 0, 0, 0, 1}, {23800, 1, 0, 1, 0}};
            When[] kinds = {When.MORNING, When.AFTERNOON, When.DAY, When.NIGHT};
            for (long[] x : hours) {
                level.setDayTime(x[0]);
                for (int i = 0; i < 4; i++) check(h, kinds[i].now(p) == (x[i + 1] == 1), kinds[i] + " às " + x[0]);
            }
            boolean rains = level.getBiome(eye).value().hasPrecipitation();
            level.setRainLevel(1);
            level.setThunderLevel(1);
            check(h, When.RAIN.now(p) == rains && When.STORM.now(p) == rains, "chuva e raios");
            level.setDayTime(6000);
            check(h, !When.SUN.now(p), "chovendo não há sol");
            level.setRainLevel(0);
            level.setThunderLevel(0);
            check(h, !When.RAIN.now(p) && !When.SOAKED.now(p) && !When.STORM.now(p), "tempo aberto");
            check(h, When.SUN.now(p) == level.canSeeSky(eye), "sol só a céu aberto");
            check(h, When.ALWAYS.now(p) && !When.WATER.now(p), "sempre, e fora da água");

            var speed = new net.minecraft.resources.ResourceLocation("slowness");
            var d = new Disease("Lunar", new byte[256], java.util.List.of(new Disease.Part(speed, 0), new Disease.Part(speed, 2, When.NIGHT), new Disease.Part(new net.minecraft.resources.ResourceLocation("blindness"), 0, When.WATER)),
                    false, Disease.Span.PERMANENT, 10, Disease.Sound.NORMAL, ItemStack.EMPTY);
            check(h, Disease.load(d.save()).parts().equals(d.parts()), "guarda e lê as condições");
            Diseases.set(level.getServer(), 13, d);
            Diseases.infect(p, 13);
            var slow = net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN;
            check(h, p.getEffect(slow).getAmplifier() == 0 && !p.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS), "de dia, só o leve");
            level.setDayTime(15000);
            years(p, 1);
            check(h, p.getEffect(slow).getAmplifier() == 2, "à noite piora");
        } finally {
            level.setDayTime(time);
            level.setRainLevel(0);
            level.setThunderLevel(0);
            Diseases.set(level.getServer(), 13, null);
        }
        h.succeed();
    }

    /** A cura é o produto, e não a forma: comprimido, injeção ou frasco do mesmo antídoto valem; outro antídoto não. */
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void cureWorksInAnyForm(GameTestHelper h) {
        var lab = br.com.closelook.lab.Chemistry.antidote(java.util.List.of(net.minecraft.world.effect.MobEffects.POISON));
        var wrong = br.com.closelook.lab.Chemistry.antidote(java.util.List.of(net.minecraft.world.effect.MobEffects.HUNGER));
        ItemStack pill = new ItemStack(br.com.closelook.lab.Lab.PILL.get()), bad = pill.copy(), syringe = new ItemStack(br.com.closelook.lab.Lab.SYRINGE.get()), bottle = new ItemStack(br.com.closelook.lab.Lab.PILL_BOTTLE.get());
        br.com.closelook.world.Drink.fill(pill, lab);
        br.com.closelook.world.Drink.fill(bad, wrong);
        br.com.closelook.world.Drink.fill(syringe, lab);
        br.com.closelook.lab.MedicineItem.put(bottle, pill);
        br.com.closelook.lab.MedicineItem.put(bottle, pill);
        disease(h, 12, "Febre azul", false, Disease.Span.PERMANENT, 5, pill, "weakness");
        var d = Diseases.get(12);
        check(h, d.curedBy(pill) && d.curedBy(syringe) && d.curedBy(bottle) && d.curedBy(lab) && !d.curedBy(bad) && !d.curedBy(new ItemStack(br.com.closelook.lab.Lab.PILL.get())), "só o produto certo cura");
        Player p = player(h);
        Diseases.infect(p, 12);
        br.com.closelook.lab.MedicineItem.take(bottle, p);
        check(h, !p.hasEffect(Diseases.effect(12)), "tomando do frasco, sara");
        Diseases.infect(p, 12);
        br.com.closelook.lab.SyringeItem.inject(syringe, p);
        check(h, !p.hasEffect(Diseases.effect(12)), "na injeção, também");
        Diseases.set(h.getLevel().getServer(), 12, null);
        h.succeed();
    }

    private static net.minecraft.server.level.ServerPlayer person(GameTestHelper h, String name) {
        var p = net.minecraftforge.common.util.FakePlayerFactory.get(h.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(name.getBytes()), name));
        p.getInventory().clearContent();
        p.removeAllEffects();
        p.getPersistentData().remove(Player.PERSISTED_NBT_TAG);
        var at = h.absolutePos(new net.minecraft.core.BlockPos(1, 2, 1));
        p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return p;
    }

    private static ItemStack note(String text) {
        ItemStack book = new ItemStack(Items.WRITABLE_BOOK);
        var pages = new net.minecraft.nbt.ListTag();
        pages.add(net.minecraft.nbt.StringTag.valueOf(text));
        book.getOrCreateTag().put("pages", pages);
        return book;
    }

    /** O doente só sabe o nome depois do exame e do papel com o nome exato. */
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void diseaseIsUnknownUntilExamAndPaper(GameTestHelper h) {
        int d = disease(h, 10, "Febre do Pântano", false, Disease.Span.PERMANENT, 5, ItemStack.EMPTY, "minecraft:weakness");
        var ill = Diseases.effect(d);
        check(h, !ill.getDisplayName().getString().contains("ntano"), "o nome não aparece: " + ill.getDisplayName().getString());
        var patient = person(h, "Enfermo");
        var doctor = person(h, "Doutora");
        Diseases.infect(patient, d);
        check(h, br.com.closelook.lab.Chemistry.antidote(java.util.List.of(ill)).getHoverName().getString().indexOf("ntano") < 0, "nem no antídoto");
        patient.getInventory().setItem(3, note("Laudo: febre do pantano, repouso."));
        Diseases.tick(patient);
        check(h, !br.com.bobeffects.Diagnosis.told(patient, d), "chutar sem exame não vale");
        // o exame de verdade, com o sangue da pessoa na lâmina
        h.setBlock(1, 3, 1, br.com.closelook.lab.Lab.MICROSCOPE.get());
        var m = (br.com.closelook.lab.MicroscopeBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(new net.minecraft.core.BlockPos(1, 3, 1)));
        ItemStack slide = new ItemStack(br.com.closelook.lab.Lab.SLIDE.get()), tube = new ItemStack(br.com.closelook.registry.ModItems.TEST_TUBE.get());
        br.com.closelook.world.Drink.fill(tube, br.com.closelook.lab.Chemistry.blood(patient));
        check(h, br.com.closelook.lab.SlideItem.load(slide, tube, doctor) && m.exam(doctor, slide), "examina");
        check(h, br.com.bobeffects.Diagnosis.studied(doctor, d) && br.com.bobeffects.Diagnosis.found(h.getLevel().getServer(), "Enfermo", d), "quem examinou aprende, e fica registrado");
        check(h, !br.com.bobeffects.Diagnosis.told(patient, d), "o paciente ainda não sabe");
        patient.getInventory().setItem(3, note("Laudo: febre do pant, repouso."));
        Diseases.tick(patient);
        check(h, !br.com.bobeffects.Diagnosis.told(patient, d), "nome errado não vale");
        patient.getInventory().setItem(3, note("Laudo: FEBRE do\nPântano. Repouso."));
        Diseases.tick(patient);
        check(h, br.com.bobeffects.Diagnosis.told(patient, d), "com o papel certo, fica sabendo");
        Diseases.cure(patient, d);
        Diseases.infect(patient, d);
        Diseases.tick(patient);
        check(h, !br.com.bobeffects.Diagnosis.told(patient, d), "adoecer de novo pede outro exame");
        Diseases.set(h.getLevel().getServer(), d, null);
        h.succeed();
    }

    /** Documento do Close Look com o nome da doença também serve de laudo. */
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void closeLookDocumentIsAReport(GameTestHelper h) {
        int d = disease(h, 9, "Mal de Corvo", false, Disease.Span.PERMANENT, 5, ItemStack.EMPTY, "minecraft:weakness");
        var patient = person(h, "Enfermo2");
        Diseases.infect(patient, d);
        for (var e : br.com.closelook.api.LabExtras.EXAMS) e.examined(person(h, "Doutora2"), "enfermo2", java.util.List.of(Diseases.effect(d)));
        var store = br.com.closelook.document.DocumentStorage.get(h.getLevel().getServer());
        var doc = new br.com.closelook.document.Document(java.util.UUID.randomUUID(), br.com.closelook.document.DocumentType.values()[0], "Laudo", patient.getUUID(), "Doutora2", 0);
        var page = br.com.closelook.document.DocumentPage.blank();
        page.layers.add(br.com.closelook.document.DocumentLayer.text("Diagnóstico: Mal de Corvo", 10, 10, 100, true));
        doc.pages().add(page);
        store.put(doc);
        ItemStack paper = new ItemStack(br.com.closelook.registry.ModItems.DOCUMENT.get());
        br.com.closelook.item.DocumentItem.bind(paper, doc);
        patient.getInventory().setItem(0, paper);
        Diseases.tick(patient);
        check(h, br.com.bobeffects.Diagnosis.told(patient, d), "lê o documento");
        Diseases.set(h.getLevel().getServer(), d, null);
        h.succeed();
    }

    /** Linha do tempo: cada efeito na hora marcada. */
    @GameTest(templateNamespace = NS, template = EMPTY)
    public static void diseaseFollowsItsTimeline(GameTestHelper h) {
        var weak = new net.minecraft.resources.ResourceLocation("weakness");
        var slow = new net.minecraft.resources.ResourceLocation("slowness");
        var blind = new net.minecraft.resources.ResourceLocation("blindness");
        var x = new Disease("Escalada", new byte[256], java.util.List.of(new Disease.Part(weak, 0).time(0, 2), new Disease.Part(slow, 1).time(1, 0), new Disease.Part(blind, 0).time(Disease.DAY, 0)),
                false, Disease.Span.PERMANENT, 10, Disease.Sound.NORMAL, ItemStack.EMPTY);
        check(h, Disease.load(x.save()).parts().equals(x.parts()) && x.timed(), "guarda e lê os tempos");
        Diseases.set(h.getLevel().getServer(), 8, x);
        Player p = player(h);
        Diseases.infect(p, 8);
        var W = net.minecraft.world.effect.MobEffects.WEAKNESS;
        var S = net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN;
        var B = net.minecraft.world.effect.MobEffects.BLINDNESS;
        check(h, p.hasEffect(W) && !p.hasEffect(S) && !p.hasEffect(B), "no começo, só o primeiro");
        years(p, 60);
        check(h, p.hasEffect(S) && p.getEffect(S).getAmplifier() == 1 && !p.hasEffect(B), "um minuto depois, o segundo");
        years(p, 70);
        p.removeEffect(W);
        years(p, 2);
        check(h, !p.hasEffect(W) && p.hasEffect(S), "o primeiro não volta depois do tempo dele");
        years(p, 60 * 18);
        check(h, p.hasEffect(B), "no segundo dia, o terceiro");
        Diseases.set(h.getLevel().getServer(), 8, null);
        h.succeed();
    }
}
