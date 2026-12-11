package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.archive.ArchiveFolder;
import br.com.closelook.archive.FolderStorage;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.FolderManager;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.document.DocAccess;
import br.com.closelook.document.DocResult;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentRules;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.document.TextFlow;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.nio.file.Files;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;

/** Pasta como livro: texto contornando imagens, layout das notas, retirar/colocar notas e montagem da pasta. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class BookGameTests {
    private static final String EMPTY = "empty";
    private static final Actor ANA = new Actor(UUID.randomUUID(), "Ana", false, false);
    /** Quebra de linha determinística para o teste: cada caractere mede 6 px, quebra no último espaço que cabe. */
    private static final BiFunction<String, Integer, Integer> BREAK = (rest, w) -> {
        int max = Math.max(1, w / 6);
        int nl = rest.indexOf('\n');
        if (nl >= 0 && nl <= max) return nl;
        if (rest.length() <= max) return rest.length();
        int sp = rest.lastIndexOf(' ', max);
        return sp > 0 ? sp : max;
    };

    private BookGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static DocumentStorage docs() {
        try {
            return new DocumentStorage(Files.createTempDirectory("closelook-book"));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = EMPTY)
    public static void textFlowsAroundImages(GameTestHelper h) {
        String text = "aaaa bbbb cccc dddd eeee ffff gggg hhhh iiii jjjj kkkk llll";
        List<TextFlow.Line> free = TextFlow.layout(text, 120, 9, List.of(), BREAK);
        check(h, free.stream().allMatch(l -> l.x() == 0 && l.width() == 120), "sem imagem o texto usa a largura toda");

        // Imagem à esquerda, da 2ª à 4ª linha: o texto continua ao lado, no espaço livre exato.
        List<TextFlow.Line> side = TextFlow.layout(text, 120, 9, List.of(new TextFlow.Block(0, 9, 60, 36)), BREAK);
        check(h, side.get(0).x() == 0 && side.get(0).width() == 120, "linha acima da imagem não muda");
        for (TextFlow.Line l : side)
            if (l.y() >= 9 && l.y() < 36) check(h, l.x() == 60 && l.width() == 60, "linha ao lado da imagem começa no fim dela: " + l);
        check(h, side.stream().filter(l -> l.y() >= 36).allMatch(l -> l.x() == 0), "depois da imagem a linha volta ao início");

        // Imagem de ponta a ponta: as linhas dessa faixa ficam vazias, o texto espera o fim da imagem.
        List<TextFlow.Line> full = TextFlow.layout(text, 120, 9, List.of(new TextFlow.Block(-5, 9, 130, 40)), BREAK);
        check(h, full.get(0).y() == 0, "primeira linha antes da imagem");
        check(h, full.size() > 1 && full.get(1).y() >= 40, "texto pula para depois da imagem (y=" + full.get(1).y() + ")");
        check(h, full.stream().noneMatch(l -> l.y() + 9 > 9 && l.y() < 40), "nenhuma linha escrita por baixo da imagem");

        // Espaço livre estreito demais não recebe texto.
        List<TextFlow.Line> narrow = TextFlow.layout(text, 120, 9, List.of(new TextFlow.Block(0, 0, 100, 18)), BREAK);
        check(h, narrow.get(0).y() >= 18, "faixa com 20 px livres é pulada");
        String joined = String.join(" ", side.stream().map(TextFlow.Line::text).toList());
        check(h, joined.equals(text), "nenhuma palavra se perde ao contornar");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void noteGroupLayout(GameTestHelper h) {
        int w = DocumentRules.NOTE_W, page = 192;
        check(h, DocumentRules.noteX(0, 1) == (page - w) / 2, "uma nota fica no meio");
        check(h, DocumentRules.noteY(0, 2) == DocumentRules.noteY(1, 2), "duas notas na mesma linha");
        check(h, DocumentRules.noteX(1, 2) - DocumentRules.noteX(0, 2) == w + DocumentRules.NOTE_GAP, "duas notas lado a lado");
        check(h, DocumentRules.noteY(0, 3) == DocumentRules.noteY(1, 3) && DocumentRules.noteY(2, 3) > DocumentRules.noteY(0, 3),
                "três: duas em cima e uma embaixo");
        int mid = (DocumentRules.noteX(0, 3) + DocumentRules.noteX(1, 3)) / 2;
        check(h, DocumentRules.noteX(2, 3) == mid, "três: a de baixo fica entre as duas de cima");
        check(h, DocumentRules.noteX(2, 4) == DocumentRules.noteX(0, 4) && DocumentRules.noteX(3, 4) == DocumentRules.noteX(1, 4)
                && DocumentRules.noteY(2, 4) == DocumentRules.noteY(3, 4), "quatro: duas linhas de duas");
        for (int n = 1; n <= 4; n++)
            for (int s = 0; s < n; s++)
                check(h, DocumentRules.noteX(s, n) >= 0 && DocumentRules.noteX(s, n) + w <= page
                        && DocumentRules.noteY(s, n) >= 0 && DocumentRules.noteY(s, n) + DocumentRules.NOTE_H <= 256, "nota dentro da página");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void notesCanBeTakenAndPlaced(GameTestHelper h) {
        DocumentStorage s = docs();
        DocResult created = DocumentManager.create(s, 50, ANA, DocumentType.SMALL_NOTE, "Recados", null);
        check(h, created.ok(), "criar grupo");
        Document group = created.document();
        DocAccess acc = new DocAccess(group, true, true);
        DocumentManager.addNote(s, acc, ANA, 0, -1);
        DocumentManager.addNote(s, acc, ANA, 0, -1);
        DocumentPage p = group.pages().get(0);
        p.layers.clear();
        for (int i = 0; i < 3; i++) {
            DocumentLayer l = DocumentLayer.text("nota " + i, 4, 4, 70, true);
            l.slot = i;
            p.layers.add(l);
        }
        check(h, p.notes == 3, "três notas no grupo");

        DocumentManager.NoteResult taken = DocumentManager.takeNote(s, 50, acc, ANA, 0, 1, -1);
        check(h, taken.ok(), "retirar nota: " + taken.source().status());
        DocumentPage after = group.pages().get(0);
        check(h, after.notes == 2, "grupo ficou com duas");
        check(h, after.layers.stream().anyMatch(l -> l.slot == 1 && l.text.equals("nota 2")), "nota de trás sobe para a vaga");
        Document note = taken.note();
        check(h, note.type() == DocumentType.SMALL_NOTE && note.isOwner(ANA.id()) && s.get(note.id()) != null, "nota vira documento próprio");
        check(h, note.pages().get(0).notes == 1 && note.pages().get(0).layers.get(0).text.equals("nota 1")
                && note.pages().get(0).layers.get(0).slot == 0, "conteúdo da nota retirada preservado");

        DocResult placed = DocumentManager.placeNote(s, acc, ANA, 0, -1, note);
        check(h, placed.ok() && group.pages().get(0).notes == 3, "nota colocada de volta");
        check(h, group.pages().get(0).layers.stream().anyMatch(l -> l.slot == 2 && l.text.equals("nota 1")), "colocada na vaga livre");
        DocumentManager.placeNote(s, acc, ANA, 0, -1, note);
        check(h, DocumentManager.placeNote(s, acc, ANA, 0, -1, note).status() == BoardStatus.LIMIT_REACHED, "no máximo quatro notas");

        DocResult single = DocumentManager.create(s, 50, ANA, DocumentType.SMALL_NOTE, "Só uma", null);
        check(h, DocumentManager.takeNote(s, 50, new DocAccess(single.document(), true, true), ANA, 0, 0, -1).source().status()
                == BoardStatus.INVALID, "não retira a última nota do grupo");
        check(h, DocumentManager.takeNote(s, 50, new DocAccess(group, true, false), ANA, 0, 0, -1).source().status()
                == BoardStatus.NO_PERMISSION, "retirar exige edição");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void folderBookIsAssembledInOrder(GameTestHelper h) {
        FolderStorage fs = new FolderStorage();
        DocumentStorage s = docs();
        ArchiveFolder f = FolderManager.create(fs, 10, ANA, "Caso").folder();
        Document a = DocumentManager.create(s, 50, ANA, DocumentType.PRINTED_PAGE, "A", null).document();
        Document b = DocumentManager.create(s, 50, ANA, DocumentType.SMALL_NOTE, "B", null).document();
        Document c = DocumentManager.create(s, 50, ANA, DocumentType.TORN_PAGE, "C", null).document();
        FolderManager.addDocument(fs, f, ANA, a);
        FolderManager.addDocument(fs, f, ANA, b);
        UUID entryC = FolderManager.addDocument(fs, f, ANA, c).entry().id();
        check(h, FolderManager.placeAt(fs, f, ANA, entryC, 1).ok(), "colocar na posição");
        check(h, f.entries.get(0).ref().equals(a.id()) && f.entries.get(1).ref().equals(c.id()) && f.entries.get(2).ref().equals(b.id()),
                "ordem do livro: A, C, B");
        check(h, FolderManager.placeAt(fs, f, ANA, entryC, 99).ok() && f.entries.get(2).ref().equals(c.id()), "posição além do fim vai para o fim");
        Actor beto = new Actor(UUID.randomUUID(), "Beto", false, false);
        check(h, FolderManager.placeAt(fs, f, beto, entryC, 0).status() == BoardStatus.NO_PERMISSION, "montar exige organizar a pasta");
        h.succeed();
    }
}
