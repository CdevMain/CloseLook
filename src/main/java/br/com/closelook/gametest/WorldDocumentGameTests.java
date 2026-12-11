package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.core.WorldDocuments;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.entity.DocumentPileEntity;
import br.com.closelook.entity.WallDocumentEntity;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.network.DocContext;
import br.com.closelook.registry.ModEntities;
import br.com.closelook.registry.ModItems;
import br.com.closelook.world.PaperSheet;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Fase 8: papéis na parede e pilhas de documentos (identidade, aparência, persistência e regras). */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class WorldDocumentGameTests {
    private static final String EMPTY = "empty";
    private static final Actor ANA = new Actor(UUID.randomUUID(), "Ana", false, false);
    private static final Actor BETO = new Actor(UUID.randomUUID(), "Beto", false, false);
    private static final Actor ADMIN = new Actor(UUID.randomUUID(), "Admin", true, false);

    private WorldDocumentGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static DocumentStorage docs(GameTestHelper h) {
        try {
            return new DocumentStorage(Files.createTempDirectory("closelook-p8"));
        } catch (IOException e) {
            h.fail("pasta temporária: " + e);
            return null;
        }
    }

    private static Document doc(GameTestHelper h, DocumentStorage s, Actor a, DocumentType t, String title) {
        var r = DocumentManager.create(s, 100, a, t, title, null);
        check(h, r.ok(), "criar documento: " + r.status());
        return r.document();
    }

    private static ItemStack item(Document d) {
        ItemStack s = new ItemStack(ModItems.DOCUMENT.get());
        DocumentItem.bind(s, d);
        return s;
    }

    @GameTest(template = EMPTY)
    public static void paperSheetKeepsIdentity(GameTestHelper h) {
        DocumentStorage s = docs(h);
        Document d = doc(h, s, ANA, DocumentType.HANDWRITTEN_PAGE, "Confissão");
        PaperSheet sheet = WorldDocuments.sheetFor(d, item(d), BETO.id(), 1234);
        check(h, sheet.document().equals(d.id()) && sheet.owner().equals(ANA.id()) && sheet.placer().equals(BETO.id()), "identidade");
        check(h, sheet.stack().getCount() == 1 && d.id().equals(DocumentItem.documentId(sheet.stack())), "item inteiro guardado");
        PaperSheet back = PaperSheet.load(sheet.save());
        check(h, back.document().equals(d.id()) && back.seed() == 1234 && back.title().equals("Confissão")
                && back.type().equals("HANDWRITTEN_PAGE"), "persistência do papel");
        check(h, d.id().equals(DocumentItem.documentId(back.stack())), "referência do item persiste");
        check(h, !sheet.display().contains("item"), "cliente recebe só os dados de exibição");

        check(h, WorldDocuments.canTake(ANA, sheet, d), "dono do documento retira");
        check(h, WorldDocuments.canTake(BETO, sheet, d), "quem colocou retira");
        check(h, WorldDocuments.canTake(ADMIN, sheet, d), "administração retira");
        Actor caio = new Actor(UUID.randomUUID(), "Caio", false, false);
        check(h, !WorldDocuments.canTake(caio, sheet, d), "estranho não retira");
        check(h, !WorldDocuments.canTake(new Actor(BETO.id(), "Beto", false, true), sheet, d), "edição bloqueada não retira");

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        UUID entity = UUID.randomUUID();
        DocContext.world(entity, d.id()).write(buf);
        DocContext c = DocContext.read(buf);
        check(h, c.kind() == DocContext.Kind.WORLD && c.investigationId().equals(entity) && c.elementId().equals(d.id()), "contexto de mundo");
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void wallDocumentPersistsAndFallsWithWall(GameTestHelper h) {
        DocumentStorage s = docs(h);
        Document d = doc(h, s, ANA, DocumentType.PRINTED_PAGE, "Edital");
        BlockPos wallRel = new BlockPos(1, 2, 1);
        h.setBlock(wallRel, Blocks.STONE);
        BlockPos wall = h.absolutePos(wallRel);
        var level = h.getLevel();
        WallDocumentEntity e = WallDocumentEntity.create(level, wall.relative(Direction.NORTH), Direction.NORTH,
                WorldDocuments.sheetFor(d, item(d), ANA.id(), 7));
        check(h, e.survives(), "papel deveria caber na parede");
        level.addFreshEntity(e);
        check(h, e.sheet(d.id()) != null && e.display().getString("title").equals("Edital"), "papel na parede");

        CompoundTag saved = e.saveWithoutId(new CompoundTag());
        WallDocumentEntity copy = new WallDocumentEntity(ModEntities.WALL_DOCUMENT.get(), level);
        copy.load(saved);
        check(h, copy.sheet(d.id()) != null && copy.facing() == Direction.NORTH, "papel na parede persiste");
        check(h, d.id().equals(DocumentItem.documentId(copy.sheets().get(0).stack())), "item persiste com a mesma identidade");

        check(h, !e.hurt(level.damageSources().generic(), 5), "dano comum não destrói o papel");
        BlockPos front = wall.relative(Direction.NORTH);
        h.setBlock(wallRel, Blocks.AIR);
        h.succeedWhen(() -> {
            if (!e.isRemoved()) h.fail("papel deveria cair sem a parede");
            boolean dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(front).inflate(2))
                    .stream().anyMatch(i -> d.id().equals(DocumentItem.documentId(i.getItem())));
            if (!dropped) h.fail("papel deveria virar item");
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public static void pileStacksPreservesAndDrops(GameTestHelper h) {
        DocumentStorage s = docs(h);
        BlockPos baseRel = new BlockPos(1, 1, 1);
        h.setBlock(baseRel, Blocks.STONE);
        BlockPos base = h.absolutePos(baseRel);
        var level = h.getLevel();
        double top = DocumentPileEntity.supportTop(level, base);
        check(h, top == base.getY() + 1, "topo da pedra");
        check(h, Double.isNaN(DocumentPileEntity.supportTop(level, base.above())), "ar não apoia");

        DocumentPileEntity pile = new DocumentPileEntity(ModEntities.DOCUMENT_PILE.get(), level);
        pile.moveTo(base.getX() + 0.5, top, base.getZ() + 0.5, 30, 0);
        Document first = null, middle = null;
        for (int i = 0; i < WorldDocuments.MAX_PILE; i++) {
            Document d = doc(h, s, ANA, i % 2 == 0 ? DocumentType.SMALL_NOTE : DocumentType.TORN_PAGE, "Papel " + i);
            if (i == 0) first = d;
            if (i == 5) middle = d;
            pile.add(WorldDocuments.sheetFor(d, item(d), ANA.id(), i * 7919));
        }
        check(h, pile.isFull() && pile.sheets().size() == WorldDocuments.MAX_PILE, "pilha cheia");
        Document extra = doc(h, s, ANA, DocumentType.SMALL_NOTE, "Sobra");
        pile.add(WorldDocuments.sheetFor(extra, item(extra), ANA.id(), 1));
        check(h, pile.sheets().size() == WorldDocuments.MAX_PILE, "não passa do limite");
        pile.remove(middle.id());
        pile.add(WorldDocuments.sheetFor(first, item(first), ANA.id(), 1));
        check(h, pile.sheets().size() == WorldDocuments.MAX_PILE - 1, "mesmo documento não entra duas vezes");
        check(h, pile.sheets().get(0).document().equals(first.id()) && pile.sheet(middle.id()) == null, "ordem e retirada");
        Set<Integer> seeds = new HashSet<>();
        pile.sheets().forEach(x -> seeds.add(x.seed()));
        check(h, seeds.size() == pile.sheets().size(), "cada papel tem a própria variação visual");
        check(h, pile.display().size() == pile.sheets().size(), "cliente recebe os papéis");

        CompoundTag saved = pile.saveWithoutId(new CompoundTag());
        DocumentPileEntity copy = new DocumentPileEntity(ModEntities.DOCUMENT_PILE.get(), level);
        copy.load(saved);
        check(h, copy.sheets().size() == pile.sheets().size(), "pilha persiste");
        for (int i = 0; i < copy.sheets().size(); i++) {
            PaperSheet a = pile.sheets().get(i), b = copy.sheets().get(i);
            check(h, a.document().equals(b.document()) && a.seed() == b.seed()
                    && a.document().equals(DocumentItem.documentId(b.stack())), "papel " + i + " preserva identidade e aparência");
        }

        level.addFreshEntity(pile);
        UUID firstId = first.id();
        h.setBlock(baseRel, Blocks.AIR);
        h.succeedWhen(() -> {
            if (!pile.isRemoved()) h.fail("pilha sem apoio deveria cair");
            long items = level.getEntitiesOfClass(ItemEntity.class, new AABB(base).inflate(2))
                    .stream().filter(i -> DocumentItem.documentId(i.getItem()) != null).count();
            if (items < WorldDocuments.MAX_PILE - 1) h.fail("todos os papéis deveriam virar itens: " + items);
            boolean firstDropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(base).inflate(2))
                    .stream().anyMatch(i -> firstId.equals(DocumentItem.documentId(i.getItem())));
            if (!firstDropped) h.fail("o papel de baixo também cai");
        });
    }
}
