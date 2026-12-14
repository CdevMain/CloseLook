package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.carry.Carry;
import br.com.closelook.carry.CaseBlock;
import br.com.closelook.carry.CaseBlockEntity;
import br.com.closelook.carry.CaseItem;
import br.com.closelook.carry.CaseVault;
import br.com.closelook.carry.MetalShelfBlock;
import br.com.closelook.carry.MetalShelfBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Caixas, bolsa, maletas e prateleira de metal. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class CarryGameTests {
    private static final String EMPTY = "empty";
    private static final BlockPos AT = new BlockPos(1, 2, 1);

    private CarryGameTests() {
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    private static Player player(GameTestHelper h) {
        Player p = h.makeMockPlayer();
        p.setPos(Vec3.atCenterOf(h.absolutePos(AT)).add(0, 0, -1.5));
        return p;
    }

    private static void click(GameTestHelper h, Player p, boolean sneak, double x, double y, Direction face) {
        BlockPos at = h.absolutePos(AT);
        p.setShiftKeyDown(sneak);
        h.getBlockState(AT).use(h.getLevel(), p, InteractionHand.MAIN_HAND, new BlockHitResult(new Vec3(at.getX() + x, at.getY() + y, at.getZ() + 0.5), face, at, false));
        p.setShiftKeyDown(false);
    }

    private static CaseBlockEntity place(GameTestHelper h, Player p, ItemStack s) {
        h.setBlock(AT.below(), net.minecraft.world.level.block.Blocks.STONE);
        p.setItemInHand(InteractionHand.MAIN_HAND, s);
        BlockPos under = h.absolutePos(AT.below());
        s.useOn(new UseOnContext(h.getLevel(), p, InteractionHand.MAIN_HAND, s, new BlockHitResult(Vec3.atCenterOf(under).add(0, 0.5, 0), Direction.UP, under, false)));
        if (h.getBlockEntity(AT) instanceof CaseBlockEntity be) return be;
        h.fail("não foi posta no chão");
        return null;
    }

    @GameTest(template = EMPTY)
    public static void crateKeepsContentsNameAndHands(GameTestHelper h) {
        Player p = player(h);
        ItemStack s = new ItemStack(Carry.CASE_ITEMS.get("red_crate").get());
        s.setHoverName(net.minecraft.network.chat.Component.literal("Safflower / Soviet Union"));
        check(h, !CaseItem.burdened(p), "vazia não prende");
        CaseBlockEntity be = place(h, p, s);
        check(h, be.name().equals("Safflower / Soviet Union"), "nome da bigorna");
        be.items().set(3, new ItemStack(Items.DIAMOND, 7));
        be.setChanged();
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        click(h, p, true, 0.5, 0.3, Direction.NORTH);
        check(h, h.getBlockState(AT).isAir(), "agachado pega a caixa");
        ItemStack got = p.getMainHandItem();
        check(h, got.getItem() instanceof CaseItem && CaseItem.filled(got) && got.getHoverName().getString().startsWith("Safflower"), "volta para a mão com tudo");
        check(h, CaseItem.carrying(p) && CaseItem.burdened(p), "cheia prende as mãos");
        // foi parar em outro lugar do inventário: volta para a mão
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        p.getInventory().setItem(20, got);
        got.inventoryTick(h.getLevel(), p, 20, false);
        check(h, p.getMainHandItem() == got && p.getInventory().contains(new ItemStack(Items.STICK)), "a caixa cheia volta para a mão sem perder o que estava nela");
        check(h, !got.getItem().canFitInsideContainerItems(), "caixa não entra em caixa");
        be = place(h, p, got);
        check(h, be.items().get(3).is(Items.DIAMOND) && be.items().get(3).getCount() == 7, "o conteúdo continua lá");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void brokenCrateDropsWhole(GameTestHelper h) {
        Player p = player(h);
        CaseBlockEntity be = place(h, p, new ItemStack(Carry.CASE_ITEMS.get("blue_crate").get()));
        be.items().set(0, new ItemStack(Items.EMERALD, 5));
        h.getLevel().destroyBlock(h.absolutePos(AT), true);
        var drops = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(AT)).inflate(2));
        check(h, drops.size() == 1 && CaseItem.filled(drops.get(0).getItem()), "cai uma caixa só, cheia: " + drops);
        drops.forEach(net.minecraft.world.entity.Entity::discard);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void briefcaseStandsLocksAndOpens(GameTestHelper h) {
        Player p = player(h);
        ItemStack s = new ItemStack(Carry.CASE_ITEMS.get("briefcase").get());
        ((CaseItem.Dyed) s.getItem()).setColor(s, 0x123456);
        CaseBlockEntity be = place(h, p, s);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check(h, be.color() == 0x123456, "cor");
        check(h, h.getBlockState(AT).getValue(CaseBlock.STANDING), "fica em pé");
        check(h, !be.tryCode(p, "0000") && !be.open(), "em pé não abre");
        click(h, p, false, 0.5, 0.3, Direction.NORTH);
        check(h, !h.getBlockState(AT).getValue(CaseBlock.STANDING) && !be.open(), "o clique só deita");
        check(h, !be.setCode("1234"), "senha só se troca aberta");
        click(h, p, false, 0.5, 0.2, Direction.UP);
        check(h, be.open(), "sem senha, abre no clique");
        check(h, !be.setCode("12a4") && be.setCode("1234") && be.locked(), "grava a senha");
        be.items().set(0, new ItemStack(Items.PAPER, 3));
        check(h, !be.getUpdateTag().contains("Code") && be.getUpdateTag().contains("Items"), "a senha não sai do servidor");
        click(h, p, true, 0.5, 0.2, Direction.UP);
        check(h, !be.open() && !h.getBlockState(AT).isAir(), "agachado fecha antes de pegar");
        check(h, !be.getUpdateTag().contains("Items") && be.getUpdateTag().getBoolean("Locked"), "fechada, o conteúdo não sai do servidor");
        check(h, !be.tryCode(p, "1235") && !be.open(), "senha errada");
        check(h, be.tryCode(p, "1234") && be.open(), "senha certa");
        click(h, p, true, 0.5, 0.2, Direction.UP);
        click(h, p, true, 0.5, 0.2, Direction.UP);
        ItemStack got = p.getMainHandItem();
        check(h, CaseItem.filled(got) && !CaseItem.burdened(p), "na mão, não prende");
        CaseBlockEntity again = place(h, p, got);
        check(h, again.locked() && again.color() == 0x123456 && again.items().get(0).getCount() == 3, "senha, cor e conteúdo continuam");
        // chutar sem parar tranca por um tempo
        h.getLevel().setBlock(h.absolutePos(AT), h.getBlockState(AT).setValue(CaseBlock.STANDING, false), 3);
        for (int i = 0; i < 10; i++) again.tryCode(p, "000" + i);
        check(h, !again.tryCode(p, "1234"), "depois de dez chutes, espera");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void vaultKeepsLastContents(GameTestHelper h) {
        Player p = player(h);
        ItemStack s = new ItemStack(Carry.CASE_ITEMS.get("secure_case").get());
        s.setHoverName(net.minecraft.network.chat.Component.literal("Cofre " + java.util.UUID.randomUUID()));
        String name = s.getHoverName().getString();
        CaseBlockEntity be = place(h, p, s);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        ItemStack got = ItemStack.EMPTY;
        for (int n = 1; n <= 5; n++) {
            be.items().set(0, new ItemStack(Items.GOLD_INGOT, n));
            click(h, p, true, 0.5, 0.2, Direction.UP);
            got = p.getMainHandItem();
            be = place(h, p, got);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        CaseVault v = CaseVault.get(h.getLevel().getServer());
        var found = v.list(name);
        check(h, found.size() == 1 && found.get(0).copies() == CaseVault.KEEP, "uma maleta, só as últimas cópias: " + found);
        String id = found.get(0).id().toString().substring(0, 8);
        for (int n = 1; n <= CaseVault.KEEP; n++) {
            var items = net.minecraft.core.NonNullList.withSize(27, ItemStack.EMPTY);
            net.minecraft.world.ContainerHelper.loadAllItems(net.minecraft.world.item.BlockItem.getBlockEntityData(v.copy(id, n)), items);
            check(h, items.get(0).getCount() == 6 - n, "cópia " + n + " tem " + items.get(0));
        }
        check(h, v.copy(id, 4) == null && v.copy("zzzz", 1) == null, "cópia que não existe");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void metalShelfHoldsAnything(GameTestHelper h) {
        Player p = player(h);
        h.setBlock(AT, Carry.METAL_SHELF.get().defaultBlockState().setValue(MetalShelfBlock.FACING, Direction.NORTH));
        MetalShelfBlockEntity shelf = (MetalShelfBlockEntity) h.getBlockEntity(AT);
        // de frente para o norte, a esquerda de quem olha é o leste
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.APPLE, 40));
        click(h, p, false, 0.8, 0.7, Direction.NORTH);
        check(h, shelf.item(0).getCount() == 40 && p.getMainHandItem().isEmpty(), "guarda a pilha em cima, à esquerda");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.APPLE, 40));
        click(h, p, false, 0.8, 0.7, Direction.NORTH);
        check(h, shelf.item(0).getCount() == 64 && p.getMainHandItem().getCount() == 16, "completa a pilha");
        p.setItemInHand(InteractionHand.MAIN_HAND, Carry.packed("gray_crate", "minecraft:sugar"));
        click(h, p, false, 0.2, 0.4, Direction.NORTH);
        check(h, CaseItem.filled(shelf.item(8)) && !CaseItem.burdened(p), "a caixa cheia vai para a prateleira e solta as mãos");
        check(h, !shelf.getUpdateTag().toString().contains("sugar"), "o que há na caixa não sai do servidor");
        click(h, p, true, 0.8, 0.7, Direction.NORTH);
        check(h, p.getMainHandItem().is(Items.APPLE) && p.getMainHandItem().getCount() == 1 && shelf.item(0).getCount() == 63, "agachado, pega um");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        click(h, p, false, 0.2, 0.2, Direction.NORTH);
        check(h, CaseItem.filled(p.getMainHandItem()) && shelf.item(8).isEmpty(), "pega a caixa de volta, cheia");
        // duas na mesma coluna: a segunda vai por cima; uma terceira não cabe; sem a de baixo, a de cima desce
        click(h, p, false, 0.2, 0.2, Direction.NORTH);
        p.setItemInHand(InteractionHand.MAIN_HAND, Carry.packed("red_crate", "minecraft:sugar"));
        click(h, p, false, 0.2, 0.2, Direction.NORTH);
        check(h, shelf.item(11).is(Carry.CASES.get("red_crate").get().asItem()) && p.getMainHandItem().isEmpty(), "empilha");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.APPLE));
        click(h, p, false, 0.2, 0.2, Direction.NORTH);
        check(h, p.getMainHandItem().getCount() == 1, "a coluna está cheia");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        click(h, p, false, 0.2, 0.2, Direction.NORTH);
        check(h, p.getMainHandItem().is(Carry.CASES.get("gray_crate").get().asItem()) && shelf.item(11).isEmpty() && shelf.item(8).is(Carry.CASES.get("red_crate").get().asItem()), "a de cima desce");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void everyCaseCanBeRenamed(GameTestHelper h) {
        Player p = player(h);
        for (var item : Carry.CASE_ITEMS.values()) {
            CaseBlockEntity be = place(h, p, new ItemStack(item.get()));
            be.rename("  Provas / Caso 12\n ");
            check(h, be.name().equals("Provas / Caso 12"), "nome limpo: " + be.name());
            be.rename("x".repeat(90));
            check(h, be.name().length() == CaseBlockEntity.MAX_NAME, "nome comprido é cortado");
            be.rename("Provas");
            h.setBlock(AT, h.getBlockState(AT).setValue(CaseBlock.STANDING, false).setValue(CaseBlock.OPEN, false));
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            click(h, p, true, 0.5, 0.1, Direction.UP);
            check(h, p.getMainHandItem().getHoverName().getString().equals("Provas"), "o nome vai junto para a mão: " + p.getMainHandItem());
            be = place(h, p, p.getMainHandItem());
            be.rename("");
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            h.setBlock(AT, h.getBlockState(AT).setValue(CaseBlock.STANDING, false));
            click(h, p, true, 0.5, 0.1, Direction.UP);
            check(h, !p.getMainHandItem().hasCustomHoverName(), "sem nome, volta ao de fábrica");
        }
        h.succeed();
    }

    /** Caixa é sempre nas duas mãos: nunca na segunda, nunca com algo nela, e muda de nome sem bigorna. */
    @GameTest(template = EMPTY)
    public static void cratesTakeBothHandsAndGetNames(GameTestHelper h) {
        Player p = player(h);
        ItemStack red = new ItemStack(Carry.CASE_ITEMS.get("red_crate").get());
        CaseBlockEntity be = place(h, p, red);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
        click(h, p, true, 0.5, 0.3, Direction.NORTH);
        check(h, h.getBlockState(AT).getBlock() instanceof CaseBlock && p.getMainHandItem().isEmpty(), "com algo na segunda mão não pega");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        click(h, p, true, 0.5, 0.3, Direction.NORTH);
        check(h, p.getMainHandItem().getItem() instanceof CaseItem, "de mãos livres pega");
        // uma caixa enfiada na segunda mão sai de lá
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Carry.CASE_ITEMS.get("blue_crate").get()));
        for (int i = 0; i < 12; i++) br.com.closelook.carry.CarryEvents.twoHands(p);
        check(h, !(p.getOffhandItem().getItem() instanceof CaseItem), "a segunda mão não segura caixa");
        check(h, p.getInventory().items.stream().anyMatch(s -> s.getItem() instanceof CaseItem), "e ela não some");
        // segurando uma caixa, a outra mão fica livre
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Carry.CASE_ITEMS.get("blue_crate").get()));
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
        for (int i = 0; i < 12; i++) br.com.closelook.carry.CarryEvents.twoHands(p);
        check(h, p.getOffhandItem().isEmpty() && p.getInventory().contains(new ItemStack(Items.TORCH)), "o que estava na segunda mão vai para a mochila");
        br.com.closelook.carry.C2SCaseName.name(p.getMainHandItem(), "Provas do porto");
        check(h, p.getMainHandItem().getHoverName().getString().equals("Provas do porto"), "nome escrito na mão");
        check(h, place(h, p, p.getMainHandItem()).name().equals("Provas do porto"), "e continua no chão");
        h.succeed();
    }
}
