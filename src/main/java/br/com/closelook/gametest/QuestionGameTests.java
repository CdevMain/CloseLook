package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.core.QuestionManager;
import br.com.closelook.core.QuestionService;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.question.Question;
import br.com.closelook.question.QuestionAttempt;
import br.com.closelook.question.QuestionEnums.Mode;
import br.com.closelook.question.QuestionEnums.Type;
import br.com.closelook.question.QuestionEnums.Visibility;
import br.com.closelook.question.QuestionStorage;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Fase 9: perguntas (tipos, validação determinística, modalidades, histórico e privacidade). */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class QuestionGameTests {
    private static final String EMPTY = "empty";
    private static final Actor DM = new Actor(UUID.randomUUID(), "Mestre", true, false);
    private static final Actor ANA = new Actor(UUID.randomUUID(), "Ana", false, false);
    private static final Actor BETO = new Actor(UUID.randomUUID(), "Beto", false, false);
    private static final Actor CAIO = new Actor(UUID.randomUUID(), "Caio", false, false);
    private static final UUID INV = UUID.randomUUID();

    private QuestionGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static CompoundTag written(String text, String... answers) {
        CompoundTag t = new CompoundTag();
        t.putString("text", text);
        t.putString("type", Type.WRITTEN.name());
        ListTag a = new ListTag();
        for (String s : answers) a.add(StringTag.valueOf(s));
        t.put("answers", a);
        t.putBoolean("trim", true);
        return t;
    }

    private static CompoundTag choice(Type type, int[] correct, String... options) {
        CompoundTag t = new CompoundTag();
        t.putString("text", "Escolha");
        t.putString("type", type.name());
        ListTag o = new ListTag();
        for (String s : options) o.add(StringTag.valueOf(s));
        t.put("options", o);
        t.put("correct", new IntArrayTag(correct));
        return t;
    }

    private static Question create(GameTestHelper h, QuestionStorage s, CompoundTag config) {
        QuestionManager.Result r = QuestionManager.create(s, DM, INV, config, 1000);
        check(h, r.ok(), "criar pergunta: " + r.status());
        return r.question();
    }

    @GameTest(template = EMPTY)
    public static void questionValidationIsDeterministic(GameTestHelper h) {
        QuestionStorage s = new QuestionStorage();
        check(h, QuestionManager.create(s, ANA, INV, written("x", "y"), 0).status() == BoardStatus.NO_PERMISSION, "só a administração cria");
        check(h, QuestionManager.validate(new Question(UUID.randomUUID(), INV), written("   ", "y")) != null, "enunciado obrigatório");
        check(h, QuestionManager.validate(new Question(UUID.randomUUID(), INV), written("x")) != null, "resposta obrigatória");

        Question name = create(h, s, written("Qual era o nome do líder?", "Joaquim Moreira", "J. Moreira"));
        check(h, name.mode == Mode.INDIVIDUAL, "pergunta nova é individual");
        check(h, QuestionManager.matches(name, "joaquim moreira"), "ignora maiúsculas por padrão");
        check(h, QuestionManager.matches(name, "  J. Moreira "), "ignora espaços externos e aceita forma alternativa");
        check(h, !QuestionManager.matches(name, "Joaquim  Moreira"), "espaços internos contam");
        check(h, !QuestionManager.matches(name, "Joaquim Moreir"), "sem tolerância a erros");
        name.caseSensitive = true;
        check(h, !QuestionManager.matches(name, "joaquim moreira") && QuestionManager.matches(name, "Joaquim Moreira"), "diferenciar maiúsculas");
        name.trimSpaces = false;
        check(h, !QuestionManager.matches(name, " Joaquim Moreira"), "espaços externos contam quando configurado");

        CompoundTag code = written("Senha do cofre?", "A7-b9");
        code.putString("type", Type.CODE.name());
        code.putBoolean("exact", true);
        Question safe = create(h, s, code);
        check(h, safe.answers.get(0).equals("A7-b9"), "resposta cadastrada preserva os caracteres");
        check(h, QuestionManager.matches(safe, "A7-b9"), "código exato");
        check(h, !QuestionManager.matches(safe, "a7-b9") && !QuestionManager.matches(safe, "A7-b9 "), "código caractere por caractere");

        Question single = create(h, s, choice(Type.SINGLE, new int[]{1}, "Cais", "Igreja", "Estação"));
        check(h, QuestionManager.matches(single, "1") && !QuestionManager.matches(single, "0") && !QuestionManager.matches(single, "0,1"), "escolha única");
        check(h, QuestionManager.validate(single, choice(Type.SINGLE, new int[]{0, 1}, "a", "b")) != null, "escolha única com duas corretas é recusada");
        Question multi = create(h, s, choice(Type.MULTIPLE, new int[]{0, 2}, "Faca", "Corda", "Lampião"));
        check(h, QuestionManager.matches(multi, "2,0") && !QuestionManager.matches(multi, "0") && !QuestionManager.matches(multi, "0,1,2"),
                "escolha múltipla exige o conjunto exato");
        check(h, QuestionManager.submit(s, multi, ANA, "", "9", 5).status() == BoardStatus.INVALID, "alternativa inexistente é recusada");

        QuestionStorage loaded = QuestionStorage.load(s.save(new CompoundTag()));
        Question back = loaded.get(safe.id);
        check(h, back != null && back.exact && back.type == Type.CODE && back.answers.equals(safe.answers), "pergunta persiste");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void questionModesAndHistory(GameTestHelper h) {
        QuestionStorage s = new QuestionStorage();
        Question q = create(h, s, written("Onde?", "cais"));

        // Individual: cada um por si
        check(h, !QuestionManager.submit(s, q, ANA, "azul", "igreja", 10).attempt().correct(), "erro registrado");
        check(h, QuestionManager.submit(s, q, ANA, "azul", "Cais", 11).attempt().correct(), "acerto registrado");
        check(h, QuestionManager.submit(s, q, ANA, "azul", "cais", 12).status() == BoardStatus.ALREADY_DONE, "quem acertou não responde de novo");
        check(h, !QuestionManager.state(q, BETO.id(), "azul").solved(), "acerto individual não resolve para os outros");

        // Coletiva restrita à equipe "azul"
        CompoundTag cfg = q.saveConfig();
        cfg.putString("mode", Mode.COLLECTIVE.name());
        cfg.putString("team", "azul");
        check(h, QuestionManager.update(s, DM, q, cfg, 20).ok() && q.mode == Mode.COLLECTIVE, "troca para coletiva");
        check(h, q.modeHistory.size() == 1 && q.modeHistory.get(0).from() == Mode.INDIVIDUAL, "troca de modalidade registrada");
        check(h, q.attempts.size() == 2, "histórico anterior mantido");
        check(h, q.attempts.get(1).mode() == Mode.INDIVIDUAL, "tentativa antiga mantém a modalidade da época");
        check(h, !QuestionManager.state(q, BETO.id(), "azul").solved(), "acerto antigo (individual) não vale como coletivo");
        QuestionManager.Result rb = QuestionManager.submit(s, q, BETO, "azul", "cais", 21);
        check(h, rb.ok() && rb.attempt().mode() == Mode.COLLECTIVE, "acerto coletivo");
        QuestionManager.PlayerState caioAzul = QuestionManager.state(q, CAIO.id(), "azul");
        check(h, caioAzul.solved() && caioAzul.solvedBy() != null && caioAzul.solvedBy().name().equals("Beto"), "resolve para a equipe e registra quem");
        check(h, QuestionManager.submit(s, q, CAIO, "azul", "cais", 22).status() == BoardStatus.ALREADY_DONE, "equipe não precisa responder");
        check(h, !QuestionManager.state(q, CAIO.id(), "verde").solved(), "outra equipe não é coberta");

        // Competitiva: o primeiro (ordem do servidor) vence; os demais ainda podem acertar
        Question race = create(h, s, written("Quem?", "mordomo"));
        CompoundTag rc = race.saveConfig();
        rc.putString("mode", Mode.COMPETITIVE.name());
        QuestionManager.update(s, DM, race, rc, 30);
        check(h, !QuestionManager.submit(s, race, CAIO, "", "jardineiro", 99).attempt().correct(), "erro na corrida");
        QuestionManager.Result first = QuestionManager.submit(s, race, BETO, "", "Mordomo", 50);
        QuestionManager.Result second = QuestionManager.submit(s, race, ANA, "", "mordomo", 10);
        check(h, first.winner() && !second.winner(), "vencedor é o primeiro a chegar ao servidor, não o menor horário");
        check(h, second.attempt().correct() && QuestionManager.winner(race).name().equals("Beto"), "outros acertam sem vencer");
        check(h, first.attempt().seq() < second.attempt().seq(), "ordem global do servidor");
        check(h, QuestionManager.submit(s, race, CAIO, "", "mordomo", 100).ok(), "na competitiva ainda dá para acertar depois do vencedor");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void questionPrivacy(GameTestHelper h) {
        QuestionStorage s = new QuestionStorage();
        Question q = create(h, s, written("Senha?", "1923"));
        QuestionAttempt a = QuestionManager.submit(s, q, ANA, "azul", "1923", 1).attempt();
        check(h, QuestionManager.canSee(q, ANA.id(), "azul", false, a), "autor vê a própria resposta");
        check(h, QuestionManager.canSee(q, DM.id(), "", true, a), "administração vê tudo");
        check(h, !QuestionManager.canSee(q, BETO.id(), "azul", false, a), "privada: ninguém mais vê");
        q.visibility = Visibility.TEAM;
        check(h, QuestionManager.canSee(q, BETO.id(), "azul", false, a) && !QuestionManager.canSee(q, CAIO.id(), "verde", false, a)
                && !QuestionManager.canSee(q, CAIO.id(), "", false, a), "equipe: só a mesma equipe");
        q.visibility = Visibility.INVESTIGATION;
        check(h, QuestionManager.canSee(q, CAIO.id(), "", false, a), "investigação: participantes veem");
        // A modalidade não muda a visibilidade
        q.mode = Mode.COLLECTIVE;
        q.visibility = Visibility.PRIVATE;
        check(h, !QuestionManager.canSee(q, BETO.id(), "azul", false, a), "coletiva continua privada se configurada assim");

        Question multi = create(h, s, choice(Type.MULTIPLE, new int[]{0, 2}, "Faca", "Corda", "Lampião"));
        check(h, QuestionService.display(multi, "0,2").equals("Faca; Lampião"), "escolhas mostradas pelo texto");
        h.succeed();
    }
}
