package br.com.closelook.core;

import br.com.closelook.board.BoardRules;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.question.Question;
import br.com.closelook.question.QuestionAttempt;
import br.com.closelook.question.QuestionEnums.Mode;
import br.com.closelook.question.QuestionEnums.Type;
import br.com.closelook.question.QuestionEnums.Visibility;
import br.com.closelook.question.QuestionStorage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Regras das perguntas. A validação é determinística e feita só no servidor, sem tolerância automática
 * a erros: as opções são diferenciar maiúsculas, ignorar espaços externos, comparação exata caractere a
 * caractere e respostas alternativas cadastradas. Criar, editar e remover é da administração.
 */
public final class QuestionManager {
    public static final int MAX_TEXT = 256;
    public static final int MAX_OPTION = 64;
    public static final int MAX_OPTIONS = 8;
    public static final int MAX_ANSWERS = 8;
    public static final int MAX_ANSWER = 128;
    public static final int MAX_MESSAGE = 96;
    public static final int MAX_TEAM = 32;

    private QuestionManager() {
    }

    /** Resultado de uma operação: {@code attempt} e {@code winner} só em envios de resposta. */
    public record Result(BoardStatus status, Question question, @Nullable QuestionAttempt attempt, boolean winner) {
        static Result fail(BoardStatus s) {
            return new Result(s, null, null, false);
        }

        public boolean ok() {
            return status.ok();
        }
    }

    /** Situação de um jogador diante da pergunta (considerando o histórico de modalidades). */
    public record PlayerState(boolean solved, boolean ownCorrect, int attempts, @Nullable QuestionAttempt solvedBy,
                              @Nullable QuestionAttempt winner) {
    }

    // ------------------------------------------------------------------ validação

    public static boolean textMatches(Question q, String given, String expected) {
        if (q.exact) return given.equals(expected);
        String a = q.trimSpaces ? given.strip() : given;
        String b = q.trimSpaces ? expected.strip() : expected;
        return q.caseSensitive ? a.equals(b) : a.toLowerCase(Locale.ROOT).equals(b.toLowerCase(Locale.ROOT));
    }

