package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.audio.*;
import br.com.closelook.block.*;
import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.core.WorldDocuments;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.entity.DocumentPileEntity;
import br.com.closelook.entity.WallDocumentEntity;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.item.PortableRecorderItem;
import br.com.closelook.item.RecorderRemoteItem;
import br.com.closelook.registry.ModBlocks;
import br.com.closelook.registry.ModEntities;
import br.com.closelook.registry.ModItems;
import br.com.closelook.world.WallLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.*;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Gravador colocável, fitas, copiadora, controle remoto, papéis espalhados na parede e pilha soterrada. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class RecorderGameTests {
    private static final String EMPTY = "empty";
    private static final Actor ANA = new Actor(UUID.randomUUID(), "Ana", false, false);

    private RecorderGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static ItemStack tape(CassetteTier t) {
        return new ItemStack(ModItems.CASSETTES.get(t).get());
    }

    private static void afterRealTime(GameTestHelper h, long ms, Runnable then) {
        long end = System.nanoTime() + ms * 1_000_000;
        h.startSequence().thenWaitUntil(() -> {
            if (System.nanoTime() < end) throw new net.minecraft.gametest.framework.GameTestAssertException("esperando o relógio");
        }).thenExecute(then);
    }

    private static RecorderBlockEntity placeRecorder(GameTestHelper h, BlockPos rel) {
        h.setBlock(rel.below(), Blocks.STONE);
        h.setBlock(rel, ModBlocks.RECORDER.get().defaultBlockState().setValue(RecorderBlock.FACING, Direction.NORTH));
        return (RecorderBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(rel));
    }

    @GameTest(template = EMPTY)
    public static void recordingNeverOverwritesAndPersists(GameTestHelper h) throws IOException {
        Recording r = new Recording(UUID.randomUUID(), CassetteTier.NORMAL.capacityMs);
        UUID bob = UUID.randomUUID();
        check(h, r.append(1000, bob, 200, new byte[]{1, 2, 3}, 1000), "quadro dentro da sessão entra");
        check(h, !r.append(500, bob, 200, new byte[]{1}, 1000), "nunca grava antes do fim do que já existe");
        check(h, !r.append(CassetteTier.NORMAL.capacityMs, bob, 200, new byte[]{1}, 0), "nada passa da capacidade");
        r.extendTo(1500);
        r.extendTo(900);
        check(h, r.lengthMs() == 1500, "comprimento só cresce");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        r.write(new DataOutputStream(bytes));
        Recording back = Recording.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        check(h, back.id().equals(r.id()) && back.lengthMs() == 1500 && back.frameCount() == 1
                && back.speakers().equals(List.of(bob)), "gravação persiste exatamente");
        Recording c = r.copy(UUID.randomUUID());
        check(h, !c.id().equals(r.id()) && c.frameCount() == r.frameCount() && c.lengthMs() == r.lengthMs(), "cópia exata com outra identidade");
        byte[] corrupt = bytes.toByteArray();
        corrupt[0] = 0;
        try {
            Recording.read(new DataInputStream(new ByteArrayInputStream(corrupt)));
            h.fail("arquivo corrompido deveria ser recusado");
        } catch (IOException expected) {
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void recorderButtonsMapToModel(GameTestHelper h) {
        BlockPos pos = new BlockPos(10, 64, 10);
        for (Direction f : Direction.Plane.HORIZONTAL) {
            for (int i = 0; i < 4; i++) {
                float u = (RecorderBlock.BUTTON_U[i][0] + RecorderBlock.BUTTON_U[i][1]) / 2 / 16f;
                float v = (RecorderBlock.BUTTON_V0 + RecorderBlock.BUTTON_V1) / 2 / 16f;
                // inverso de RecorderBlock.local
                double x, z;
                switch (f) {
                    case SOUTH -> { x = u; z = 1 - v; }
                    case EAST -> { z = 1 - u; x = 1 - v; }
                    case WEST -> { z = u; x = v; }
                    default -> { x = 1 - u; z = v; }
                }
                Vec3 hit = new Vec3(pos.getX() + x, pos.getY() + 5.5 / 16, pos.getZ() + z);
                check(h, RecorderBlock.buttonAt(f, pos, hit) == RecorderBlock.Button.values()[i], f + ": botão " + i);
            }
            Vec3 body = new Vec3(pos.getX() + 0.5, pos.getY() + 2 / 16.0, pos.getZ() + 0.5);
            check(h, RecorderBlock.buttonAt(f, pos, body) == null, f + ": corpo não é botão");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100000)
    public static void recorderRecordsPlaysAndRewinds(GameTestHelper h) {
        RecorderBlockEntity be = placeRecorder(h, new BlockPos(2, 2, 2));
        check(h, be != null, "gravador colocado tem block entity");
        check(h, !be.record(null), "sem fita não grava");
        ItemStack t = tape(CassetteTier.NORMAL);
        check(h, be.insert(t) && t.isEmpty(), "fita entra");
        check(h, be.getBlockState().getValue(RecorderBlock.HAS_TAPE), "bloco mostra a fita");
        check(h, !be.play(null), "fita virgem não toca");
        check(h, be.record(null) && be.mode() == RecorderMode.RECORDING, "começa a gravar");
        UUID bob = UUID.randomUUID();
        Vec3 c = Vec3.atCenterOf(be.getBlockPos());
        RecorderSessions.capture(h.getLevel().dimension(), c.add(2, 0, 0), bob, new byte[]{9, 9, 9}, 48);
        RecorderSessions.capture(h.getLevel().dimension(), c.add(100, 0, 0), UUID.randomUUID(), new byte[]{1}, 48);
        long began = System.nanoTime();
        // a fita anda pelo relógio, não pelos ticks (o servidor os acelera quando recupera atraso)
        afterRealTime(h, 1000, () -> {
            long real = (System.nanoTime() - began) / 1_000_000;
            be.stop(null);
            check(h, be.mode() == RecorderMode.IDLE, "parou");
            int len = be.lengthMs();
            check(h, len >= 800 && Math.abs(len - real) < 200, "fita andou com o tempo (" + len + " de " + real + " ms)");
            Recording rec = RecordingStore.get(h.getLevel().getServer()).get(Cassette.recording(be.tape()));
            check(h, rec != null && rec.frameCount() == 1 && rec.speakers().equals(List.of(bob)), "só a voz perto entrou");
            check(h, Files.isRegularFile(RecordingStore.get(h.getLevel().getServer()).dir().resolve(rec.id() + ".clrc")),
                    "gravação já está no disco ao parar");
            // Gravar de novo continua do fim (não grava por cima)
            check(h, be.record(null), "grava de novo");
            be.stop(null);
            check(h, be.lengthMs() >= len, "segunda gravação começa no fim");
            // Tocar no fim repete os últimos 5 s; sem rebobinar fica no fim
            check(h, be.play(null) && be.mode() == RecorderMode.PLAYING, "toca");
            int head = be.headMs();
            check(h, head >= Math.max(0, be.lengthMs() - RecorderBlockEntity.REPLAY_TAIL_MS) - 50, "no fim, toca os últimos 5 s");
            be.stop(null);
            // Com fita curta (< 5 s) tocar começa do 0 e parar logo deixa a cabeça no 0; põe no fim para não depender do relógio.
            Cassette.setHead(be.tape(), be.lengthMs());
            be.rewind(null);
            check(h, be.rewinding() && Cassette.head(be.tape()) > 0, "rebobinar leva tempo (não é instantâneo)");
            spin(h, be);
            check(h, !be.rewinding() && Cassette.head(be.tape()) == 0, "rebobinar volta ao começo");
            // Redstone: 15 grava, 14 para, 3 rebobina, 2 toca
            be.redstone(15);
            check(h, be.mode() == RecorderMode.RECORDING, "redstone 15 grava");
            be.redstone(14);
            check(h, be.mode() == RecorderMode.IDLE, "redstone 14 para");
            be.redstone(2);
            check(h, be.mode() == RecorderMode.PLAYING, "redstone 2 toca");
            be.redstone(3);
            spin(h, be);
            check(h, be.mode() == RecorderMode.IDLE && Cassette.head(be.tape()) == 0, "redstone 3 rebobina");
            // Quebrar devolve o gravador com a fita dentro
            ItemStack drop = RecorderBlock.drop(be);
            check(h, Cassette.recording(PortableRecorderItem.tape(drop)) != null, "item guarda a fita");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 100000)
    public static void recorderStopsAtTapeEnd(GameTestHelper h) {
        RecorderBlockEntity be = placeRecorder(h, new BlockPos(2, 2, 2));
        ItemStack t = tape(CassetteTier.NORMAL);
        Recording rec = RecordingStore.get(h.getLevel().getServer()).create(CassetteTier.NORMAL);
        Cassette.setRecording(t, rec.id());
        rec.extendTo(CassetteTier.NORMAL.capacityMs - 500);
        Cassette.setLength(t, CassetteTier.NORMAL.capacityMs - 500);
        be.insert(t);
        check(h, be.record(null), "grava no último meio segundo");
        afterRealTime(h, 1500, () -> {
            check(h, be.mode() == RecorderMode.IDLE, "parou sozinho no fim da fita");
            check(h, Cassette.full(be.tape()), "fita cheia");
            check(h, !be.record(null), "fita cheia não grava");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 100000)
    public static void tapeDeckCopiesInRealTime(GameTestHelper h) {
        h.setBlock(new BlockPos(2, 2, 2), ModBlocks.TAPE_DECK.get().defaultBlockState());
        TapeDeckBlockEntity deck = (TapeDeckBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(2, 2, 2)));
        RecordingStore store = RecordingStore.get(h.getLevel().getServer());
        Recording rec = store.create(CassetteTier.NORMAL);
        rec.append(0, UUID.randomUUID(), 255, new byte[]{4, 5}, 0);
        rec.extendTo(600);
        ItemStack src = tape(CassetteTier.NORMAL);
        Cassette.setRecording(src, rec.id());
        Cassette.setLength(src, 600);
        Cassette.setLabel(src, "Depoimento");
        deck.slots().setItem(0, src);
        deck.slots().setItem(1, tape(CassetteTier.LARGE));
        check(h, !deck.start(null), "tipos diferentes não copiam");
        ItemStack used = tape(CassetteTier.NORMAL);
        Cassette.setLength(used, 100);
        deck.slots().setItem(1, used);
        check(h, !deck.start(null), "destino usado não é sobrescrito");
        deck.slots().setItem(1, tape(CassetteTier.NORMAL));
        check(h, deck.start(null) && deck.copying(), "cópia começa");
        check(h, Cassette.blank(deck.slots().getItem(1)), "cópia não é instantânea");
        afterRealTime(h, 800, () -> {
            check(h, !deck.copying(), "cópia terminou depois do tempo do áudio");
            ItemStack out = deck.slots().getItem(1);
            UUID id = Cassette.recording(out);
            check(h, id != null && !id.equals(rec.id()), "cópia tem gravação própria");
            Recording copy = store.get(id);
            check(h, copy != null && copy.frameCount() == 1 && Cassette.length(out) == 600
                    && Cassette.label(out).equals("Depoimento"), "cópia exata");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public static void remoteStartsLinkedRecorder(GameTestHelper h) {
        RecorderBlockEntity be = placeRecorder(h, new BlockPos(2, 2, 2));
        be.insert(tape(CassetteTier.EXTENDED));
        var player = FakePlayerFactory.get(h.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "Espiao"));
        ItemStack remote = new ItemStack(ModItems.RECORDER_REMOTE.get());
        check(h, !RecorderRemoteItem.trigger(player, remote), "sem vínculo não aciona");
        RecorderRemoteItem.link(remote, GlobalPos.of(h.getLevel().dimension(), be.getBlockPos()));
        check(h, RecorderRemoteItem.trigger(player, remote) && be.mode() == RecorderMode.RECORDING, "controle começa a gravar");
        be.stop(null);
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public static void wallSpreadsSheetsAndPicksTheLookedOne(GameTestHelper h) throws IOException {
        DocumentStorage s = new DocumentStorage(Files.createTempDirectory("closelook-wall"));
        BlockPos wallRel = new BlockPos(2, 2, 2);
        h.setBlock(wallRel, Blocks.STONE);
        BlockPos wall = h.absolutePos(wallRel);
        var level = h.getLevel();
        List<Document> docs = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            var r = DocumentManager.create(s, 100, ANA, i == 4 ? DocumentType.SMALL_NOTE : DocumentType.PRINTED_PAGE, "P" + i, null);
            docs.add(r.document());
        }
        ItemStack st = new ItemStack(ModItems.DOCUMENT.get());
        DocumentItem.bind(st, docs.get(0));
        WallDocumentEntity e = WallDocumentEntity.create(level, wall.relative(Direction.NORTH), Direction.NORTH,
                WorldDocuments.sheetFor(docs.get(0), st, ANA.id(), 1));
        level.addFreshEntity(e);
        for (int i = 1; i < 5; i++) {
            ItemStack x = new ItemStack(ModItems.DOCUMENT.get());
            DocumentItem.bind(x, docs.get(i));
            boolean ok = e.add(WorldDocuments.sheetFor(docs.get(i), x, ANA.id(), i * 31));
            check(h, ok == (i < WallLayout.MAX), "papel " + i + (i < WallLayout.MAX ? " cabe" : " não cabe"));
        }
        check(h, e.sheets().size() == WallLayout.MAX && e.displays().size() == WallLayout.MAX, "quatro papéis na parede");
        CompoundTag saved = e.saveWithoutId(new CompoundTag());
        WallDocumentEntity copy = new WallDocumentEntity(ModEntities.WALL_DOCUMENT.get(), level);
        copy.load(saved);
        check(h, copy.sheets().size() == WallLayout.MAX, "papéis espalhados persistem");
        // O raio que passa no centro de cada papel acerta aquele papel
        List<CompoundTag> sheets = e.displays();
        List<float[]> sizes = new ArrayList<>();
        for (CompoundTag t : sheets) sizes.add(WallLayout.halfSize(t));
        for (int i = 0; i < sheets.size(); i++) {
            Vec3[] c = WallLayout.corners(e.position(), e.getYRot(), sheets, i, sizes.get(i)[0], sizes.get(i)[1]);
            Vec3 center = c[0].add(c[2]).scale(0.5);
            Vec3 eye = center.add(0, 0, -2);
            int picked = WallLayout.pick(eye, new Vec3(0, 0, 1), e.position(), e.getYRot(), sheets, sizes, 8);
            check(h, picked >= 0, "olhando o papel " + i + " acerta algum papel");
            check(h, picked == i, "olhando o centro do papel " + i + " escolhe ele (veio " + picked + ")");
        }
        {
            // Chão: área de cada folha do tamanho dela (nota pequena, página grande), girando com a pilha.
            CompoundTag note = new CompoundTag(), pageS = new CompoundTag();
            note.putString("type", "SMALL_NOTE"); note.putInt("seed", 7);
            pageS.putString("type", "PRINTED_PAGE"); pageS.putInt("seed", 7);
            float wn = br.com.closelook.world.PileLayout.hitWidth(List.of(note)), wp = br.com.closelook.world.PileLayout.hitWidth(List.of(pageS));
            check(h, wn < wp && wp < 1.0f, "hitbox do chão: nota " + wn + " menor que página " + wp);
            Vec3[] pc = br.com.closelook.world.PileLayout.corners(Vec3.ZERO, 90, List.of(pageS), 0, 0);
            Vec3 mid = pc[0].add(pc[2]).scale(0.5);
            check(h, br.com.closelook.world.PileLayout.pick(mid.add(0, 2, 0), new Vec3(0, -1, 0), Vec3.ZERO, 90, List.of(pageS), 8) == 0
                    && br.com.closelook.world.PileLayout.pick(new Vec3(0.7, 2, 0.7), new Vec3(0, -1, 0), Vec3.ZERO, 90, List.of(pageS), 8) < 0,
                    "clique no chão só pega onde a folha está");
        }
        List<Vec3[]> quads = WallLayout.quads(e.position(), e.getYRot(), sheets);
        for (int a = 0; a < quads.size(); a++)
            for (int b = a + 1; b < quads.size(); b++)
                check(h, !WallLayout.overlap(quads.get(a), quads.get(b), e.getDirection()), "papéis " + a + " e " + b + " não se sobrepõem");
        // Um segundo ponto no mesmo lugar não pode cobrir os papéis espalhados deste
        WallDocumentEntity neighbor = WallDocumentEntity.create(level, e.getPos(), e.getDirection(),
                WorldDocuments.sheetFor(docs.get(4), st, ANA.id(), 9));
        check(h, neighbor.collidesWithNeighbors(neighbor.quadsWith(null)), "papel encostado em outro é recusado");
        check(h, e.remove(docs.get(2).id()) != null && e.sheets().size() == WallLayout.MAX - 1, "retira um papel só");
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public static void buriedPileDropsButCauldronDoesNot(GameTestHelper h) throws IOException {
        DocumentStorage s = new DocumentStorage(Files.createTempDirectory("closelook-bury"));
        var level = h.getLevel();
        Document d = DocumentManager.create(s, 100, ANA, DocumentType.TRANSCRIPTION, "Transcrição", null).document();
        check(h, DocumentType.TRANSCRIPTION.handwritten(), "transcrição é escrita à mão");
        ItemStack st = new ItemStack(ModItems.DOCUMENT.get());
        DocumentItem.bind(st, d);
        BlockPos a = new BlockPos(1, 1, 1), b = new BlockPos(3, 1, 1);
        h.setBlock(a, Blocks.STONE);
        h.setBlock(b, Blocks.STONE);
        DocumentPileEntity buried = pile(h, a, d, st);
        Document d2 = DocumentManager.create(s, 100, ANA, DocumentType.SMALL_NOTE, "Nota", null).document();
        ItemStack st2 = new ItemStack(ModItems.DOCUMENT.get());
        DocumentItem.bind(st2, d2);
        DocumentPileEntity kept = pile(h, b, d2, st2);
        h.setBlock(a.above(), Blocks.STONE);
        h.setBlock(b.above(), Blocks.CAULDRON);
        h.succeedWhen(() -> {
            if (!buried.isRemoved()) h.fail("bloco inteiro em cima derruba os papéis");
            boolean dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(a.above())).inflate(2))
                    .stream().anyMatch(i -> d.id().equals(DocumentItem.documentId(i.getItem())));
            if (!dropped) h.fail("papel soterrado vira item");
            if (kept.isRemoved()) h.fail("caldeirão não derruba os papéis");
        });
    }

    @GameTest(template = EMPTY)
    public static void signatureStampIsWideAndSubtle(GameTestHelper h) {
        var sig = br.com.closelook.document.StampDesign.Shape.SIGNATURE;
        byte[] px = new byte[sig.length()];
        for (int x = 2; x < 54; x++) px[6 * sig.w + x] = 1;
        check(h, br.com.closelook.document.StampDesign.validPixels(px), "assinatura 56x12 é válida");
        check(h, sig.w > sig.h * 3, "assinatura é fina e larga");
        var d = new br.com.closelook.document.StampDesign(UUID.randomUUID(), px, br.com.closelook.document.StampDesign.INKS[1], 77L);
        check(h, d.width() == 56 && d.height() == 12 && d.ink(10, 6) && !d.ink(10, 7), "grade da assinatura");
        var layer = br.com.closelook.document.DocumentLayer.stamp(d, 0, 0);
        check(h, layer.baseWidth() == 56 * br.com.closelook.document.StampDesign.UNIT, "camada usa a largura da assinatura");
        int color = br.com.closelook.document.StampDesign.INKS[0];
        int maxNormal = 0, minMagnified = 999;
        for (int i = 0; i < 2000; i++) {
            int a = br.com.closelook.document.StampDesign.shade(color, 99L, i);
            if (a == color) continue;
            int b = br.com.closelook.document.StampDesign.shade(color, 99L, i, true);
            maxNormal = Math.max(maxNormal, Math.abs(((a >> 8) & 0xFF) - ((color >> 8) & 0xFF)));
            minMagnified = Math.min(minMagnified, Math.abs(((b >> 8) & 0xFF) - ((color >> 8) & 0xFF)));
        }
        check(h, maxNormal > 0 && maxNormal <= 9, "a olho nu a variação é sutil (" + maxNormal + ")");
        check(h, minMagnified >= 20, "com a lupa a variação fica visível (" + minMagnified + ")");
        ItemStack st = new ItemStack(ModItems.SIGNATURE_STAMP.get());
        check(h, ((br.com.closelook.item.StampItem) st.getItem()).shape() == sig, "item de assinatura tem o formato largo");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void evidenceRegistryKeepsExactIdentity(GameTestHelper h) {
        byte[] px = new byte[24 * 24];
        for (int i = 0; i < 40; i++) px[i * 7 % px.length] = 1;
        var d = new br.com.closelook.document.StampDesign(UUID.randomUUID(), px, br.com.closelook.document.StampDesign.INKS[2], 123456789L);
        br.com.closelook.core.EvidenceRegistry reg = new br.com.closelook.core.EvidenceRegistry();
        reg.addStamp(d, ANA.id(), "Ana");
        UUID rec = UUID.randomUUID();
        reg.addRecording(rec, CassetteTier.LARGE, ANA.id(), "Ana", null);
        reg.updateRecording(rec, 4321, "Interrogatório");
        var back = br.com.closelook.core.EvidenceRegistry.load(reg.save(new CompoundTag()));
        check(h, back.stamp(d.id()) != null && back.stamp(d.id()).design().sameDesign(d), "carimbo restaurável com a mesma identidade");
        var r = back.recording(rec);
        check(h, r != null && r.capacityMs == CassetteTier.LARGE.capacityMs && r.lengthMs == 4321 && r.label.equals("Interrogatório"),
                "gravação registrada com ID, duração e etiqueta");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void savedDataIsWrittenAtomicallyWithBackup(GameTestHelper h) throws IOException {
        java.nio.file.Path dir = Files.createTempDirectory("closelook-safe");
        java.io.File file = dir.resolve("closelook_evidence.dat").toFile();
        br.com.closelook.core.EvidenceRegistry reg = new br.com.closelook.core.EvidenceRegistry();
        reg.addRecording(UUID.randomUUID(), CassetteTier.NORMAL, ANA.id(), "Ana", null);
        br.com.closelook.core.SafeData.write(reg, file);
        check(h, file.isFile() && !reg.isDirty(), "primeira gravação");
        check(h, !Files.exists(dir.resolve("closelook_evidence.dat.tmp")), "sem temporário sobrando");
        reg.addRecording(UUID.randomUUID(), CassetteTier.LARGE, ANA.id(), "Ana", null);
        br.com.closelook.core.SafeData.write(reg, file);
        java.nio.file.Path bak = dir.resolve("closelook_evidence.dat.bak");
        check(h, Files.isRegularFile(bak), "versão anterior guardada como .bak");
        var prev = br.com.closelook.core.EvidenceRegistry.load(net.minecraft.nbt.NbtIo.readCompressed(bak.toFile()).getCompound("data"));
        var now = br.com.closelook.core.EvidenceRegistry.load(net.minecraft.nbt.NbtIo.readCompressed(file).getCompound("data"));
        check(h, prev.recordings().size() == 1 && now.recordings().size() == 2, ".bak tem a versão anterior e o arquivo a atual");
        h.succeed();
    }

    /** Roda os ticks do gravador até terminar de rebobinar (no máximo 400). */
    private static void spin(GameTestHelper h, RecorderBlockEntity be) {
        for (int i = 0; i < 400 && be.rewinding(); i++)
            RecorderBlockEntity.serverTick(h.getLevel(), be.getBlockPos(), be.getBlockState(), be);
    }

    @GameTest(template = EMPTY)
    public static void recorderRewindTakesSecondsAndTooltipShowsState(GameTestHelper h) {
        RecorderBlockEntity be = placeRecorder(h, new BlockPos(2, 2, 2));
        ItemStack t = tape(CassetteTier.LARGE);
        Recording rec = RecordingStore.get(h.getLevel().getServer()).create(CassetteTier.LARGE);
        Cassette.setRecording(t, rec.id());
        rec.extendTo(CassetteTier.LARGE.capacityMs);
        Cassette.setLength(t, CassetteTier.LARGE.capacityMs);
        Cassette.setHead(t, CassetteTier.LARGE.capacityMs);
        check(h, Cassette.needsRewind(t) && !Cassette.isCopy(t), "fita no fim precisa rebobinar e é original");
        be.insert(t);
        be.rewind(null);
        int ticks = 0;
        while (be.rewinding() && ticks < 1000) {
            RecorderBlockEntity.serverTick(h.getLevel(), be.getBlockPos(), be.getBlockState(), be);
            ticks++;
        }
        check(h, ticks >= 100 && ticks <= 220, "20 min de fita rebobinam em alguns segundos (" + ticks + " ticks)");
        check(h, !Cassette.needsRewind(be.tape()), "rebobinada");
        // Parar no meio interrompe
        Cassette.setHead(be.tape(), 60_000);
        be.rewind(null);
        RecorderBlockEntity.serverTick(h.getLevel(), be.getBlockPos(), be.getBlockState(), be);
        be.stop(null);
        check(h, !be.rewinding() && Cassette.head(be.tape()) == 60_000 - Cassette.REWIND_MS_PER_TICK, "parar interrompe o rebobinar");
        check(h, CassetteTier.NORMAL.capacityMs == 5 * 60_000, "fita normal tem 5 minutos");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void pencilRewindsTapeInOtherHand(GameTestHelper h) {
        var player = h.makeMockPlayer();
        ItemStack pencil = new ItemStack(ModItems.PENCIL.get());
        ItemStack t = tape(CassetteTier.NORMAL);
        Cassette.setLength(t, 10_000);
        Cassette.setHead(t, 10_000);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, pencil);
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, t);
        check(h, br.com.closelook.item.PencilItem.tapeInOtherHand(player, net.minecraft.world.InteractionHand.MAIN_HAND) == t,
                "acha a fita na outra mão");
        pencil.getItem().onUseTick(h.getLevel(), player, pencil, 71999);
        check(h, Cassette.head(t) == 10_000 - Cassette.PENCIL_MS_PER_TICK, "cada tick segurando rebobina um pouco");
        for (int i = 0; i < 10; i++) pencil.getItem().onUseTick(h.getLevel(), player, pencil, 71998 - i);
        check(h, Cassette.head(t) == 0 && !Cassette.needsRewind(t), "lápis rebobina até o começo");
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
        check(h, br.com.closelook.item.PencilItem.tapeInOtherHand(player, net.minecraft.world.InteractionHand.MAIN_HAND).isEmpty(),
                "sem fita, o lápis não faz nada");
        ItemStack copy = tape(CassetteTier.NORMAL);
        Cassette.setCopy(copy, true);
        check(h, Cassette.isCopy(copy), "cópia marcada");
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public static void placedCassetteDropsWhenBuried(GameTestHelper h) {
        BlockPos a = new BlockPos(1, 1, 1);
        h.setBlock(a, Blocks.STONE);
        BlockPos base = h.absolutePos(a);
        var e = new br.com.closelook.entity.PlacedCassetteEntity(ModEntities.PLACED_CASSETTE.get(), h.getLevel());
        e.moveTo(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5, 0, 0);
        ItemStack t = tape(CassetteTier.EXTENDED);
        Cassette.setLabel(t, "Prova 7");
        e.setStack(t);
        h.getLevel().addFreshEntity(e);
        check(h, !e.shouldDrop(), "fita apoiada fica");
        check(h, br.com.closelook.entity.PlacedCassetteEntity.placeable(new ItemStack(ModItems.PENCIL.get())), "lápis também fica na mesa");
        h.setBlock(a.above(), Blocks.STONE);
        h.succeedWhen(() -> {
            if (!e.isRemoved()) h.fail("bloco inteiro em cima derruba a fita");
            boolean dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(base.above()).inflate(2))
                    .stream().anyMatch(i -> "Prova 7".equals(Cassette.label(i.getItem())));
            if (!dropped) h.fail("fita soterrada vira item com a etiqueta");
        });
    }

    @GameTest(template = EMPTY)
    public static void photoFramesHoldPhotosInCells(GameTestHelper h) throws IOException {
        DocumentStorage s = new DocumentStorage(Files.createTempDirectory("closelook-frame"));
        BlockPos wallRel = new BlockPos(2, 2, 2);
        h.setBlock(wallRel, Blocks.STONE);
        BlockPos wallAbs = h.absolutePos(wallRel);
        var frame = br.com.closelook.entity.PhotoFrameEntity.wall(h.getLevel(), wallAbs, Direction.NORTH, ANA.id());
        check(h, frame.isWall() && frame.capacity() == 4 && frame.survives(), "moldura de parede presa");
        h.getLevel().addFreshEntity(frame);
        java.util.List<Document> photos = new ArrayList<>();
        String hash;
        try {
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(8, 8, java.awt.image.BufferedImage.TYPE_INT_RGB);
            img.setRGB(1, 1, 0xC0FFEE);
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            javax.imageio.ImageIO.write(img, "png", png);
            var prepared = br.com.closelook.document.ImageStore.prepare(png.toByteArray());
            s.storeImage(prepared, ANA.id(), 1L);
            hash = prepared.hash();
        } catch (br.com.closelook.document.ImageStore.ImageException e) {
            h.fail("png recusado: " + e.problem);
            return;
        }
        for (int i = 0; i < 5; i++) {
            Document ph = DocumentManager.create(s, 100, ANA, DocumentType.PHOTO, "Foto " + i, hash).document();
            check(h, ph != null, "fotografia criada");
            photos.add(ph);
        }
        check(h, frame.put(3, sheet(photos.get(0))), "foto entra na célula escolhida");
        check(h, frame.slot(3) != null && frame.slot(0) == null, "célula 3 (embaixo à direita)");
        for (int i = 1; i < 4; i++) check(h, frame.put(3, sheet(photos.get(i))), "ocupada: vai para a próxima livre");
        check(h, !frame.put(0, sheet(photos.get(4))), "moldura cheia com 4");
        check(h, frame.sheets().size() == 4 && frame.sheet(photos.get(0).id()) != null, "PaperHolder enxerga as fotos");
        // Olhar: quem está à frente olhando para a célula de cima à esquerda (do ponto de vista dele)
        Vec3 o = frame.position();
        float[] cell = br.com.closelook.world.FrameLayout.wallCell(0);
        // frente da moldura virada para o norte (-z): a direita de quem olha é +x no mundo? calcula pelo layout
        org.joml.Vector4f p = br.com.closelook.world.FrameLayout.frame(frame.getYRot(), true)
                .transform(new org.joml.Vector4f(cell[0], cell[1], 0, 1));
        Vec3 target = o.add(p.x, p.y, p.z);
        Vec3 eye = target.add(0, 0, -2);
        float[] hit = br.com.closelook.world.FrameLayout.look(o, frame.getYRot(), true, eye, target.subtract(eye).normalize());
        check(h, hit != null && br.com.closelook.world.FrameLayout.wallSlotAt(hit[0], hit[1]) == 0, "olhar escolhe a célula certa");
        // Recorte por célula: limitado a 0..1, ordenado, aparece no desenho, salva, e some ao retirar a foto.
        int cs = frame.slotOf(photos.get(1).id());
        frame.setCrop(cs, new float[]{0.6f, 0.9f, 0.1f, -0.5f});
        float[] c = frame.crop(cs);
        check(h, c != null && c[0] == 0.1f && c[1] == 0f && c[2] == 0.6f && c[3] == 0.9f, "recorte limitado e ordenado");
        frame.setCrop(cs, new float[]{0.5f, 0.5f, 0.505f, 0.9f});
        check(h, frame.crop(cs) == null, "recorte minúsculo volta ao centralizado");
        frame.setCrop(cs, new float[]{0.1f, 0.2f, 0.7f, 0.8f});
        CompoundTag shown = frame.displays()[cs];
        check(h, shown.getBoolean("fill") && shown.getList("crop", net.minecraft.nbt.Tag.TAG_FLOAT).size() == 4, "desenho recebe o recorte");
        check(h, frame.displays()[frame.slotOf(photos.get(2).id())].getBoolean("fill")
                && !frame.displays()[frame.slotOf(photos.get(2).id())].contains("crop"), "sem recorte: preenche centralizado");
        frame.remove(photos.get(0).id());
        check(h, frame.slot(3) == null && !frame.isRemoved(), "retirar a foto deixa a moldura no lugar");
        CompoundTag saved = new CompoundTag();
        frame.saveWithoutId(saved);
        var back = new br.com.closelook.entity.PhotoFrameEntity(ModEntities.PHOTO_FRAME.get(), h.getLevel());
        back.load(saved);
        check(h, back.isWall() && back.sheets().size() == 3 && back.slot(3) == null, "salva e carrega as células");
        float[] bc = back.crop(cs);
        check(h, bc != null && Math.abs(bc[0] - 0.1f) < 1e-6 && Math.abs(bc[3] - 0.8f) < 1e-6, "recorte salvo e carregado");
        back.remove(photos.get(1).id());
        check(h, back.crop(cs) == null, "retirar a foto apaga o recorte da célula");
        check(h, br.com.closelook.entity.PhotoFrameEntity.sanitize(new float[]{Float.NaN, 0, 1, 1}) == null, "recorte inválido recusado");
        Document notPhoto = DocumentManager.create(s, 100, ANA, DocumentType.SMALL_NOTE, "Nota", null).document();
        check(h, !br.com.closelook.entity.PhotoFrameEntity.accepts(notPhoto), "só fotografias");
        // Porta-retrato de mesa: uma foto, precisa de apoio
        BlockPos deskRel = new BlockPos(4, 1, 4);
        h.setBlock(deskRel, Blocks.OAK_SLAB);
        BlockPos d = h.absolutePos(deskRel);
        var desk = br.com.closelook.entity.PhotoFrameEntity.desk(h.getLevel(), d.getX() + 0.5, d.getY() + 0.5, d.getZ() + 0.5, 0, ANA.id());
        check(h, !desk.isWall() && desk.capacity() == 1 && desk.survives(), "porta-retrato apoiado na laje");
        check(h, desk.put(0, sheet(photos.get(4))) && !desk.put(0, sheet(photos.get(1))), "porta-retrato leva uma foto");
        frame.discard();
        h.succeed();
    }

    /** Fila do download espaçado: pedaços de 30 KB, pedido repetido não duplica, sair do jogo limpa. */
    @GameTest(template = EMPTY)
    public static void imageDownloadQueueIsPaced(GameTestHelper h) {
        UUID who = UUID.randomUUID();
        byte[] big = new byte[br.com.closelook.core.ImageTransfer.DOWNLOAD_CHUNK * 7 + 123];
        int parts = br.com.closelook.core.ImageTransfer.enqueue(who, "a".repeat(40), big, 512, 400);
        check(h, parts == 8 && br.com.closelook.core.ImageTransfer.queued(who) == 8, "8 pedaços na fila");
        br.com.closelook.core.ImageTransfer.enqueue(who, "a".repeat(40), big, 512, 400);
        check(h, br.com.closelook.core.ImageTransfer.queued(who) == 8, "pedido repetido não duplica");
        br.com.closelook.core.ImageTransfer.enqueue(who, "b".repeat(40), new byte[10], 1, 1);
        check(h, br.com.closelook.core.ImageTransfer.queued(who) == 9, "outra imagem entra no fim");
        check(h, br.com.closelook.core.ImageTransfer.CHUNKS_PER_TICK == 2, "2 pedaços por tick");
        br.com.closelook.core.ImageTransfer.forget(who);
        check(h, br.com.closelook.core.ImageTransfer.queued(who) == 0, "sair limpa a fila");
        h.succeed();
    }

    private static br.com.closelook.world.PaperSheet sheet(Document d) {
        ItemStack st = new ItemStack(ModItems.DOCUMENT.get());
        DocumentItem.bind(st, d);
        return WorldDocuments.sheetFor(d, st, ANA.id(), 1);
    }

    @GameTest(template = EMPTY)
    public static void drinkwareFillsDrinksAndLeavesResidue(GameTestHelper h) {
        var player = h.makeMockPlayer();
        ItemStack cup = new ItemStack(ModItems.DRINKWARE.get(br.com.closelook.item.DrinkwareItem.Kind.WINE).get());
        check(h, !br.com.closelook.world.Drink.filled(cup), "taça começa vazia");
        ItemStack potion = net.minecraft.world.item.alchemy.PotionUtils.setPotion(new ItemStack(net.minecraft.world.item.Items.POTION),
                net.minecraft.world.item.alchemy.Potions.STRENGTH);
        check(h, br.com.closelook.world.Drink.pourable(potion), "poção pode ser servida");
        check(h, br.com.closelook.world.Drink.pourable(new ItemStack(net.minecraft.world.item.Items.COCOA_BEANS)), "cacau vira café");
        check(h, !br.com.closelook.world.Drink.pourable(new ItemStack(net.minecraft.world.item.Items.STONE)), "pedra não é bebida");
        check(h, br.com.closelook.world.Drink.container(potion).is(net.minecraft.world.item.Items.GLASS_BOTTLE), "sobra a garrafa");
        br.com.closelook.world.Drink.fill(cup, potion);
        check(h, br.com.closelook.world.Drink.filled(cup) && br.com.closelook.world.Drink.contents(cup).is(net.minecraft.world.item.Items.POTION),
                "taça guarda a poção");
        br.com.closelook.world.Drink.markDrunk(cup, player);
        check(h, !br.com.closelook.world.Drink.filled(cup) && br.com.closelook.world.Drink.dirty(cup), "depois de beber fica vazia e suja");
        var r = br.com.closelook.world.Drink.residue(cup);
        check(h, r != null && !r.coffee() && r.drink().is(net.minecraft.world.item.Items.POTION)
                && r.drinker().equals(player.getGameProfile().getName()), "resíduo lembra a bebida e quem bebeu");
        String name = "Poção de Força";
        String part = br.com.closelook.world.Drink.partial(name, r.seed());
        check(h, part.length() == name.length() && part.equals(br.com.closelook.world.Drink.partial(name, r.seed())), "parcial é estável");
        int shown = 0;
        for (int i = 0; i < part.length(); i++) if (part.charAt(i) == name.charAt(i)) shown++;
        check(h, shown > 0 && shown < name.length() || name.length() < 3, "só parte do nome aparece");
        ItemStack mug = new ItemStack(ModItems.DRINKWARE.get(br.com.closelook.item.DrinkwareItem.Kind.ESPRESSO).get());
        br.com.closelook.world.Drink.fillCoffee(mug);
        check(h, br.com.closelook.world.Drink.isCoffee(mug), "xícara com café");
        check(h, br.com.closelook.entity.PlacedCassetteEntity.placeable(mug), "xícara pode ficar na mesa");
        h.succeed();
    }

    private static ItemStack potion(net.minecraft.world.item.alchemy.Potion p) {
        return net.minecraft.world.item.alchemy.PotionUtils.setPotion(new ItemStack(net.minecraft.world.item.Items.POTION), p);
    }

    @GameTest(template = EMPTY)
    public static void labCodesSeasoningAndSamples(GameTestHelper h) {
        String kStrength = br.com.closelook.world.Liquids.key(false, potion(net.minecraft.world.item.alchemy.Potions.STRENGTH));
        String kPoison = br.com.closelook.world.Liquids.key(false, potion(net.minecraft.world.item.alchemy.Potions.POISON));
        check(h, !kStrength.equals(kPoison), "poções diferentes têm chaves diferentes");
        check(h, java.util.Arrays.equals(br.com.closelook.world.Liquids.colorCode(kStrength), br.com.closelook.world.Liquids.colorCode(kStrength)),
                "código de cores é fixo");
        check(h, !java.util.Arrays.equals(br.com.closelook.world.Liquids.colorCode(kStrength), br.com.closelook.world.Liquids.colorCode(kPoison)),
                "líquidos diferentes, cores diferentes");
        String dna = br.com.closelook.world.Liquids.dna("Bob325");
        check(h, dna.length() == br.com.closelook.world.Liquids.DNA_LETTERS && dna.equals(br.com.closelook.world.Liquids.dna("bob325"))
                && !dna.equals(br.com.closelook.world.Liquids.dna("Ana")) && dna.chars().allMatch(c -> "ACGT".indexOf(c) >= 0), "DNA fixo por nome");
        // Copo de leite temperado com até 5 líquidos diferentes
        ItemStack cup = new ItemStack(ModItems.DRINKWARE.get(br.com.closelook.item.DrinkwareItem.Kind.GLASS).get());
        check(h, br.com.closelook.world.Drink.season(cup, potion(net.minecraft.world.item.alchemy.Potions.POISON), "X")
                == br.com.closelook.world.Drink.SeasonResult.EMPTY_CUP, "copo vazio não tempera");
        br.com.closelook.world.Drink.fill(cup, new ItemStack(net.minecraft.world.item.Items.MILK_BUCKET));
        var potions = java.util.List.of(net.minecraft.world.item.alchemy.Potions.POISON, net.minecraft.world.item.alchemy.Potions.SLOWNESS,
                net.minecraft.world.item.alchemy.Potions.WEAKNESS, net.minecraft.world.item.alchemy.Potions.HARMING,
                net.minecraft.world.item.alchemy.Potions.NIGHT_VISION);
        for (var pt : potions)
            check(h, br.com.closelook.world.Drink.season(cup, potion(pt), "Envenenador") == br.com.closelook.world.Drink.SeasonResult.OK, "tempero aceito");
        check(h, br.com.closelook.world.Drink.season(cup, potion(net.minecraft.world.item.alchemy.Potions.LEAPING), "X")
                == br.com.closelook.world.Drink.SeasonResult.FULL, "sexto líquido recusado");
        check(h, br.com.closelook.world.Drink.additives(cup).size() == 5, "5 temperos");
        var player = h.makeMockPlayer();
        br.com.closelook.world.Drink.markDrunk(cup, player);
        var r = br.com.closelook.world.Drink.residue(cup);
        check(h, r != null && r.additives().size() == 5, "resíduo guarda os temperos");
        var sample = br.com.closelook.core.LabService.sampleOf(cup, h.getLevel().random);
        check(h, sample != null && sample.source() == br.com.closelook.item.SampleItem.Source.CUP && sample.liquids().size() == 6
                && sample.dnaName().equals(player.getName().getString()) && sample.code().startsWith("AM-"), "amostra do copo: 6 líquidos e DNA");
        ItemStack tube = new ItemStack(ModItems.TEST_TUBE.get());
        check(h, br.com.closelook.core.LabService.sampleOf(tube, h.getLevel().random) == null, "tubo vazio não tem amostra");
        br.com.closelook.world.Drink.fill(tube, potion(net.minecraft.world.item.alchemy.Potions.STRENGTH));
        var ts = br.com.closelook.core.LabService.sampleOf(tube, h.getLevel().random);
        check(h, ts != null && ts.dnaName().isEmpty() && ts.liquids().size() == 1 && ts.liquids().get(0).key().equals(kStrength),
                "tubo: só o líquido");
        ItemStack vial = new ItemStack(ModItems.SEASONING_VIAL.get());
        br.com.closelook.world.Drink.fill(vial, potion(net.minecraft.world.item.alchemy.Potions.POISON));
        br.com.closelook.world.Drink.setFiller(vial, "Carla");
        var vs = br.com.closelook.core.LabService.sampleOf(vial, h.getLevel().random);
        check(h, vs != null && vs.source() == br.com.closelook.item.SampleItem.Source.VIAL && vs.dnaName().equals("Carla"), "frasco: DNA de quem encheu");
        check(h, br.com.closelook.world.Drink.setDnaName(vial, "Falso"), "administração troca o DNA");
        check(h, br.com.closelook.world.Drink.filler(vial).equals("Falso"), "DNA falso gravado");
        check(h, br.com.closelook.entity.PlacedCassetteEntity.placeable(vial) && br.com.closelook.entity.PlacedCassetteEntity.placeable(tube),
                "frasco e tubo ficam na mesa");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void typewriterTypesAndLetterKeepsPages(GameTestHelper h) {
        var IH = net.minecraft.world.InteractionHand.MAIN_HAND;
        BlockPos rel = new BlockPos(1, 1, 1);
        h.setBlock(rel, ModBlocks.TYPEWRITER.get());
        BlockPos abs = h.absolutePos(rel);
        var be = (TypewriterBlockEntity) h.getLevel().getBlockEntity(abs);
        var player = FakePlayerFactory.get(h.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "Datilografa"));
        player.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() - 1.5);
        var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(abs), Direction.NORTH, abs, false);
        var state = h.getLevel().getBlockState(abs);
        // Sem folha: não datilografa
        player.setItemInHand(IH, ItemStack.EMPTY);
        state.use(h.getLevel(), player, IH, hit);
        check(h, be.sheet().isEmpty(), "sem folha não há o que datilografar");
        // Papel comum vira folha no rolo
        player.setItemInHand(IH, new ItemStack(net.minecraft.world.item.Items.PAPER, 3));
        h.getLevel().getBlockState(abs).use(h.getLevel(), player, IH, hit);
        check(h, DocumentItem.isBlank(be.sheet()) && player.getMainHandItem().getCount() == 2
                && h.getLevel().getBlockState(abs).getValue(TypewriterBlock.PAPER), "folha colocada no rolo");
        // Clique vazio: a folha vira página datilografada do jogador
        player.setItemInHand(IH, ItemStack.EMPTY);
        h.getLevel().getBlockState(abs).use(h.getLevel(), player, IH, hit);
        check(h, DocumentItem.isDocument(be.sheet()), "folha datilografada virou documento");
        UUID docId = DocumentItem.documentId(be.sheet());
        Document d = DocumentStorage.get(h.getLevel().getServer()).get(docId);
        check(h, d != null && d.type() == DocumentType.PRINTED_PAGE && d.isOwner(player.getUUID()), "página datilografada do jogador");
        var ctx = br.com.closelook.network.DocContext.typewriter(abs, docId);
        check(h, br.com.closelook.core.DocumentAccess.resolve(player, ctx).edit(), "quem datilografa edita a folha");
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        ctx.write(buf);
        var back = br.com.closelook.network.DocContext.read(buf);
        check(h, back.kind() == ctx.kind() && back.typewriterPos().equals(abs) && back.elementId().equals(docId), "contexto da máquina vai e volta");
        player.moveTo(abs.getX() + 30, abs.getY(), abs.getZ());
        check(h, !br.com.closelook.core.DocumentAccess.resolve(player, ctx).read(), "longe da máquina não abre a folha");
        player.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() - 1.5);
        // Agachado e vazio: tira a folha
        player.setShiftKeyDown(true);
        h.getLevel().getBlockState(abs).use(h.getLevel(), player, IH, hit);
        player.setShiftKeyDown(false);
        int slot = -1;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
            if (docId.equals(DocumentItem.documentId(player.getInventory().getItem(i)))) slot = i;
        check(h, be.sheet().isEmpty() && slot >= 0 && !h.getLevel().getBlockState(abs).getValue(TypewriterBlock.PAPER), "folha saiu da máquina");
        ItemStack page = player.getInventory().removeItem(slot, 1);

        // Carta: guarda a página, lacra, abre (rompe o lacre) e separa
        var letter = new ItemStack(ModItems.LETTER.get());
        check(h, letter.getMaxStackSize() == 16 && br.com.closelook.item.LetterItem.canInsert(letter, page), "carta vazia aceita a página");
        player.setItemInHand(IH, letter);
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, page);
        letter.use(h.getLevel(), player, IH);
        letter = player.getMainHandItem();
        check(h, br.com.closelook.item.LetterItem.hasContent(letter) && player.getOffhandItem().isEmpty() && letter.getMaxStackSize() == 1, "página dentro da carta");
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(ModItems.WAX_SEAL.get()));
        letter.use(h.getLevel(), player, IH);
        check(h, br.com.closelook.item.LetterItem.seal(letter) == br.com.closelook.item.LetterItem.Seal.SEALED, "carta lacrada com o sinete");
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
        check(h, br.com.closelook.core.DocumentAccess.resolve(player, br.com.closelook.network.DocContext.letter(player.getInventory().selected)).read(),
                "papel da carta pode ser lido");
        letter.use(h.getLevel(), player, IH);
        check(h, br.com.closelook.item.LetterItem.seal(letter) == br.com.closelook.item.LetterItem.Seal.BROKEN
                && br.com.closelook.item.LetterItem.hasContent(letter), "abrir rompe o lacre e o papel continua na carta");
        player.setShiftKeyDown(true);
        letter.use(h.getLevel(), player, IH);
        player.setShiftKeyDown(false);
        boolean back2 = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
            if (docId.equals(DocumentItem.documentId(player.getInventory().getItem(i)))) back2 = true;
        check(h, !br.com.closelook.item.LetterItem.hasContent(letter) && back2, "agachado separa o papel da carta");
        // Carta no mundo: fechada e lacrada no chão; abrir rompe o lacre e ela fica aberta; retirar devolve a carta com o papel
        ItemStack pg = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
            if (docId.equals(DocumentItem.documentId(player.getInventory().getItem(i)))) pg = player.getInventory().removeItem(i, 1);
        var sealedLetter = new ItemStack(ModItems.LETTER.get());
        br.com.closelook.item.LetterItem.setContent(sealedLetter, pg);
        sealedLetter.getOrCreateTagElement(br.com.closelook.item.LetterItem.TAG).putByte("seal", (byte) 1);
        BlockPos floor = h.absolutePos(new BlockPos(3, 1, 3));
        h.getLevel().setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        player.moveTo(floor.getX() + 0.5, floor.getY() + 1, floor.getZ() - 1.5);
        boolean placed = WorldDocuments.place(player, sealedLetter, floor, Direction.UP, Vec3.atCenterOf(floor).add(0, 0.5, 0));
        var pile = WorldDocuments.pileAt(h.getLevel(), floor.above());
        check(h, placed && sealedLetter.isEmpty() && pile != null && pile.sheet(docId) != null, "carta fechada no chão");
        check(h, "LETTER".equals(pile.display().get(0).getString("type")) && pile.display().get(0).contains("letter")
                && pile.display().get(0).getString("title").isEmpty(), "carta fechada não mostra o título de dentro");
        WorldDocuments.open(player, pile, docId);
        var shown = pile.display().get(0);
        check(h, "LETTER_OPEN".equals(shown.getString("type")) && shown.getCompound("letter").getByte("seal") == 2, "abrir no chão rompe o lacre e abre a carta");
        check(h, WorldDocuments.take(player, pile.getUUID(), docId), "carta retirada do chão");
        ItemStack backLetter = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
            if (player.getInventory().getItem(i).getItem() instanceof br.com.closelook.item.LetterItem) backLetter = player.getInventory().getItem(i);
        check(h, docId.equals(DocumentItem.documentId(br.com.closelook.item.LetterItem.content(backLetter)))
                && br.com.closelook.item.LetterItem.isOpen(backLetter), "carta volta aberta e com o papel");
        // Na parede
        BlockPos wallBlock = h.absolutePos(new BlockPos(5, 2, 5));
        h.getLevel().setBlockAndUpdate(wallBlock, Blocks.STONE.defaultBlockState());
        player.moveTo(wallBlock.getX() + 0.5, wallBlock.getY(), wallBlock.getZ() - 1.5);
        boolean onWall = WorldDocuments.place(player, backLetter, wallBlock, Direction.NORTH, Vec3.atCenterOf(wallBlock).add(0, 0, -0.5));
        var walls = h.getLevel().getEntitiesOfClass(WallDocumentEntity.class, new AABB(wallBlock).inflate(1.5));
        check(h, onWall && !walls.isEmpty() && "LETTER_OPEN".equals(walls.get(0).displays().get(0).getString("type")), "carta aberta na parede");
        // Visual: cor de corante, coração e foguinho
        var heart = new ItemStack(ModItems.LETTER.get());
        br.com.closelook.item.LetterItem.setLook(heart, br.com.closelook.item.LetterItem.Style.HEART, br.com.closelook.item.LetterItem.WHITE);
        int blue = br.com.closelook.item.LetterItem.dyeColor(net.minecraft.world.item.DyeColor.BLUE);
        check(h, br.com.closelook.item.LetterItem.style(heart) == br.com.closelook.item.LetterItem.Style.HEART && blue != 0xFFFFFF
                && (blue & 0xFF) > ((blue >> 16) & 0xFF), "carta colorida e carta com coração");
        check(h, br.com.closelook.registry.ModSounds.TYPEWRITER_KEY.isPresent(), "som das teclas registrado");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void labAnalyzerMakesReportAndVisualizer(GameTestHelper h) {
        BlockPos rel = new BlockPos(1, 1, 1);
        h.setBlock(rel, ModBlocks.LAB_ANALYZER.get());
        var be = (br.com.closelook.block.LabAnalyzerBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(rel));
        check(h, be != null, "analisador tem bloco-entidade");
        var player = h.makeMockPlayer();
        ItemStack sample = new ItemStack(ModItems.SAMPLE.get());
        br.com.closelook.item.SampleItem.write(sample, new br.com.closelook.item.SampleItem.Data("AM-TEST1", br.com.closelook.item.SampleItem.Source.CUP,
                java.util.List.of(new br.com.closelook.item.SampleItem.Liquid("minecraft:milk_bucket", "Leite")), "Bob325"));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sample);
        be.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        check(h, !be.sample().isEmpty() && player.getMainHandItem().isEmpty(), "amostra entrou");
        check(h, h.getBlockState(rel).getValue(br.com.closelook.block.LabAnalyzerBlock.WORKING), "analisador trabalhando");
        for (int i = 0; i < 10; i++) be.serverTick();
        check(h, be.progress() == 10 && be.report().isEmpty(), "análise demora");
        check(h, be.percent() == 0, "tela mostra 0% no começo");
        for (int i = 0; i < br.com.closelook.block.LabAnalyzerBlockEntity.ANALYSIS_TICKS / 2 - 10; i++) be.serverTick();
        check(h, be.percent() == 50, "tela mostra 50% na metade: " + be.percent());
        be.finish();
        // O laudo sai como papel do Close Look, travado para edição, com o visualizador e os códigos escritos.
        check(h, be.percent() == 100, "tela mostra OK com o laudo pronto");
        UUID docId = br.com.closelook.item.DocumentItem.documentId(be.report());
        check(h, docId != null, "laudo é um papel");
        var doc = br.com.closelook.document.DocumentStorage.get(h.getLevel().getServer()).get(docId);
        check(h, doc != null && doc.isEditLocked() && doc.title().contains("AM-TEST1"), "papel do laudo travado");
        check(h, doc.type() == DocumentType.LAB_REPORT, "laudo usa o papel timbrado do laboratório");
        var jogador = new br.com.closelook.core.SharingManager.Actor(UUID.randomUUID(), "Jogador", false, false);
        check(h, !br.com.closelook.core.DocumentManager.create(br.com.closelook.document.DocumentStorage.get(h.getLevel().getServer()), 100,
                jogador, DocumentType.LAB_REPORT, "Falso", null).ok() && !DocumentType.LAB_REPORT.creatable(), "jogador não cria laudo falso");
        String dnaPretty = br.com.closelook.world.Liquids.dnaPretty(br.com.closelook.world.Liquids.dna("Bob325"));
        boolean hasImage = false, hasDna = false, leaksName = false;
        for (var l : doc.pages().get(0).layers) {
            if (l.kind == br.com.closelook.document.DocumentLayer.Kind.IMAGE) hasImage = true;
            if (l.kind == br.com.closelook.document.DocumentLayer.Kind.TEXT && l.text.contains(dnaPretty)) hasDna = true;
            if (l.kind == br.com.closelook.document.DocumentLayer.Kind.TEXT && (l.text.contains("Bob325") || l.text.contains("Leite"))) leaksName = true;
        }
        check(h, hasImage && hasDna && !leaksName, "papel tem visualizador e DNA, sem nomes: img=" + hasImage + " dna=" + hasDna + " nome=" + leaksName);
        var notAdmin = new br.com.closelook.core.SharingManager.Actor(UUID.randomUUID(), "Leitor", false, false);
        var owner = new br.com.closelook.core.SharingManager.Actor(doc.owner(), "Dono", false, false);
        check(h, !br.com.closelook.core.DocumentManager.canEdit(doc, notAdmin, false) && !br.com.closelook.core.DocumentManager.canEdit(doc, owner, true),
                "ninguém (fora a administração) edita o laudo");
        check(h, !h.getBlockState(rel).getValue(br.com.closelook.block.LabAnalyzerBlock.WORKING), "analisador parou");
        be.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        check(h, be.report().isEmpty(), "laudo retirado");
        check(h, br.com.closelook.core.LabVisualizer.template(h.getLevel().getServer()) != null, "modelo editável do visualizador carregado");
        // Líquido puro (tubo de ensaio): laudo químico, sem DNA, imagem na proporção certa
        ItemStack tubeSample = new ItemStack(ModItems.SAMPLE.get());
        br.com.closelook.item.SampleItem.write(tubeSample, new br.com.closelook.item.SampleItem.Data("AM-TUBE1", br.com.closelook.item.SampleItem.Source.TUBE,
                java.util.List.of(new br.com.closelook.item.SampleItem.Liquid("minecraft:honey_bottle", "Mel")), ""));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tubeSample);
        be.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        be.finish();
        var chem = br.com.closelook.document.DocumentStorage.get(h.getLevel().getServer()).get(br.com.closelook.item.DocumentItem.documentId(be.report()));
        check(h, chem != null && chem.title().contains("químico"), "sem DNA é laudo químico: " + (chem == null ? "?" : chem.title()));
        boolean anyDna = false, chemTitle = false;
        for (var l : chem.pages().get(0).layers) {
            if (l.kind == br.com.closelook.document.DocumentLayer.Kind.TEXT && l.text.contains("DNA")) anyDna = true;
            if (l.kind == br.com.closelook.document.DocumentLayer.Kind.TEXT && l.text.equals("LAUDO QUÍMICO")) chemTitle = true;
            if (l.kind == br.com.closelook.document.DocumentLayer.Kind.IMAGE) {
                var info = br.com.closelook.document.DocumentStorage.get(h.getLevel().getServer()).image(l.image);
                float want = info.width() / (float) info.height(), got = l.imageWidth / l.imageHeight;
                check(h, Math.abs(want - got) < 0.02f, "imagem do laudo sem esticar: " + want + " x " + got);
            }
        }
        check(h, chemTitle && !anyDna, "laudo químico sem nada de DNA");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void drinksNeverKillAndPagesKeepWatermarkAndPrints(GameTestHelper h) {
        var player = h.makeMockPlayer();
        float before = player.getHealth();
        br.com.closelook.world.Drink.applyEffects(player, potion(net.minecraft.world.item.alchemy.Potions.STRONG_HARMING));
        check(h, player.getHealth() == before, "dano instantâneo não vale");
        br.com.closelook.world.Drink.applyEffects(player, potion(net.minecraft.world.item.alchemy.Potions.POISON));
        check(h, player.hasEffect(net.minecraft.world.effect.MobEffects.POISON), "veneno aplica o efeito");
        // Camadas: marca d'água e digital sobrevivem ao salvar; jogador não cria digital verdadeira
        var wm = br.com.closelook.document.DocumentLayer.image("0123456789abcdef0123456789abcdef01234567", 0, 0, 40, 40);
        wm.watermark = true;
        check(h, br.com.closelook.document.DocumentLayer.load(wm.save()).watermark, "marca d'água salva");
        var print = br.com.closelook.document.DocumentLayer.sprite(br.com.closelook.document.DocumentSprite.FINGERPRINT, 10, 10);
        print.printName = "Suspeito";
        print.printReal = true;
        var page = new br.com.closelook.document.DocumentPage();
        page.layers.add(print);
        var clean = br.com.closelook.document.DocumentRules.sanitize(page.save(), DocumentType.PRINTED_PAGE, x -> true);
        check(h, clean != null && clean.layers.get(0).printName.equals("Suspeito") && !clean.layers.get(0).printReal,
                "digital enviada pelo cliente nunca chega verdadeira");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void vintageLampTogglesAndSwivelChairSeats(GameTestHelper h) {
        BlockPos lampRel = new BlockPos(1, 2, 1);
        h.setBlock(lampRel.below(), Blocks.STONE);
        h.setBlock(lampRel, ModBlocks.VINTAGE_LAMP.get());
        var lamp = h.getBlockState(lampRel);
        check(h, lamp.getValue(VintageLampBlock.LIT) && lamp.getLightEmission() == 14, "lâmpada nasce acesa com luz forte");
        var player = h.makeMockPlayer();
        lamp.use(h.getLevel(), player, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(h.absolutePos(lampRel)), Direction.UP, h.absolutePos(lampRel), false));
        check(h, !h.getBlockState(lampRel).getValue(VintageLampBlock.LIT) && h.getBlockState(lampRel).getLightEmission() == 0, "clique apaga");
        // Cadeira giratória
        BlockPos chairRel = new BlockPos(3, 2, 3);
        h.setBlock(chairRel, ModBlocks.CHAIRS.get(SwivelChairBlock.Style.OFFICE).get());
        var be = (SwivelChairBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(chairRel));
        check(h, be != null, "cadeira tem block entity");
        be.setYaw(450f);
        check(h, Math.abs(be.yaw() - 90f) < 0.01f, "ângulo normalizado (450 -> 90)");
        var seat = br.com.closelook.entity.ChairSeatEntity.create(h.getLevel(), h.absolutePos(chairRel), be.yaw());
        h.getLevel().addFreshEntity(seat);
        check(h, br.com.closelook.entity.ChairSeatEntity.at(h.getLevel(), h.absolutePos(chairRel)) == seat, "assento achado na cadeira");
        check(h, seat.chair() == be && Math.abs(seat.chairYaw() - 90f) < 0.01f, "assento segue o ângulo da cadeira");
        be.setYaw(-30f);
        check(h, Math.abs(seat.chairYaw() + 30f) < 0.01f, "girar a cadeira gira o assento");
        CompoundTag tag = be.saveWithoutMetadata();
        check(h, Math.abs(tag.getFloat("Yaw") + 30f) < 0.01f, "ângulo é salvo");
        h.runAfterDelay(2, () -> {
            check(h, seat.isRemoved(), "assento sem ninguém some");
            h.succeed();
        });
    }

    private static DocumentPileEntity pile(GameTestHelper h, BlockPos baseRel, Document d, ItemStack st) {
        BlockPos base = h.absolutePos(baseRel);
        DocumentPileEntity p = new DocumentPileEntity(ModEntities.DOCUMENT_PILE.get(), h.getLevel());
        p.moveTo(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5, 0, 0);
        p.add(WorldDocuments.sheetFor(d, st, ANA.id(), 3));
        h.getLevel().addFreshEntity(p);
        return p;
    }

    private static boolean heard(Recording r, net.minecraft.sounds.SoundEvent e) {
        for (Recording.Sound s : r.sounds()) if (s.id().equals(e.getLocation().toString()) && s.volume() > 0) return true;
        return false;
    }

    /** Blocos, objetos, explosão e toca-discos perto entram na fita; longe e do próprio aparelho, não. */
    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "ambient")
    public static void recorderHearsWhatHappensAround(GameTestHelper h) {
        RecorderBlockEntity be = placeRecorder(h, new BlockPos(2, 2, 2));
        be.insert(tape(CassetteTier.NORMAL));
        check(h, be.record(null), "grava");
        var level = h.getLevel();
        Vec3 c = Vec3.atCenterOf(be.getBlockPos());
        BlockPos near = h.absolutePos(new BlockPos(1, 2, 1));
        level.playSound(null, near, net.minecraft.sounds.SoundEvents.STONE_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 1, 0.8f);
        level.playSound(null, be.getBlockPos(), net.minecraft.sounds.SoundEvents.ANVIL_LAND, net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
        level.playSound(null, c.x + 60, c.y, c.z, net.minecraft.sounds.SoundEvents.BELL_BLOCK, net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
        level.setBlock(near, Blocks.GLASS.defaultBlockState(), 3);
        level.destroyBlock(near, false);
        var song = net.minecraft.sounds.SoundEvents.MUSIC_DISC_CAT;
        level.setBlock(near, Blocks.JUKEBOX.defaultBlockState(), 3);
        var box = (net.minecraft.world.level.block.entity.JukeboxBlockEntity) level.getBlockEntity(near);
        box.setFirstItem(new ItemStack(net.minecraft.world.item.Items.MUSIC_DISC_CAT));
        RecorderBlockEntity[] two = new RecorderBlockEntity[1];
        h.startSequence().thenIdle(30).thenExecute(box::popOutRecord).thenIdle(5).thenExecute(() -> {
                be.stop(null);
                Recording rec = RecordingStore.get(level.getServer()).get(Cassette.recording(be.tape()));
                check(h, heard(rec, net.minecraft.sounds.SoundEvents.STONE_PLACE), "bloco colocado");
                check(h, heard(rec, net.minecraft.sounds.SoundEvents.GLASS_BREAK), "bloco quebrado");
                check(h, !heard(rec, net.minecraft.sounds.SoundEvents.ANVIL_LAND), "o próprio aparelho não");
                check(h, !heard(rec, net.minecraft.sounds.SoundEvents.BELL_BLOCK), "longe demais não");
                int on = 0, off = 0;
                for (Recording.Sound s : rec.sounds()) if (s.id().equals(song.getLocation().toString())) {
                    if (s.volume() > 0) on++;
                    else off++;
                }
                check(h, on == 1 && off == 1, "a música começa e termina uma vez: " + on + "/" + off);
                // outro gravador, gravando perto, ouve esta fita tocando
                RecorderBlockEntity other = placeRecorder(h, new BlockPos(4, 2, 2));
                other.insert(tape(CassetteTier.NORMAL));
                check(h, other.record(null), "segundo gravador grava");
                Cassette.setHead(be.tape(), 0);
                check(h, be.play(null), "toca");
                two[0] = other;
        }).thenIdle(10).thenExecute(() -> {
                    RecorderBlockEntity other = two[0];
                    be.stop(null);
                    other.stop(null);
                    Recording second = RecordingStore.get(level.getServer()).get(Cassette.recording(other.tape()));
                    check(h, heard(second, net.minecraft.sounds.SoundEvents.STONE_PLACE), "fita gravada da outra fita");
        }).thenSucceed();
    }

    @GameTest(template = EMPTY)
    public static void oldTapesStillOpenAndSoundsAreSaved(GameTestHelper h) throws IOException {
        Recording r = new Recording(UUID.randomUUID(), CassetteTier.NORMAL.capacityMs);
        r.append(10, UUID.randomUUID(), 200, new byte[]{1, 2, 3}, 0);
        r.extendTo(5000);
        ByteArrayOutputStream plain = new ByteArrayOutputStream();
        r.write(new DataOutputStream(plain));
        // versão 1: igual, sem as duas contagens do fim
        byte[] v1 = java.util.Arrays.copyOf(plain.toByteArray(), plain.size() - 8);
        v1[7] = 1;
        Recording old = Recording.read(new DataInputStream(new ByteArrayInputStream(v1)));
        check(h, old.frameCount() == 1 && old.soundCount() == 0 && old.lengthMs() == 5000, "fita antiga abre");
        r.appendSound(900, "minecraft:block.stone.place", 0.5f, 0.8f, 0);
        r.appendSound(300, "minecraft:block.glass.break", 1, 1, 0);
        r.appendSound(950, "minecraft:block.stone.place", 0.4f, 0.8f, 0);
        check(h, !r.appendSound(CassetteTier.NORMAL.capacityMs, "minecraft:a", 1, 1, 0), "depois do fim da fita não");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        r.write(new DataOutputStream(out));
        Recording back = Recording.read(new DataInputStream(new ByteArrayInputStream(out.toByteArray())));
        check(h, List.of(back.sounds()).equals(List.of(r.sounds())) && back.sounds()[0].timeMs() == 300, "sons salvos, em ordem");
        check(h, r.copy(UUID.randomUUID()).soundCount() == 3, "a cópia da fita leva os sons");
        h.succeed();
    }

    /** O salvamento automático (em outra thread) nunca deixa no disco uma versão mais velha que a última gravada. */
    @GameTest(template = EMPTY)
    public static void backgroundSaveNeverGoesBack(GameTestHelper h) throws IOException {
        RecordingStore st = RecordingStore.get(h.getLevel().getServer());
        Recording r = st.create(CassetteTier.NORMAL);
        for (int i = 0; i < 40; i++) {
            r.appendSound(i * 10, "minecraft:block.stone.place", 1, 1, 0);
            st.flushLater();
            if (i % 5 == 4) {
                check(h, st.save(r), "grava já");
                try (DataInputStream in = new DataInputStream(Files.newInputStream(st.dir().resolve(r.id() + ".clrc")))) {
                    check(h, Recording.read(in).soundCount() == i + 1, "no disco, a versão de agora: " + i);
                }
            }
        }
        r.appendSound(5000, "minecraft:block.stone.place", 1, 1, 0);
        st.flushLater();
        st.flush();
        try (DataInputStream in = new DataInputStream(Files.newInputStream(st.dir().resolve(r.id() + ".clrc")))) {
            check(h, Recording.read(in).soundCount() == 41, "desligar espera a última versão");
        }
        h.succeed();
    }

    /** Levado no corpo: grava a partir de quem o leva, acompanha os passos, guarda ao parar e para quando largam. */
    @GameTest(template = EMPTY, timeoutTicks = 100000)
    public static void wornRecorderFollowsWhoCarriesIt(GameTestHelper h) {
        var p = FakePlayerFactory.get(h.getLevel(), new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(new byte[]{4, 2}), "Reporter"));
        p.getInventory().clearContent();
        Vec3 from = h.absoluteVec(new Vec3(1.5, 2, 1.5));
        p.setPos(from.x, from.y, from.z);
        ItemStack rec = new ItemStack(ModItems.PORTABLE_RECORDER.get());
        p.getInventory().setItem(5, rec);
        WornRecorder.toggle(p);
        check(h, WornRecorder.state(p, rec) == 0, "sem fita não grava");
        PortableRecorderItem.setTape(rec, tape(CassetteTier.NORMAL));
        WornRecorder.toggle(p);
        check(h, WornRecorder.state(p, rec) == 1, "grava");
        UUID bob = UUID.randomUUID(), eve = UUID.randomUUID();
        Vec3 far = from.add(400, 0, 0);
        RecorderSessions.capture(h.getLevel().dimension(), far, bob, new byte[]{1}, 48);
        p.setPos(far.x, far.y, far.z);
        WornRecorder.tick(p);
        RecorderSessions.capture(h.getLevel().dimension(), far, eve, new byte[]{2}, 48);
        long[] until = {System.nanoTime() + 600_000_000L};
        Runnable wait = () -> {
            if (System.nanoTime() < until[0]) throw new net.minecraft.gametest.framework.GameTestAssertException("esperando o relógio");
        };
        h.startSequence().thenWaitUntil(wait).thenExecute(() -> {
            WornRecorder.tick(p);
            WornRecorder.toggle(p);
            check(h, WornRecorder.state(p, rec) == 0, "a mesma tecla para");
            ItemStack t = PortableRecorderItem.tape(rec);
            Recording r = RecordingStore.get(h.getLevel().getServer()).get(Cassette.recording(t));
            check(h, r != null && r.speakers().equals(List.of(eve)), "só ouviu quem estava perto de onde a pessoa foi");
            check(h, Cassette.length(t) >= 500 && Cassette.head(t) == Cassette.length(t), "a fita guardou o tempo: " + Cassette.length(t));
            WornRecorder.press(p, rec, RecorderBlock.Button.REWIND);
            for (int i = 0; i < 5; i++) WornRecorder.tick(p);
            check(h, Cassette.head(PortableRecorderItem.tape(rec)) == 0 && WornRecorder.state(p, rec) == 0, "rebobina");
            WornRecorder.press(p, rec, RecorderBlock.Button.PLAY);
            check(h, WornRecorder.state(p, rec) == 2, "toca");
            until[0] = System.nanoTime() + (Cassette.length(t) + 150) * 1_000_000L;
        }).thenWaitUntil(wait).thenExecute(() -> {
            WornRecorder.tick(p);
            check(h, WornRecorder.state(p, rec) == 0, "no fim da fita para sozinho");
            // quase no fim da capacidade: grava até acabar e para
            Recording now = RecordingStore.get(h.getLevel().getServer()).get(Cassette.recording(PortableRecorderItem.tape(rec)));
            now.extendTo(CassetteTier.NORMAL.capacityMs - 200);
            WornRecorder.toggle(p);
            check(h, WornRecorder.state(p, rec) == 1, "continua do fim");
            until[0] = System.nanoTime() + 350_000_000L;
        }).thenWaitUntil(wait).thenExecute(() -> {
            WornRecorder.tick(p);
            check(h, WornRecorder.state(p, rec) == 0 && Cassette.full(PortableRecorderItem.tape(rec)), "fita cheia: para sozinho");
            PortableRecorderItem.setTape(rec, tape(CassetteTier.NORMAL));
            WornRecorder.toggle(p);
            p.getInventory().clearContent();
            WornRecorder.tick(p);
            check(h, WornRecorder.state(p, rec) == 0 && WornRecorder.of(p).isEmpty(), "largou: para");
        }).thenSucceed();
    }
}
