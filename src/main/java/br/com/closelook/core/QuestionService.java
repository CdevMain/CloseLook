package br.com.closelook.core;

import br.com.closelook.admin.AdminPermissions;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.network.AccessContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.S2CQuestionData;
import br.com.closelook.question.Question;
import br.com.closelook.question.QuestionAttempt;
import br.com.closelook.question.QuestionEnums;
import br.com.closelook.question.QuestionStorage;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lado servidor das perguntas: acesso (VIEW na investigação; administração para gerenciar), montagem
 * das telas respeitando a privacidade, avisos de acerto e atualização de quem está com a tela aberta.
 */
public final class QuestionService {
    private record Viewing(UUID investigation, UUID question, AccessContext ctx) {
    }

    private static final Map<UUID, Viewing> VIEWERS = new ConcurrentHashMap<>();

    private QuestionService() {
    }

    public static void untrack(UUID player) {
        VIEWERS.remove(player);
    }

    public static void clear() {
        VIEWERS.clear();
    }

    public static String teamOf(ServerPlayer p) {
        net.minecraft.world.scores.Team t = p.getTeam();
        return t == null ? "" : t.getName();
    }

    private static SharingManager.Actor actor(ServerPlayer p) {
        return SharingManager.Actor.of(InvestigationStorage.get(p.server), p);
    }

    private static Investigation investigation(ServerPlayer p, UUID id) {
        InvestigationStorage storage = InvestigationStorage.get(p.server);
        Investigation inv = storage.get(id);
        return inv != null && PermissionManager.has(storage, inv, p, InvestigationPermission.VIEW) ? inv : null;
    }

    private static void status(ServerPlayer p, BoardStatus s) {
        p.displayClientMessage(Component.translatable(s.translationKey()), true);
    }

    // ------------------------------------------------------------------ telas

    public static void list(ServerPlayer p, UUID investigationId, AccessContext ctx) {
        Investigation inv = investigation(p, investigationId);
        if (inv == null) {
            InvestigationAccess.deny(p);
            return;
        }
        VIEWERS.put(p.getUUID(), new Viewing(inv.id(), null, ctx));
        NetworkHandler.sendTo(p, new S2CQuestionData(S2CQuestionData.Kind.LIST, listTag(p, inv, ctx)));
    }

    private static CompoundTag listTag(ServerPlayer p, Investigation inv, AccessContext ctx) {
        boolean admin = AdminPermissions.isAdmin(p);
        String team = teamOf(p);
        CompoundTag t = new CompoundTag();
        t.putUUID("inv", inv.id());
        t.putString("invName", inv.name());
        t.putBoolean("admin", admin);
        writeCtx(t, ctx);
        ListTag lines = new ListTag();
        for (Question q : QuestionStorage.get(p.server).of(inv.id())) {
            QuestionManager.PlayerState st = QuestionManager.state(q, p.getUUID(), team);
            CompoundTag l = new CompoundTag();
            l.putUUID("id", q.id);
            l.putString("text", q.text);
            l.putString("type", q.type.name());
            l.putString("mode", q.mode.name());
            l.putString("state", st.solved() ? "SOLVED" : st.attempts() > 0 ? "WRONG" : "NEW");
            l.putString("winner", st.winner() == null ? "" : st.winner().name());
            l.putInt("attempts", st.attempts());
            if (admin) l.putInt("total", q.attempts.size());
            lines.add(l);
        }
        t.put("lines", lines);
        return t;
    }

    public static void open(ServerPlayer p, UUID questionId, AccessContext ctx) {
        Question q = QuestionStorage.get(p.server).get(questionId);
        Investigation inv = q == null ? null : investigation(p, q.investigationId);
        if (inv == null) {
            InvestigationAccess.deny(p);
            return;
        }
        VIEWERS.put(p.getUUID(), new Viewing(inv.id(), q.id, ctx));
        NetworkHandler.sendTo(p, new S2CQuestionData(S2CQuestionData.Kind.VIEW, viewTag(p, q, inv, ctx)));
    }

    /** Resposta enviada formatada para leitura (escolhas viram o texto das alternativas). */
    public static String display(Question q, String answer) {
        if (!q.type.isChoice()) return answer;
        TreeSet<Integer> set = QuestionManager.parseChoice(q, answer);
        if (set == null) return answer;
        List<String> parts = new ArrayList<>();
        for (int i : set) parts.add(i < q.options.size() ? q.options.get(i) : "#" + i);
        return String.join("; ", parts);
    }