    /** Índices escolhidos ("0,2"); null se o formato ou algum índice for inválido. */
    @Nullable
    public static TreeSet<Integer> parseChoice(Question q, String answer) {
        TreeSet<Integer> set = new TreeSet<>();
        if (answer.isBlank()) return set;
        for (String part : answer.split(",")) {
            try {
                int i = Integer.parseInt(part.trim());
                if (i < 0 || i >= q.options.size()) return null;
                set.add(i);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return set;
    }

    public static boolean matches(Question q, String answer) {
        if (q.type.isChoice()) {
            TreeSet<Integer> set = parseChoice(q, answer);
            if (set == null || set.isEmpty()) return false;
            if (q.type == Type.SINGLE && set.size() != 1) return false;
            return set.equals(q.correctOptions);
        }
        for (String expected : q.answers) if (textMatches(q, answer, expected)) return true;
        return false;
    }

    // ------------------------------------------------------------------ situação

    /** Primeiro acerto feito enquanto a pergunta estava na modalidade competitiva (ordem do servidor). */
    @Nullable
    public static QuestionAttempt winner(Question q) {
        QuestionAttempt w = null;
        for (QuestionAttempt a : q.attempts)
            if (a.correct() && a.mode() == Mode.COMPETITIVE && (w == null || a.seq() < w.seq())) w = a;
        return w;
    }

    /** Um acerto coletivo vale para o jogador se a pergunta não restringe equipe ou se ambos são da equipe configurada. */
    private static boolean collectiveCovers(Question q, QuestionAttempt a, String playerTeam) {
        if (!a.correct() || a.mode() != Mode.COLLECTIVE) return false;
        if (q.team.isEmpty()) return true;
        return q.team.equals(a.team()) && q.team.equals(playerTeam);
    }

    public static PlayerState state(Question q, UUID player, String playerTeam) {
        boolean own = false;
        int count = 0;
        QuestionAttempt solvedBy = null;
        for (QuestionAttempt a : q.attempts) {
            if (a.player().equals(player)) {
                count++;
                if (a.correct()) {
                    own = true;
                    if (solvedBy == null || a.seq() < solvedBy.seq()) solvedBy = a;
                }
            } else if (collectiveCovers(q, a, playerTeam) && (solvedBy == null || a.seq() < solvedBy.seq())) {
                solvedBy = a;
            }
        }
        return new PlayerState(own || solvedBy != null, own, count, solvedBy, winner(q));
    }

    // ------------------------------------------------------------------ privacidade

    /** Quem pode ver uma tentativa: o autor e a administração sempre; os demais conforme a visibilidade. */
    public static boolean canSee(Question q, UUID viewer, String viewerTeam, boolean admin, QuestionAttempt a) {
        if (admin || a.player().equals(viewer)) return true;
        return switch (q.visibility) {
            case PRIVATE -> false;
            case TEAM -> !viewerTeam.isEmpty() && viewerTeam.equals(a.team());
            case INVESTIGATION, PUBLIC -> true;
        };
    }

    // ------------------------------------------------------------------ respostas

    public static Result submit(QuestionStorage s, Question q, Actor a, String team, String rawAnswer, long now) {
        if (q == null) return Result.fail(BoardStatus.NOT_FOUND);
        String answer = rawAnswer == null ? "" : rawAnswer.length() > MAX_ANSWER ? rawAnswer.substring(0, MAX_ANSWER) : rawAnswer;
        if (q.type.isChoice() && (parseChoice(q, answer) == null || parseChoice(q, answer).isEmpty()))
            return Result.fail(BoardStatus.INVALID);
        if (!q.type.isChoice() && answer.isEmpty()) return Result.fail(BoardStatus.INVALID);
        PlayerState st = state(q, a.id(), team == null ? "" : team);
        // Quem já acertou (ou teve o desafio resolvido pelo grupo) não responde de novo.
        if (st.ownCorrect() || (st.solved() && q.mode != Mode.COMPETITIVE)) return Result.fail(BoardStatus.ALREADY_DONE);
        boolean correct = matches(q, answer);
        boolean winner = correct && q.mode == Mode.COMPETITIVE && winner(q) == null;
        QuestionAttempt attempt = new QuestionAttempt(a.id(), a.name(), team == null ? "" : team, answer, correct, now, s.nextSeq(), q.mode);
        q.attempts.add(attempt);
        s.put(q);
        return new Result(BoardStatus.OK, q, attempt, winner);
    }

    // ------------------------------------------------------------------ administração

    /** Aplica a configuração do editor, validando tudo. Retorna null se válida ou o motivo. */
    @Nullable
    public static String apply(Question q, CompoundTag config) {
        Question t = new Question(q.id, q.investigationId);
        Question.readConfigInto(t, config);
        String text = BoardRules.clean(t.text, MAX_TEXT, true);
        if (text.isBlank()) return "closelook.question.error.text";
        java.util.List<String> options = new java.util.ArrayList<>();
        TreeSet<Integer> correct = new TreeSet<>();
        java.util.List<String> answers = new java.util.ArrayList<>();
        if (t.type.isChoice()) {
            for (int i = 0; i < t.options.size() && options.size() < MAX_OPTIONS; i++) {
                String o = BoardRules.clean(t.options.get(i), MAX_OPTION, false);
                if (o.isBlank()) continue;
                if (t.correctOptions.contains(i)) correct.add(options.size());
                options.add(o);
            }
            if (options.size() < 2) return "closelook.question.error.options";
            if (correct.isEmpty() || (t.type == Type.SINGLE && correct.size() != 1)) return "closelook.question.error.correct";
        } else {
            for (String a : t.answers) {
                if (answers.size() >= MAX_ANSWERS) break;
                // Resposta cadastrada preserva os caracteres (a comparação exata depende disso); só corta o tamanho.
                String v = a.length() > MAX_ANSWER ? a.substring(0, MAX_ANSWER) : a;
                if (!v.isBlank()) answers.add(v);
            }
            if (answers.isEmpty()) return "closelook.question.error.answers";
        }
        String sound = t.sound == null ? "" : t.sound.trim();
        if (!sound.isEmpty() && (sound.length() > 96 || ResourceLocation.tryParse(sound) == null)) return "closelook.question.error.sound";
        q.text = text;
        q.type = t.type;
        q.options.clear();
        q.options.addAll(options);
        q.correctOptions.clear();
        q.correctOptions.addAll(correct);
        q.answers.clear();
        q.answers.addAll(answers);
        q.caseSensitive = t.caseSensitive;
        q.trimSpaces = t.trimSpaces;
        q.exact = t.exact;
        q.team = BoardRules.clean(t.team, MAX_TEAM, false);
        q.visibility = t.visibility == null ? Visibility.PRIVATE : t.visibility;
        q.sound = sound;
        q.effect = t.effect;
        q.message = BoardRules.clean(t.message, MAX_MESSAGE, false);
        return null;
    }

    public static Result create(QuestionStorage s, Actor a, UUID investigation, CompoundTag config, long now) {
        if (!a.serverAdmin()) return Result.fail(BoardStatus.NO_PERMISSION);
        Question q = new Question(UUID.randomUUID(), investigation);
        // Toda pergunta nova começa na modalidade individual; a modalidade se escolhe depois, na edição.
        CompoundTag c = config.copy();
        c.putString("mode", Mode.INDIVIDUAL.name());
        String error = apply(q, c);
        if (error != null) return new Result(BoardStatus.INVALID, q, null, false);
        q.mode = Mode.INDIVIDUAL;
        q.createdBy = a.id();
        q.createdByName = a.name();
        q.createdAt = now;
        q.modifiedAt = now;
        s.put(q);
        return new Result(BoardStatus.OK, q, null, false);
    }

    /** Edição: troca de modalidade fica registrada; as tentativas antigas permanecem como estavam. */
    public static Result update(QuestionStorage s, Actor a, Question q, CompoundTag config, long now) {
        if (q == null) return Result.fail(BoardStatus.NOT_FOUND);
        if (!a.serverAdmin()) return Result.fail(BoardStatus.NO_PERMISSION);
        Mode before = q.mode;
        Mode after = Mode.byName(config.getString("mode"));
        String error = apply(q, config);
        if (error != null) return new Result(BoardStatus.INVALID, q, null, false);
        if (after != before) {
            q.modeHistory.add(new Question.ModeChange(now, a.name(), before, after));
            q.mode = after;
        }
        q.modifiedAt = now;
        q.revision++;
        s.put(q);
        return new Result(BoardStatus.OK, q, null, false);
    }

    public static Result delete(QuestionStorage s, Actor a, Question q) {
        if (q == null) return Result.fail(BoardStatus.NOT_FOUND);
        if (!a.serverAdmin()) return Result.fail(BoardStatus.NO_PERMISSION);
        s.remove(q.id);
        return new Result(BoardStatus.OK, q, null, false);
    }

    /** Motivo de recusa da configuração (para mostrar ao administrador). */
    @Nullable
    public static String validate(Question base, CompoundTag config) {
        Question copy = new Question(base.id, base.investigationId);
        return apply(copy, config);
    }
}
