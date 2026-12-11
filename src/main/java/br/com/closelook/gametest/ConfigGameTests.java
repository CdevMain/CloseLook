package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.config.CloseLookConfig;
import br.com.closelook.core.BackupService;
import br.com.closelook.core.BoardManager;
import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.InvestigationManager;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.investigation.Investigation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.UUID;

/** Configurações de servidor da seção 22 que mudam regras: limite de anexos e backups automáticos. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class ConfigGameTests {
    private static final String EMPTY = "empty";
    private static final Actor ANA = new Actor(UUID.randomUUID(), "Ana", false, false);

    private ConfigGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    @GameTest(template = EMPTY)
    public static void attachmentLimitIsEnforced(GameTestHelper h) throws IOException {
        int old = CloseLookConfig.SERVER.maxAttachmentsPerInvestigation.get();
        CloseLookConfig.SERVER.maxAttachmentsPerInvestigation.set(2);
        try {
            InvestigationStorage inv = new InvestigationStorage();
            DocumentStorage docs = new DocumentStorage(Files.createTempDirectory("closelook-cfg"));
            Investigation i = InvestigationManager.create(inv, 10, ANA.id(), "Ana", "Caso", "").investigation();
            for (int n = 0; n < 2; n++) {
                Document d = DocumentManager.create(docs, 50, ANA, DocumentType.PRINTED_PAGE, "Doc " + n, null).document();
                check(h, BoardManager.addDocument(inv, 256, i, ANA, n * 50, 0, d).status() == BoardStatus.OK, "anexo dentro do limite");
            }
            BoardManager.addNote(inv, 256, i, ANA, 0, 100, "nota", "", 0xFFF3EBC8, null);
            check(h, BoardManager.attachments(i) == 2, "notas não contam como anexo");
            Document extra = DocumentManager.create(docs, 50, ANA, DocumentType.PRINTED_PAGE, "Excesso", null).document();
            check(h, BoardManager.addDocument(inv, 256, i, ANA, 200, 0, extra).status() == BoardStatus.LIMIT_REACHED, "limite de anexos respeitado");
        } finally {
            CloseLookConfig.SERVER.maxAttachmentsPerInvestigation.set(old);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void automaticBackupsCanBeDisabled(GameTestHelper h) throws IOException {
        var server = h.getLevel().getServer();
        Path root = BackupService.root(server);
        // Um jogador novo com dados: com backups desligados, nenhuma pasta é criada para ele.
        UUID owner = UUID.randomUUID();
        InvestigationManager.create(InvestigationStorage.get(server), 10, owner, "Novo", "Caso novo", "");
        CloseLookConfig.SERVER.automaticBackups.set(false);
        try {
            BackupService.backupAll(server);
            check(h, !Files.exists(root.resolve(owner.toString()).resolve(LocalDate.now().toString())), "backup não gerado com a opção desligada");
        } finally {
            CloseLookConfig.SERVER.automaticBackups.set(true);
        }
        BackupService.backupAll(server);
        check(h, BackupService.days(server, owner).contains(LocalDate.now()), "backup gerado com a opção ligada");
        h.succeed();
    }
}