    private static CompoundTag viewTag(ServerPlayer p, Question q, Investigation inv, AccessContext ctx) {
        boolean admin = AdminPermissions.isAdmin(p);
        String team = teamOf(p);
        QuestionManager.PlayerState st = QuestionManager.state(q, p.getUUID(), team);
        CompoundTag t = new CompoundTag();
        t.putUUID("id", q.id);
        t.putUUID("inv", inv.id());
        t.putString("invName", inv.name());
        writeCtx(t, ctx);
        t.putString("text", q.text);
        t.putString("type", q.type.name());
        ListTag opts = new ListTag();
        q.options.forEach(o -> opts.add(StringTag.valueOf(o)));
        t.put("options", opts);
        t.putString("mode", q.mode.name());
        t.putString("visibility", q.visibility.name());
        t.putString("team", q.team);
        t.putBoolean("solved", st.solved());
        t.putBoolean("ownCorrect", st.ownCorrect());
        t.putString("solvedBy", st.solvedBy() != null && !st.ownCorrect() ? st.solvedBy().name() : "");
        t.putString("winner", st.winner() == null ? "" : st.winner().name());
        t.putBoolean("canAnswer", !st.ownCorrect() && (!st.solved() || q.mode == QuestionEnums.Mode.COMPETITIVE));
        t.putBoolean("admin", admin);
        ListTag attempts = new ListTag();
        for (QuestionAttempt a : q.attempts) {
            if (!QuestionManager.canSee(q, p.getUUID(), team, admin, a)) continue;
            CompoundTag l = new CompoundTag();
            l.putString("name", a.name());
            l.putString("answer", display(q, a.answer()));
            l.putBoolean("ok", a.correct());
            l.putLong("time", a.time());
            l.putLong("seq", a.seq());
            l.putString("mode", a.mode().name());
            l.putBoolean("mine", a.player().equals(p.getUUID()));
            attempts.add(l);
        }
        t.put("attempts", attempts);
        if (admin) {
            t.put("config", q.saveConfig());
            ListTag hist = new ListTag();
            for (Question.ModeChange m : q.modeHistory) {
                CompoundTag h = new CompoundTag();
                h.putLong("t", m.time());
                h.putString("by", m.by());
                h.putString("from", m.from().name());
                h.putString("to", m.to().name());
                hist.add(h);
            }
            t.put("modeHistory", hist);
            t.putString("createdBy", q.createdByName);
            t.putLong("created", q.createdAt);
            t.putLong("modified", q.modifiedAt);
            Set<String> participants = new LinkedHashSet<>();
            q.attempts.forEach(a -> participants.add(a.name()));
            t.putInt("participants", participants.size());
        }
        return t;
    }

    private static void writeCtx(CompoundTag t, AccessContext ctx) {
        t.putString("ctxSource", ctx.source().name());
        if (ctx.pos() != null) t.putLong("ctxPos", ctx.pos().asLong());
    }

    public static AccessContext readCtx(CompoundTag t) {
        AccessContext.Source s;
        try {
            s = AccessContext.Source.valueOf(t.getString("ctxSource"));
        } catch (IllegalArgumentException e) {
            s = AccessContext.Source.RECORDER;
        }
        return s == AccessContext.Source.RECORDER || !t.contains("ctxPos") ? AccessContext.RECORDER
                : new AccessContext(s, net.minecraft.core.BlockPos.of(t.getLong("ctxPos")));
    }

