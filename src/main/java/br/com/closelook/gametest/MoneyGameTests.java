package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.core.LabService;
import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.item.LetterItem;
import br.com.closelook.lab.Chemistry;
import br.com.closelook.lab.Lab;
import br.com.closelook.money.BundleItem;
import br.com.closelook.money.Cash;
import br.com.closelook.money.ExchangerBlockEntity;
import br.com.closelook.money.Money;
import br.com.closelook.money.MoneyEvents;
import br.com.closelook.registry.ModItems;
import br.com.closelook.world.Drink;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Dinheiro do Jack's Economy (aqui, itens com os mesmos nomes), fichas, maço e máquina de troca. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class MoneyGameTests {
    private static final String EMPTY = "empty";
    private static final BlockPos AT = new BlockPos(1, 2, 1);

    private MoneyGameTests() {
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    private static ItemStack cash(String id, int n) {
        for (Money.Unit u : Money.UNITS) if (u.id().equals(id)) return new ItemStack(u.item(), n);
        throw new IllegalArgumentException(id);
    }

    private static int chips(ExchangerBlockEntity m, long cents) {
        return m.output().stream().filter(s -> s.getItem() instanceof br.com.closelook.money.ChipItem c && c.unit.cents() == cents).mapToInt(ItemStack::getCount).sum();
    }

    private static long total(ExchangerBlockEntity m) {
        return m.output().stream().mapToLong(s -> s.getCount() * (s.getItem() instanceof br.com.closelook.money.ChipItem c ? c.unit.cents() : Money.cents(s))).sum();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public static void exchangerGathersThenConvertsToLargest(GameTestHelper h) {
        h.setBlock(AT, Cash.EXCHANGER.get());
        ExchangerBlockEntity m = (ExchangerBlockEntity) h.getBlockEntity(AT);
        check(h, m.insert(cash("ten_dollar_bill", 10), false) && m.insert(cash("quarter", 5), false), "aceita notas e moedas");
        ItemStack torn = cash("fifty_dollar_bill", 1);
        Money.mark(torn, Money.Mark.TORN, "");
        check(h, !m.insert(torn, false) && !m.insert(new ItemStack(Items.PAPER), false), "recusa rasgada e o que não é dinheiro");
        h.runAfterDelay(30, () -> {
            check(h, !m.ready(), "ainda está juntando");
            m.insert(new ItemStack(Money.UNITS.get(1).stack(), 1), false); // pacote do Jack's: 9 notas de 100
        });
        h.runAfterDelay(70, () -> check(h, !m.ready(), "a peça nova recomeça a espera"));
        h.runAfterDelay(110, () -> {
            check(h, chips(m, 100000) == 1 && chips(m, 100) == 1 && chips(m, 25) == 1 && total(m) == 100125, "maior valor possível: " + m.output());
            // e de volta
            var back = java.util.List.copyOf(m.output());
            m.output().clear();
            back.forEach(s -> check(h, m.insert(s.copy(), false), "fichas entram"));
        });
        h.runAfterDelay(190, () -> {
            check(h, total(m) == 100125 && m.output().get(0).is(Money.UNITS.get(0).item()), "volta a ser dinheiro: " + m.output());
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public static void exchangerObeysRedstoneAndHoppers(GameTestHelper h) {
        h.setBlock(AT, Cash.EXCHANGER.get());
        h.setBlock(AT.above(), Blocks.HOPPER);
        h.setBlock(AT.below(), Blocks.HOPPER);
        h.setBlock(AT.east(), Blocks.REDSTONE_BLOCK);
        ((HopperBlockEntity) h.getBlockEntity(AT.above())).setItem(0, cash("dollar_bill", 5));
        ExchangerBlockEntity m = (ExchangerBlockEntity) h.getBlockEntity(AT);
        h.runAfterDelay(140, () -> {
            check(h, m.money() == 500 && !m.ready(), "com sinal só junta: " + m.money());
            h.setBlock(AT.east(), Blocks.AIR);
        });
        h.runAfterDelay(260, () -> {
            ItemStack got = ((HopperBlockEntity) h.getBlockEntity(AT.below())).getItem(0);
            check(h, got.getItem() instanceof br.com.closelook.money.ChipItem c && c.unit.cents() == 500, "a ficha de 5 sai por baixo: " + got);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public static void notesTearStainWashAndBundle(GameTestHelper h) {
        Player p = h.makeMockPlayer();
        p.setPos(Vec3.atCenterOf(h.absolutePos(AT)));
        p.setItemInHand(InteractionHand.MAIN_HAND, cash("ten_dollar_bill", 10));
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHEARS));
        check(h, MoneyEvents.work(p) && p.getMainHandItem().getCount() == 9, "rasga uma só");
        ItemStack torn = p.getInventory().items.stream().filter(s -> Money.has(s, Money.Mark.TORN)).findFirst().orElse(ItemStack.EMPTY);
        check(h, torn.getCount() == 1, "a rasgada vai para o inventário");
        ItemStack syringe = new ItemStack(Lab.SYRINGE.get());
        Drink.fill(syringe, Chemistry.blood(p));
        p.setItemInHand(InteractionHand.OFF_HAND, syringe);
        p.setShiftKeyDown(true);
        check(h, MoneyEvents.work(p) && Money.blood(p.getMainHandItem()).equals(p.getName().getString()) && p.getMainHandItem().getCount() == 9, "agachado, mancha todas com o DNA");
        var sample = LabService.sampleOf(p.getMainHandItem(), p.getRandom());
        check(h, sample != null && sample.dnaName().equals(p.getName().getString()), "o coletor acha o DNA");
        p.setItemInHand(InteractionHand.OFF_HAND, net.minecraft.world.item.alchemy.PotionUtils.setPotion(new ItemStack(Items.POTION), net.minecraft.world.item.alchemy.Potions.WATER));
        check(h, MoneyEvents.work(p) && !p.getMainHandItem().hasTag(), "lavada, volta a empilhar com as outras");
        p.setShiftKeyDown(false);
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.STRING));
        check(h, MoneyEvents.work(p) && BundleItem.bills(p.getMainHandItem()).getCount() == 9, "a linha faz o maço");
        check(h, !MoneyEvents.works(cash("dime", 4), new ItemStack(Items.SHEARS)), "moeda não rasga");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void moneyPilesOnTheGround(GameTestHelper h) {
        h.setBlock(AT, Blocks.STONE);
        Player p = h.makeMockPlayer();
        BlockPos at = h.absolutePos(AT);
        p.setPos(Vec3.atCenterOf(at).add(0, 1, 0));
        ItemStack held = cash("dollar_bill", 12);
        check(h, PlacedCassetteEntity.placeable(held), "a etiqueta deixa pôr no chão");
        PlacedCassetteEntity.placeAt(h.getLevel(), p, held, at, at.getY() + 1, Vec3.atCenterOf(at).add(0, 0.5, 0));
        var pile = h.getLevel().getEntitiesOfClass(PlacedCassetteEntity.class, new net.minecraft.world.phys.AABB(at).inflate(1)).get(0);
        check(h, pile.stack().getCount() == 12 && held.isEmpty(), "a pilha toda");
        p.setItemInHand(InteractionHand.MAIN_HAND, cash("dollar_bill", 60));
        pile.interact(p, InteractionHand.MAIN_HAND);
        check(h, pile.stack().getCount() == 64 && p.getMainHandItem().getCount() == 8, "junta até encher");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.setShiftKeyDown(true);
        pile.interact(p, InteractionHand.MAIN_HAND);
        check(h, pile.stack().getCount() == 63 && p.getMainHandItem().getCount() == 1, "agachado, pega uma");
        p.setShiftKeyDown(false);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        pile.interact(p, InteractionHand.MAIN_HAND);
        check(h, pile.isRemoved() && p.getMainHandItem().getCount() == 63, "pega o resto");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void envelopeHoldsMoney(GameTestHelper h) {
        ItemStack letter = new ItemStack(ModItems.LETTER.get());
        ItemStack bills = cash("hundred_dollar_bill", 5);
        check(h, LetterItem.addMoney(letter, bills), "entra");
        check(h, LetterItem.money(letter).get(0).getCount() == 5 && letter.getMaxStackSize() == 1, "as cinco lá dentro, e o envelope não empilha");
        check(h, !LetterItem.look(letter).contains("money"), "quem olha de fora não recebe o que há dentro");
        for (int i = 1; i < LetterItem.MAX_MONEY; i++) check(h, LetterItem.addMoney(letter, cash("penny", 1)), "cabe");
        check(h, !LetterItem.addMoney(letter, cash("penny", 1)) && !LetterItem.addMoney(new ItemStack(ModItems.LETTER.get()), new ItemStack(Items.APPLE)), "cheio, ou não é dinheiro");
        check(h, Lab.attachable(bills), "prende num papel");
        h.succeed();
    }
}
