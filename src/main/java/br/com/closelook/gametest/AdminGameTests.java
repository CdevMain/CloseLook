package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.admin.AdminManager;
import br.com.closelook.admin.AdminStorage;
import br.com.closelook.admin.DocumentDiff;
import br.com.closelook.admin.NbtJson;
import br.com.closelook.archive.FolderStorage;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.character.CharacterStorage;
import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.InvestigationManager;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.LoreManager;
import br.com.closelook.core.PermissionManager;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.lore.LoreEvent;
import br.com.closelook.lore.LoreObject;
import br.com.closelook.lore.LoreStorage;
import br.com.closelook.question.Question;
import br.com.closelook.question.QuestionStorage;
import br.com.closelook.sharing.InvestigationPermission;
import com.google.gson.Gson;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

/** Fase 10: rastreamento de lore, ferramentas da DM, exportação/importação, duplicatas e gestão. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class AdminGameTests {
    private static final String EMPTY = "empty";
    private static final Actor DM = new Actor(UUID.randomUUID(), "Mestre", true, false);
    private static final Actor ANA = new Actor(UUID.randomUUID(), "Ana", false, false);
    private static final UUID BETO = UUID.randomUUID();
    private static final String DIM = "minecraft:overworld";

    private AdminGameTests() {
    }

    /** Nenhum item sem explicação, nenhum texto faltando, e a busca acha nos dois idiomas. */
    @GameTest(template = EMPTY)
    public static void guideCoversEveryItem(GameTestHelper helper) {
        var topics = br.com.closelook.core.AdminGuide.topics();
        for (var id : net.minecraftforge.registries.ForgeRegistries.ITEMS.getKeys()) {
            if (!id.getNamespace().equals(CloseLook.MODID) && !id.getNamespace().equals(br.com.closelook.core.AdminGuide.BOB)) continue;
            long n = topics.stream().filter(t -> t.covers(id)).count();
            if (n != 1) helper.fail(id + " aparece em " + n + " assuntos do guia");
        }
        for (String lang : List.of("pt_br", "en_us"))
            try (var in = AdminGameTests.class.getResourceAsStream("/assets/closelook/lang/" + lang + ".json")) {
                var all = JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                for (var t : topics) for (String part : List.of("", ".sub", ".text"))
                    if (!all.has("closelook.guide." + t.id() + part)) helper.fail(lang + ": falta o texto de " + t.id() + part);
            } catch (java.io.IOException e) {
                helper.fail(e.toString());
            }
        var glass = topics.stream().filter(t -> t.id().equals("medicine")).findFirst().orElseThrow();
        if (!br.com.closelook.core.AdminGuide.matches(glass, "comprimido") || !br.com.closelook.core.AdminGuide.matches(glass, "syringe")
                || br.com.closelook.core.AdminGuide.matches(glass, "estante")) helper.fail("a busca do guia não acha pelo nome");
        helper.succeed();
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static AdminManager.Stores stores() {
        try {
            return new AdminManager.Stores(new InvestigationStorage(), new DocumentStorage(Files.createTempDirectory("closelook-admin")),
                    new CharacterStorage(), new FolderStorage(), new QuestionStorage(), new LoreStorage(), new AdminStorage());
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = EMPTY)
    public static void loreObjectsAreTrackedByObservation(GameTestHelper h) {
        LoreStorage s = new LoreStorage();
        BlockPos pos = new BlockPos(10, 64, -3);
        check(h, LoreManager.mark(s, new ItemStack(Items.COMPASS, 2), DM.id(), "Mestre", pos, DIM, 1000).status() == BoardStatus.LIMIT_REACHED,
                "pilha com mais de um item não recebe UUID único");
        ItemStack compass = new ItemStack(Items.COMPASS);
        LoreManager.MarkResult r = LoreManager.mark(s, compass, DM.id(), "Mestre", pos, DIM, 1000);
        check(h, r.ok() && r.object().id.equals(LoreManager.idOf(compass)), "UUID individual gravado no item");
        check(h, LoreManager.mark(s, compass, DM.id(), "Mestre", pos, DIM, 1001).status() == BoardStatus.ALREADY_DONE, "não marca duas vezes");
        ItemStack copy = new ItemStack(Items.COMPASS);
        LoreManager.mark(s, copy, DM.id(), "Mestre", pos, DIM, 1002);
        check(h, !LoreManager.idOf(copy).equals(LoreManager.idOf(compass)), "cada exemplar tem UUID próprio");

        LoreObject o = r.object();
        check(h, LoreManager.tagMatches(compass, o), "contorno sincronizado no item");
        o.color = 0x00FF00;
        check(h, !LoreManager.tagMatches(compass, o), "mudança de cor é detectada para atualizar o item");
        LoreManager.applyTag(compass, o);
        check(h, LoreManager.colorOf(compass) == 0x00FF00 && LoreManager.outlineOf(compass), "cor aplicada");

        LoreManager.record(s, o, new LoreEvent(2000, LoreEvent.Kind.PICKUP, ANA.id(), "Ana", 1, 64, 1, DIM, ""));
        LoreManager.record(s, o, new LoreEvent(3000, LoreEvent.Kind.DROP, ANA.id(), "Ana", 2, 64, 2, DIM, ""));
        check(h, LoreManager.pickupKind(o, BETO) == LoreEvent.Kind.TRANSFER, "pegar o que outro largou é transferência");
        check(h, LoreManager.pickupKind(o, ANA.id()) == LoreEvent.Kind.PICKUP, "pegar de volta o próprio é coleta");
        LoreManager.record(s, o, new LoreEvent(4000, LoreEvent.Kind.TRANSFER, BETO, "Beto", 2, 64, 2, DIM, ""));
        check(h, BETO.equals(o.lastHolder) && o.involved.containsKey(ANA.id()) && o.involved.containsKey(BETO), "portador e envolvidos");

        int before = o.events.size();
        check(h, !LoreManager.sighting(s, o, BETO, "Beto", new BlockPos(5, 64, 5), DIM, 5000), "avistamento parado não vira evento");
        check(h, o.events.size() == before && o.lastSeen.x() == 5, "mas atualiza a última localização observada");
        check(h, LoreManager.sighting(s, o, BETO, "Beto", new BlockPos(5, 64, 5), "minecraft:the_nether", 6000), "troca de dimensão vira evento");
        check(h, LoreManager.duplicate(s, o, BETO, "Beto", pos, DIM, "Ana, Beto", 7000), "duplicação registrada");
        check(h, !LoreManager.duplicate(s, o, BETO, "Beto", pos, DIM, "Ana, Beto", 8000), "aviso não se repete em seguida");

        LoreStorage back = LoreStorage.load(s.save(new CompoundTag()));
        LoreObject b = back.get(o.id);
        check(h, b != null && b.events.size() == o.events.size() && b.color == 0x00FF00 && BETO.equals(b.lastHolder), "lore persiste");
        check(h, LoreManager.parseColor("#ffaa00") == 0xFFAA00 && LoreManager.parseColor("zz") < 0, "cor hexadecimal validada");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void exportImportRoundTrip(GameTestHelper h) {
        AdminManager.Stores a = stores();
        Investigation inv = InvestigationManager.create(a.investigations(), 10, ANA.id(), "Ana", "Caso do farol", "desc").investigation();
        Document d = DocumentManager.create(a.documents(), 50, ANA, DocumentType.PRINTED_PAGE, "#Carta", null).document();
        d.pages().get(0).layers.add(DocumentLayer.text("Linha com acentuação: ção\nsegunda", 10, 10, 120, false));
        d.setOfficial(true);
        a.documents().put(d);
        AdminStorage.TruthEntry t = new AdminStorage.TruthEntry(UUID.randomUUID(), AdminStorage.TruthCategory.IDENTITY, "O faroleiro é o irmão", 5, "Mestre");
        t.text = "Segredo";
        t.investigation = inv.id();
        a.admin().putTruth(t);
        Question q = new Question(UUID.randomUUID(), inv.id());
        q.text = "Quem?";
        a.questions().put(q);
        LoreManager.mark(a.lore(), new ItemStack(Items.CLOCK), DM.id(), "Mestre", BlockPos.ZERO, DIM, 9);

        String json = new Gson().toJson(NbtJson.toJson(AdminManager.export(a, 100)));
        check(h, json.contains("#uuid:") && json.contains("##Carta"), "UUIDs legíveis e texto com # protegido");
        CompoundTag bundle = (CompoundTag) NbtJson.fromJson(JsonParser.parseString(json));

        AdminManager.Stores b = stores();
        AdminManager.ImportResult r = AdminManager.importBundle(b, bundle);
        check(h, r.error() == null && r.totalAdded() == 5, "importou tudo: " + r.added());
        Document d2 = b.documents().get(d.id());
        check(h, d2 != null && d2.title().equals("#Carta") && d2.isOfficial() && ANA.id().equals(d2.owner()), "documento idêntico");
        check(h, d2.pages().get(0).layers.get(d2.pages().get(0).layers.size() - 1).text.equals("Linha com acentuação: ção\nsegunda"), "texto preservado");
        check(h, b.investigations().get(inv.id()).name().equals("Caso do farol"), "investigação preservada");
        check(h, b.admin().truth(t.id).investigation.equals(inv.id()) && b.admin().truth(t.id).text.equals("Segredo"), "Visão da Verdade preservada");
        AdminManager.ImportResult again = AdminManager.importBundle(b, bundle);
        check(h, again.totalAdded() == 0, "importar de novo não duplica nem sobrescreve");
        CompoundTag wrong = new CompoundTag();
        wrong.putInt("format", 99);
        check(h, AdminManager.importBundle(b, wrong).error() != null, "formato desconhecido é recusado");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void adminToolsFindDuplicatesAndDiffs(GameTestHelper h) {
        AdminManager.Stores s = stores();
        Document a = DocumentManager.create(s.documents(), 50, ANA, DocumentType.PRINTED_PAGE, "Recado", null).document();
        Document b = DocumentManager.create(s.documents(), 50, ANA, DocumentType.PRINTED_PAGE, "Recado", null).document();
        DocumentManager.create(s.documents(), 50, ANA, DocumentType.PRINTED_PAGE, "Outro", null);
        List<List<Document>> dup = AdminManager.duplicateDocuments(s.documents());
        check(h, dup.size() == 1 && dup.get(0).size() == 2 && dup.get(0).contains(a) && dup.get(0).contains(b), "duplicata por conteúdo");

        DocumentPage p1 = new DocumentPage(), p2 = new DocumentPage();
        p1.layers.add(DocumentLayer.text("um\ndois\ntrês", 0, 0, 100, false));
        p2.layers.add(DocumentLayer.text("um\ntrês\nquatro", 0, 0, 100, false));
        p2.layers.add(DocumentLayer.image("0123456789abcdef0123456789abcdef01234567", 0, 0, 20, 20));
        List<DocumentDiff.Change> diff = DocumentDiff.compare(List.of(p1), List.of(p2));
        check(h, diff.stream().anyMatch(c -> c.sign() == '-' && c.text().equals("dois")), "linha removida");
        check(h, diff.stream().anyMatch(c -> c.sign() == '+' && c.text().equals("quatro")), "linha acrescentada");
        check(h, diff.stream().noneMatch(c -> c.text().equals("um") || c.text().equals("três")), "linhas iguais não aparecem");
        check(h, diff.stream().anyMatch(c -> c.text().startsWith("[image]")), "imagem acrescentada aparece");
        check(h, DocumentDiff.compare(List.of(p1), List.of(p1, p2)).stream().anyMatch(c -> c.text().equals("[page]")), "página nova aparece");

        Investigation inv = InvestigationManager.create(s.investigations(), 10, ANA.id(), "Ana", "Caso", "").investigation();
        check(h, !AdminManager.search(s, "recado").isEmpty() && AdminManager.search(s, "caso").stream()
                .anyMatch(x -> x.kind() == AdminManager.HitKind.INVESTIGATION), "busca global");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void adminManagesInvestigationsAndDocuments(GameTestHelper h) {
        AdminManager.Stores s = stores();
        Investigation inv = InvestigationManager.create(s.investigations(), 10, ANA.id(), "Ana", "Caso", "").investigation();
        Question q = new Question(UUID.randomUUID(), inv.id());
        s.questions().put(q);

        Investigation copy = AdminManager.duplicate(s.investigations(), inv, DM.id(), "Mestre", 50);
        check(h, !copy.id().equals(inv.id()) && copy.isOwner(ANA.id()) && copy.members().isEmpty() && copy.name().contains("cópia"),
                "duplicada com UUID novo, mesmo dono, sem participantes");

        check(h, AdminManager.transfer(s.investigations(), inv, BETO, "Beto", DM.id(), "Mestre", 60), "transferência pela DM");
        check(h, inv.isOwner(BETO) && inv.members().containsKey(ANA.id()), "antigo dono vira administrador da investigação");

        inv.setArchived(true);
        check(h, !PermissionManager.has(inv, BETO, false, false, InvestigationPermission.ADD_ELEMENTS)
                && PermissionManager.has(inv, BETO, false, false, InvestigationPermission.VIEW), "arquivada fica só leitura");
        check(h, PermissionManager.has(inv, DM.id(), true, false, InvestigationPermission.ADD_ELEMENTS), "DM continua editando");

        check(h, AdminManager.delete(s, inv.id()) && s.investigations().get(inv.id()) == null && s.questions().get(q.id) == null,
                "exclusão remove a investigação e suas perguntas");

        Document d = DocumentManager.create(s.documents(), 50, ANA, DocumentType.PRINTED_PAGE, "Diário", null).document();
        d.setEditLocked(true);
        check(h, !DocumentManager.canEdit(d, ANA, false) && DocumentManager.canEdit(d, DM, false), "edição bloqueada só a DM edita");
        d.setEditLocked(false);
        d.setArchived(true);
        check(h, !DocumentManager.canEdit(d, ANA, false), "arquivado não é editável pelo dono");
        d.setArchived(false);
        check(h, DocumentManager.canEdit(d, ANA, false), "recuperado volta a ser editável");
        Document loaded = Document.load(d.save());
        d.setOfficial(true);
        check(h, Document.load(d.save()).isOfficial() && !loaded.isOfficial(), "marcação oficial persiste");
        h.succeed();
    }

    /**
     * Jogador comum (sem op, fora da lista de administradores) não consegue usar o painel. Usa o jogador
     * falso do Forge, cuja conexão descarta mensagens, então a recusa roda exatamente como no servidor.
     */
    @GameTest(template = EMPTY)
    public static void adminPanelRefusesNonAdmins(GameTestHelper h) {
        var player = net.minecraftforge.common.util.FakePlayerFactory.get(h.getLevel(),
                new com.mojang.authlib.GameProfile(UUID.randomUUID(), "Curioso"));
        check(h, !br.com.closelook.admin.AdminPermissions.isAdmin(player), "jogador de teste não pode ser administrador");
        AdminStorage admin = AdminStorage.get(h.getLevel().getServer());
        int truths = admin.truths().size(), audit = admin.audit().size();
        br.com.closelook.core.AdminService.handle(player, br.com.closelook.core.AdminService.Tab.TRUTH, "new", "", "Segredo vazado", "");
        check(h, admin.truths().size() == truths, "jogador comum não cria registros na Visão da Verdade");
        br.com.closelook.core.AdminService.handle(player, br.com.closelook.core.AdminService.Tab.TOOLS, "export", "", "", "");
        br.com.closelook.core.AdminService.handle(player, br.com.closelook.core.AdminService.Tab.INVESTIGATIONS, "delete", "", "", "");
        check(h, admin.audit().size() == audit, "jogador comum não exporta nem altera dados");
        h.succeed();
    }
}