    /** Reenvia lista/pergunta a quem está com a tela da investigação aberta. */
    public static void refresh(MinecraftServer server, UUID investigationId) {
        QuestionStorage storage = QuestionStorage.get(server);
        for (Map.Entry<UUID, Viewing> e : new ArrayList<>(VIEWERS.entrySet())) {
            Viewing v = e.getValue();
            if (!v.investigation().equals(investigationId)) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null) {
                VIEWERS.remove(e.getKey());
                continue;
            }
            Investigation inv = investigation(p, investigationId);
            if (inv == null) {
                VIEWERS.remove(e.getKey());
                continue;
            }
            Question q = v.question() == null ? null : storage.get(v.question());
            if (q != null) NetworkHandler.sendTo(p, new S2CQuestionData(S2CQuestionData.Kind.VIEW, viewTag(p, q, inv, v.ctx())));
            else {
                VIEWERS.put(e.getKey(), new Viewing(investigationId, null, v.ctx()));
                NetworkHandler.sendTo(p, new S2CQuestionData(S2CQuestionData.Kind.LIST, listTag(p, inv, v.ctx())));
            }
        }
    }

    // ------------------------------------------------------------------ operações

    public static void submit(ServerPlayer p, UUID questionId, String answer) {
        QuestionStorage storage = QuestionStorage.get(p.server);
        Question q = storage.get(questionId);
        if (q == null || investigation(p, q.investigationId) == null) {
            InvestigationAccess.deny(p);
            return;
        }
        QuestionManager.Result r = QuestionManager.submit(storage, q, actor(p), teamOf(p), answer, System.currentTimeMillis());
        if (!r.ok()) {
            if (r.status() == BoardStatus.ALREADY_DONE) p.displayClientMessage(Component.translatable("closelook.question.already_solved"), true);
            else status(p, r.status());
            return;
        }
        if (r.attempt().correct()) announce(p, q, r.attempt(), r.winner());
        else p.displayClientMessage(Component.translatable("closelook.question.wrong"), true);
        refresh(p.server, q.investigationId);
    }

    /**
     * Confirmação de acerto: quem acertou recebe som, efeito e mensagem; na coletiva, quem foi coberto
     * pelo acerto também. Os demais são avisados conforme a visibilidade, sem nunca receber a resposta.
     */
    private static void announce(ServerPlayer solver, Question q, QuestionAttempt a, boolean winner) {
        MinecraftServer server = solver.server;
        InvestigationStorage storage = InvestigationStorage.get(server);
        Investigation inv = storage.get(q.investigationId);
        send(solver, q, a, winner, true, true);
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            if (other == solver) continue;
            boolean participant = inv != null && PermissionManager.has(storage, inv, other, InvestigationPermission.VIEW);
            String team = teamOf(other);
            boolean covered = participant && a.mode() == QuestionEnums.Mode.COLLECTIVE
                    && (q.team.isEmpty() || (q.team.equals(a.team()) && q.team.equals(team)));
            boolean notify = switch (q.visibility) {
                case PRIVATE -> false;
                case TEAM -> participant && !team.isEmpty() && team.equals(a.team());
                case INVESTIGATION -> participant;
                case PUBLIC -> true;
            };
            if (covered) send(other, q, a, winner, false, true);
            else if (notify) send(other, q, a, winner, false, false);
            else if (participant && winner) send(other, q, a, true, false, false);
        }
    }

    private static void send(ServerPlayer to, Question q, QuestionAttempt a, boolean winner, boolean self, boolean effect) {
        InvestigationStorage storage = InvestigationStorage.get(to.server);
        Investigation inv = storage.get(q.investigationId);
        boolean participant = inv != null && PermissionManager.has(storage, inv, to, InvestigationPermission.VIEW);
        CompoundTag t = new CompoundTag();
        // Quem não participa da investigação (aviso público) não recebe o texto da pergunta.
        t.putString("question", participant ? q.text : "");
        t.putString("investigation", inv == null ? "" : inv.name());
        t.putString("solver", a.name());
        t.putBoolean("self", self);
        t.putBoolean("winner", winner);
        t.putBoolean("collective", a.mode() == QuestionEnums.Mode.COLLECTIVE);
        t.putBoolean("effect", effect);
        t.putString("sound", effect || self ? q.sound : "");
        t.putString("visual", q.effect.name());
        t.putString("message", q.message);
        NetworkHandler.sendTo(to, new S2CQuestionData(S2CQuestionData.Kind.SOLVED, t));
    }

    public static void save(ServerPlayer p, UUID investigationId, UUID questionId, CompoundTag config, AccessContext ctx) {
        QuestionStorage storage = QuestionStorage.get(p.server);
        SharingManager.Actor a = actor(p);
        if (!a.serverAdmin()) {
            status(p, BoardStatus.NO_PERMISSION);
            return;
        }
        Question existing = questionId == null ? null : storage.get(questionId);
        UUID inv = existing != null ? existing.investigationId : investigationId;
        if (InvestigationStorage.get(p.server).get(inv) == null) {
            status(p, BoardStatus.NOT_FOUND);
            return;
        }
        String error = QuestionManager.validate(existing != null ? existing : new Question(UUID.randomUUID(), inv), config);
        if (error != null) {
            p.displayClientMessage(Component.translatable(error), true);
            return;
        }
        long now = System.currentTimeMillis();
        QuestionManager.Result r = existing == null ? QuestionManager.create(storage, a, inv, config, now)
                : QuestionManager.update(storage, a, existing, config, now);
        if (!r.ok()) {
            status(p, r.status());
            return;
        }
        p.displayClientMessage(Component.translatable("closelook.question.saved"), true);
        VIEWERS.put(p.getUUID(), new Viewing(inv, r.question().id, ctx));
        refresh(p.server, inv);
    }

    public static void delete(ServerPlayer p, UUID questionId) {
        QuestionStorage storage = QuestionStorage.get(p.server);
        Question q = storage.get(questionId);
        QuestionManager.Result r = QuestionManager.delete(storage, actor(p), q);
        if (!r.ok()) {
            status(p, r.status());
            return;
        }
        p.displayClientMessage(Component.translatable("closelook.question.deleted"), true);
        refresh(p.server, q.investigationId);
    }
}
