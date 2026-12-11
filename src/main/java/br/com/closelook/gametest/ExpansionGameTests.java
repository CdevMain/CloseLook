package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.block.ArchiveBlock;
import br.com.closelook.block.ArchiveBlockEntity;
import br.com.closelook.block.ArchiveSegment;
import br.com.closelook.block.BoardPart;
import br.com.closelook.block.DeskPart;
import br.com.closelook.block.InvestigationBoard1x2Block;
import br.com.closelook.block.InvestigationBoard2x4Block;
import br.com.closelook.block.InvestigationBoardBlock;
import br.com.closelook.block.InvestigationBoardBlockEntity;
import br.com.closelook.block.InvestigationDeskBlock;
import br.com.closelook.block.InvestigationDeskBlockEntity;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.core.DocumentManager;
import br.com.closelook.document.DocAccess;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentRules;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.document.StampDesign;
import br.com.closelook.item.StampItem;
import br.com.closelook.registry.ModBlocks;
import br.com.closelook.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.nio.file.Files;
import java.util.Arrays;
import java.util.UUID;

/** Carimbos, mesas por madeira com gavetas, Arquivo empilhável, quadros 1x2/2x4 e o atalho do gravador. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class ExpansionGameTests {
    private static final String EMPTY = "empty";
    private static final Actor ANA = new Actor(UUID.randomUUID(), "Ana", false, false);

    private ExpansionGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static byte[] square() {
        byte[] p = new byte[StampDesign.SIZE * StampDesign.SIZE];
        for (int y = 4; y < 20; y++)
            for (int x = 4; x < 20; x++) if (x == 4 || y == 4 || x == 19 || y == 19 || x == y) p[y * StampDesign.SIZE + x] = 1;
        return p;
    }

    @GameTest(template = EMPTY)
    public static void stampIdentityRevealsCopies(GameTestHelper h) {
        byte[] px = square();
        check(h, StampDesign.validPixels(px), "desenho válido");
        check(h, !StampDesign.validPixels(new byte[StampDesign.SIZE * StampDesign.SIZE]), "carimbo vazio é inválido");
        check(h, !StampDesign.validPixels(new byte[10]), "tamanho errado é inválido");
        check(h, StampDesign.validColor(StampDesign.INKS[0]) && !StampDesign.validColor(0x123456), "só tintas da paleta");
        int color = StampDesign.INKS[0];
        int[] a = new int[px.length], b = new int[px.length], a2 = new int[px.length];
        int varied = 0;
        for (int i = 0; i < px.length; i++) {
            if (px[i] == 0) continue;
            a[i] = StampDesign.shade(color, 1234L, i);
            a2[i] = StampDesign.shade(color, 1234L, i);
            b[i] = StampDesign.shade(color, 98765L, i);
            if (a[i] != color) varied++;
        }
        check(h, Arrays.equals(a, a2), "mesma identidade imprime igual");
        check(h, !Arrays.equals(a, b), "mesmo desenho com outra identidade imprime diferente (cópia aparece)");
        check(h, varied > 0, "alguns pixels saem com tom alterado");

        ItemStack stack = new ItemStack(ModItems.STAMP.get());
        check(h, StampDesign.of(stack) == null, "carimbo novo vem em branco");
        StampDesign d = new StampDesign(UUID.randomUUID(), px, color, 42L);
        d.write(stack);
        check(h, d.sameDesign(StampDesign.of(stack)), "desenho e identidade ficam no item");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void stampLayerCannotBeForged(GameTestHelper h) throws Exception {
        DocumentStorage s = new DocumentStorage(Files.createTempDirectory("closelook-stamp"));
        Document d = DocumentManager.create(s, 100, ANA, DocumentType.PRINTED_PAGE, "Ofício", null).document();
        DocAccess acc = new DocAccess(d, true, true);
        StampDesign real = new StampDesign(UUID.randomUUID(), square(), StampDesign.INKS[1], 777L);

        DocumentPage page = DocumentPage.blank();
        page.layers.add(DocumentLayer.stamp(real, 20, 20));
        CompoundTag raw = page.save();
        check(h, DocumentRules.sanitize(raw, d.type(), x -> true) != null, "impressão válida passa na validação");

        int rev = d.revision();
        check(h, DocumentManager.savePage(s, acc, ANA, 0, rev, raw, id -> null).status() == BoardStatus.NO_PERMISSION,
                "sem o carimbo no inventário não dá para carimbar");

        // Cliente adulterado: manda outra semente e outro desenho; o servidor grava o do item.
        DocumentPage forged = DocumentPage.blank();
        DocumentLayer l = DocumentLayer.stamp(real, 20, 20);
        l.stampSeed = 1L;
        l.stampPixels = square();
        l.stampPixels[0] = 1;
        forged.layers.add(l);
        check(h, DocumentManager.savePage(s, acc, ANA, 0, rev, forged.save(), id -> id.equals(real.id()) ? real : null).ok(),
                "com o carimbo, salva");
        DocumentLayer saved = s.get(d.id()).pages().get(0).layers.get(0);
        check(h, saved.stampSeed == 777L && Arrays.equals(saved.stampPixels, real.pixels()), "servidor grava o desenho do item");

        // Depois de carimbado, a impressão fica mesmo sem o carimbo e não pode ser trocada.
        DocumentPage again = DocumentPage.load(s.get(d.id()).pages().get(0).save());
        again.layers.get(0).stampSeed = 5L;
        again.layers.get(0).x = 40;
        check(h, DocumentManager.savePage(s, acc, ANA, 0, s.get(d.id()).revision(), again.save(), id -> null).ok(),
                "mover uma impressão existente não precisa do carimbo");
        DocumentLayer moved = s.get(d.id()).pages().get(0).layers.get(0);
        check(h, moved.stampSeed == 777L && moved.x == 40, "impressão mantém a identidade ao ser movida");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void woodDesksHaveDrawers(GameTestHelper h) {
        check(h, ModBlocks.DESKS.size() == 11, "11 madeiras vanilla");
        ServerLevel level = h.getLevel();
        InvestigationDeskBlock block = ModBlocks.DESKS.get("cherry").get();
        BlockPos main = h.absolutePos(new BlockPos(2, 1, 2));
        BlockState ms = block.defaultBlockState().setValue(InvestigationDeskBlock.FACING, Direction.SOUTH)
                .setValue(InvestigationDeskBlock.PART, DeskPart.MAIN);
        level.setBlock(main, ms, Block.UPDATE_ALL);
        level.setBlock(InvestigationDeskBlock.partnerPos(main, ms), ms.setValue(InvestigationDeskBlock.PART, DeskPart.SIDE), Block.UPDATE_ALL);
        check(h, level.getBlockEntity(main) instanceof InvestigationDeskBlockEntity, "mesa de cerejeira tem block entity");
        InvestigationDeskBlockEntity be = (InvestigationDeskBlockEntity) level.getBlockEntity(main);
        check(h, be.drawers().getContainerSize() == 18, "duas gavetas de 9");
        be.drawers().setItem(3, new ItemStack(Items.PAPER, 5));
        InvestigationDeskBlockEntity copy = new InvestigationDeskBlockEntity(main, ms);
        copy.load(be.saveWithoutMetadata());
        check(h, copy.drawers().getItem(3).getCount() == 5, "gavetas persistem");

        Vec3 low = new Vec3(main.getX() + 0.5, main.getY() + 0.4, main.getZ() + 1.0);
        Vec3 top = new Vec3(main.getX() + 0.5, main.getY() + 1.0, main.getZ() + 0.5);
        check(h, InvestigationDeskBlock.isDrawerHit(main, new BlockHitResult(low, Direction.SOUTH, main, false)), "parte de baixo: gavetas");
        check(h, !InvestigationDeskBlock.isDrawerHit(main, new BlockHitResult(top, Direction.UP, main, false)), "tampo: editor");
        level.setBlock(main, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        check(h, !level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(main).inflate(2))
                .isEmpty(), "quebrar a mesa derruba o que estava nas gavetas");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void archiveStacksAndGrows(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ArchiveBlock block = ModBlocks.ARCHIVES.get("metal").get();
        BlockPos base = h.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(base, block.defaultBlockState(), Block.UPDATE_ALL);
        check(h, ArchiveBlock.capacity(level, base) == 15, "um bloco: 15 espaços");
        ArchiveBlockEntity root = (ArchiveBlockEntity) level.getBlockEntity(base);
        for (int i = 0; i < 10; i++) root.add(UUID.randomUUID());
        level.setBlock(base.above(), block.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(base.above(2), block.defaultBlockState(), Block.UPDATE_ALL);
        check(h, ArchiveBlock.capacity(level, base) == 45, "três blocos: 45 espaços");
        check(h, ArchiveBlock.root(level, base.above(2)).equals(base), "a raiz é o bloco de baixo");
        check(h, level.getBlockState(base).getValue(ArchiveBlock.SEGMENT) == ArchiveSegment.BOTTOM
                && level.getBlockState(base.above()).getValue(ArchiveBlock.SEGMENT) == ArchiveSegment.MIDDLE
                && level.getBlockState(base.above(2)).getValue(ArchiveBlock.SEGMENT) == ArchiveSegment.TOP, "modelo segue a posição na pilha");
        for (int i = 0; i < 30; i++) root.add(UUID.randomUUID());
        check(h, root.folders().size() == 40, "40 pastas na pilha");

        // Tira o bloco do meio: a parte de baixo fica com 15 e a de cima recebe até 15.
        level.setBlock(base.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        ArchiveBlockEntity upper = (ArchiveBlockEntity) level.getBlockEntity(base.above(2));
        check(h, root.folders().size() == 15, "parte de baixo fica com o que cabe: " + root.folders().size());
        check(h, upper.folders().size() == 15, "parte de cima recebe o excedente: " + upper.folders().size());
        check(h, level.getBlockState(base).getValue(ArchiveBlock.SEGMENT) == ArchiveSegment.SINGLE, "bloco sozinho volta ao modelo completo");

        // Outro Arquivo não se junta.
        level.setBlock(base.above(), ModBlocks.ARCHIVES.get("oak").get().defaultBlockState(), Block.UPDATE_ALL);
        check(h, ArchiveBlock.capacity(level, base) == 15, "madeiras diferentes não se juntam");
        level.setBlock(base.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);

        // Colocar um bloco embaixo: as pastas passam para a nova raiz.
        BlockPos under = base.above(2).below();
        level.setBlock(under, block.defaultBlockState(), Block.UPDATE_ALL);
        ArchiveBlockEntity newRoot = (ArchiveBlockEntity) level.getBlockEntity(ArchiveBlock.root(level, base.above(2)));
        check(h, newRoot != null && newRoot.folders().size() >= 15, "pastas vão para a raiz da pilha");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void boardSizes1x2And2x4(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        InvestigationBoard2x4Block big = ModBlocks.INVESTIGATION_BOARD_2X4.get();
        check(h, big.size().parts.size() == 8 && big.size().width == 4 && big.size().height == 2, "2x4: 8 partes");
        BlockPos origin = h.absolutePos(new BlockPos(5, 1, 2));
        Direction facing = Direction.NORTH;
        for (BoardPart part : big.size().parts) {
            BlockState st = big.defaultBlockState().setValue(InvestigationBoardBlock.FACING, facing).setValue(InvestigationBoard2x4Block.PART, part);
            level.setBlock(big.posOf(origin, facing, part), st, Block.UPDATE_ALL);
        }
        check(h, level.getBlockEntity(origin) instanceof InvestigationBoardBlockEntity, "origem do 2x4 tem block entity");
        check(h, big.originOf(big.posOf(origin, facing, BoardPart.TOP_4), level.getBlockState(big.posOf(origin, facing, BoardPart.TOP_4)))
                .equals(origin), "canto oposto aponta para a origem");
        level.destroyBlock(big.posOf(origin, facing, BoardPart.BOTTOM_3), false);
        for (BoardPart part : big.size().parts)
            check(h, level.getBlockState(big.posOf(origin, facing, part)).isAir(), "quebrar uma parte remove o 2x4 inteiro");

        InvestigationBoard1x2Block small = ModBlocks.INVESTIGATION_BOARD_1X2.get();
        check(h, small.size().parts.size() == 2 && small.size().height == 1, "1x2: 2 partes lado a lado");
        BlockPos o2 = h.absolutePos(new BlockPos(1, 2, 2));
        for (BoardPart part : small.size().parts) {
            BlockState st = small.defaultBlockState().setValue(InvestigationBoardBlock.FACING, facing).setValue(InvestigationBoard1x2Block.PART, part);
            level.setBlock(small.posOf(o2, facing, part), st, Block.UPDATE_ALL);
        }
        check(h, small.posOf(o2, facing, BoardPart.BOTTOM_RIGHT).getY() == o2.getY(), "1x2 fica na mesma altura");
        check(h, level.getBlockEntity(o2) instanceof InvestigationBoardBlockEntity, "origem do 1x2 tem block entity");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void recorderIsPlaceableAndStampLookup(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "Gravadora"));
        player.getInventory().clearContent();
        // O gravador deixou de abrir investigações: agora é o item do bloco do gravador (grava e toca só no chão).
        check(h, ModItems.PORTABLE_RECORDER.get().getBlock() == ModBlocks.RECORDER.get(), "gravador é colocável como bloco");
        StampDesign d = new StampDesign(UUID.randomUUID(), square(), StampDesign.INKS[0], 3L);
        ItemStack st = new ItemStack(ModItems.STAMP.get());
        d.write(st);
        player.getInventory().add(st);
        check(h, StampItem.held(player, d.id()) != null && StampItem.held(player, UUID.randomUUID()) == null, "carimbo procurado pelo UUID");
        player.getInventory().clearContent();
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void modPhotoImageIsServed(GameTestHelper h) throws Exception {
        var server = h.getLevel().getServer();
        var owner = FakePlayerFactory.get(h.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "Fotografa"));
        var other = FakePlayerFactory.get(h.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "Visitante"));
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(40, 20, java.awt.image.BufferedImage.TYPE_3BYTE_BGR);
        img.setRGB(3, 3, 0xFF8800);
        // Imagem única por execução: o mundo de teste persiste e a mesma imagem já teria outro "dono".
        img.setRGB(5, 5, new java.util.Random().nextInt(0xFFFFFF));
        img.setRGB(6, 5, (int) (System.nanoTime() & 0xFFFFFF));
        byte[] png = br.com.closelook.compat.PhotoImages.toPng(img);
        DocumentStorage docs = DocumentStorage.get(server);
        Actor a = new Actor(owner.getUUID(), "Fotografa", false, false);
        var r = br.com.closelook.core.ExternalImport.importPhoto(docs, 1000, a, png, "Foto", "camera:image",
                br.com.closelook.compat.CompatLevel.NATIVE, "camera:image", null, false);
        check(h, r.ok(), "foto importada: " + r.status());
        String hash = r.document().pages().get(0).layers.get(0).image;
        try {
            check(h, br.com.closelook.core.ImageTransfer.allowed(owner, hash, null), "quem anexou vê a foto");
            br.com.closelook.core.ImageTransfer.request(owner, hash, null);
            var ctx = br.com.closelook.network.DocContext.board(UUID.randomUUID(), UUID.randomUUID(),
                    br.com.closelook.network.AccessContext.RECORDER);
            check(h, !br.com.closelook.core.ImageTransfer.allowed(other, hash, ctx), "quem não tem acesso não vê");
            br.com.closelook.core.ImageTransfer.request(other, hash, ctx);
        } catch (RuntimeException e) {
            h.fail("pedido de imagem lançou " + e);
        }
        check(h, docs.readImage(hash).length > 0, "PNG legível no disco");
        h.succeed();
    }
}
