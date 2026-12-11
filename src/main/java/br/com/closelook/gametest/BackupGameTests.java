package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.admin.AdminManager;
import br.com.closelook.admin.AdminStorage;
import br.com.closelook.archive.FolderStorage;
import br.com.closelook.backup.BackupManager;
import br.com.closelook.character.CharacterStorage;
import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.InvestigationManager;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.lore.LoreStorage;
import br.com.closelook.question.QuestionStorage;
import br.com.closelook.sharing.InvestigationMember;
import br.com.closelook.sharing.InvestigationRole;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Fase 11: backups individuais, retenção de dois, proteção contra falhas, restauração e isolamento. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class BackupGameTests {
    private static final String EMPTY = "empty";
    private static final Actor ANA = new Actor(UUID.randomUUID(), "Ana", false, false);
    private static final Actor BETO = new Actor(UUID.randomUUID(), "Beto", false, false);
    private static final LocalDate D1 = LocalDate.of(2026, 12, 1), D2 = D1.plusDays(1), D3 = D1.plusDays(2), D4 = D1.plusDays(3);

    private BackupGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static Path temp() {
        try {
            return Files.createTempDirectory("closelook-backup");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static AdminManager.Stores stores() {
        return new AdminManager.Stores(new InvestigationStorage(), new DocumentStorage(temp()), new CharacterStorage(),
                new FolderStorage(), new QuestionStorage(), new LoreStorage(), new AdminStorage());
    }

    @GameTest(template = EMPTY)
    public static void backupsAreSeparatedPerPlayer(GameTestHelper h) {
        AdminManager.Stores s = stores();
        Investigation ana = InvestigationManager.create(s.investigations(), 10, ANA.id(), "Ana", "Caso da Ana", "").investigation();
        ana.members().put(BETO.id(), new InvestigationMember(BETO.id(), "Beto", InvestigationRole.ADMIN, 1, ANA.id()));
        Investigation beto = InvestigationManager.create(s.investigations(), 10, BETO.id(), "Beto", "Caso do Beto", "").investigation();
        DocumentManager.create(s.documents(), 50, ANA, DocumentType.PRINTED_PAGE, "Diário da Ana", null);
        DocumentManager.create(s.documents(), 50, BETO, DocumentType.PRINTED_PAGE, "Carta do Beto", null);

        check(h, BackupManager.playersWithData(s).containsAll(List.of(ANA.id(), BETO.id())), "os dois jogadores têm dados");
        CompoundTag a = BackupManager.snapshot(s, ANA.id(), 1);
        CompoundTag b = BackupManager.snapshot(s, BETO.id(), 1);
        check(h, a.getList("investigations", Tag.TAG_COMPOUND).size() == 1
                && a.getList("investigations", Tag.TAG_COMPOUND).getCompound(0).getUUID("id").equals(ana.id()),
                "a investigação compartilhada fica só no backup da dona");
        check(h, b.getList("investigations", Tag.TAG_COMPOUND).size() == 1
                && b.getList("investigations", Tag.TAG_COMPOUND).getCompound(0).getUUID("id").equals(beto.id()),
                "o convidado não recebe cópia da investigação alheia");
        check(h, a.getList("documents", Tag.TAG_COMPOUND).size() == 1 && b.getList("documents", Tag.TAG_COMPOUND).size() == 1,
                "cada um leva só os próprios documentos");
        check(h, Investigation.load(a.getList("investigations", Tag.TAG_COMPOUND).getCompound(0)).members().containsKey(BETO.id()),
                "participantes registrados no snapshot");

        Path root = temp();
        check(h, BackupManager.write(root, ANA.id(), D1, a) && BackupManager.write(root, BETO.id(), D1, b), "gravados");
        check(h, Files.isDirectory(root.resolve(ANA.id().toString()).resolve(D1.toString())), "organizado por UUID e data");
        check(h, BackupManager.read(root, ANA.id(), D1).equals(a), "backup lido igual ao gravado");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void retentionKeepsTwoAndFailuresKeepOldBackups(GameTestHelper h) {
        AdminManager.Stores s = stores();
        InvestigationManager.create(s.investigations(), 10, ANA.id(), "Ana", "Caso", "");
        InvestigationManager.create(s.investigations(), 10, BETO.id(), "Beto", "Outro", "");
        Path root = temp();
        for (LocalDate d : List.of(D1, D2, D3)) BackupManager.write(root, ANA.id(), d, BackupManager.snapshot(s, ANA.id(), 1));
        BackupManager.write(root, BETO.id(), D1, BackupManager.snapshot(s, BETO.id(), 1));
        check(h, BackupManager.days(root, ANA.id()).equals(List.of(D3, D2)), "só os dois mais recentes ficam");
        check(h, BackupManager.days(root, BETO.id()).equals(List.of(D1)), "retenção é por jogador");

        CompoundTag later = BackupManager.snapshot(s, ANA.id(), 99);
        BackupManager.write(root, ANA.id(), D3, later);
        check(h, BackupManager.days(root, ANA.id()).size() == 2 && BackupManager.read(root, ANA.id(), D3).getLong("created") == 99,
                "reinício no mesmo dia substitui o backup do dia");

        // Snapshot inválido (de outro jogador): falha na validação e nada é apagado.
        check(h, !BackupManager.write(root, ANA.id(), D4, BackupManager.snapshot(s, BETO.id(), 1)), "backup inválido é recusado");
        check(h, BackupManager.days(root, ANA.id()).equals(List.of(D3, D2)), "falha não remove os backups válidos");
        check(h, BackupManager.read(root, ANA.id(), D1) == null, "backup fora da retenção não é acessível");
        check(h, BackupManager.read(root, BETO.id(), D3) == null, "não se lê backup de outro jogador");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void restoreOnlyTouchesOwnData(GameTestHelper h) {
        AdminManager.Stores s = stores();
        Investigation ana = InvestigationManager.create(s.investigations(), 10, ANA.id(), "Ana", "Caso da Ana", "").investigation();
        Investigation beto = InvestigationManager.create(s.investigations(), 10, BETO.id(), "Beto", "Caso do Beto", "").investigation();
        Document diary = DocumentManager.create(s.documents(), 50, ANA, DocumentType.PRINTED_PAGE, "Diário", null).document();
        Path root = temp();
        CompoundTag snap = BackupManager.snapshot(s, ANA.id(), 1);
        BackupManager.write(root, ANA.id(), D1, snap);
        CompoundTag pristine = BackupManager.read(root, ANA.id(), D1).copy();

        ana.setName("Renomeado");
        ana.members().put(BETO.id(), new InvestigationMember(BETO.id(), "Beto", InvestigationRole.ADMIN, 2, ANA.id()));
        diary.setTitle("Rasurado");
        s.documents().put(diary);
        beto.setName("Beto mudou");

        BackupManager.RestoreResult r = BackupManager.restore(s, BackupManager.read(root, ANA.id(), D1), ANA.id(), null);
        check(h, r.investigations().contains(ana.id()) && r.documents().size() == 1, "restaurou investigação e documento");
        Investigation back = s.investigations().get(ana.id());
        check(h, back.name().equals("Caso da Ana") && !back.members().containsKey(BETO.id()), "conteúdo compartilhado volta ao snapshot");
        check(h, s.documents().get(diary.id()).title().equals("Diário"), "documento volta ao snapshot");
        check(h, s.investigations().get(beto.id()).name().equals("Beto mudou"), "investigação de outro jogador não é tocada");
        check(h, BackupManager.read(root, ANA.id(), D1).equals(pristine), "o backup não é alterado pela restauração");

        // Investigação transferida depois do backup: não pertence mais à Ana, não é sobrescrita.
        s.investigations().get(ana.id()).setOwner(BETO.id(), "Beto");
        s.investigations().get(ana.id()).setName("Agora do Beto");
        BackupManager.RestoreResult r2 = BackupManager.restore(s, pristine, ANA.id(), null);
        check(h, r2.skipped() >= 1 && s.investigations().get(ana.id()).name().equals("Agora do Beto"), "não modifica o que hoje é de outro");
        check(h, BackupManager.restore(s, pristine, BETO.id(), null).total() == 0, "backup de um jogador não restaura para outro");
        h.succeed();
    }
}
