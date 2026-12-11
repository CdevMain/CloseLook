package br.com.closelook.question;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

/** Pergunta de uma investigação, com a configuração de validação, modalidade, privacidade e o histórico. */
public final class Question {
    public static final String DEFAULT_SOUND = "minecraft:ui.toast.challenge_complete";

    public record ModeChange(long time, String by, QuestionEnums.Mode from, QuestionEnums.Mode to) {
        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putLong("t", time);
            t.putString("by", by);
            t.putString("from", from.name());
            t.putString("to", to.name());
            return t;
        }

        static ModeChange load(CompoundTag t) {
            return new ModeChange(t.getLong("t"), t.getString("by"), QuestionEnums.Mode.byName(t.getString("from")),
                    QuestionEnums.Mode.byName(t.getString("to")));
        }
    }

    public final UUID id;
    public final UUID investigationId;
    public String text = "";
    public QuestionEnums.Type type = QuestionEnums.Type.WRITTEN;
    public final List<String> options = new ArrayList<>();
    public final TreeSet<Integer> correctOptions = new TreeSet<>();
    public final List<String> answers = new ArrayList<>();
    public boolean caseSensitive;
    public boolean trimSpaces = true;
    public boolean exact;
    public QuestionEnums.Mode mode = QuestionEnums.Mode.INDIVIDUAL;
    public String team = "";
    public QuestionEnums.Visibility visibility = QuestionEnums.Visibility.PRIVATE;
    public String sound = DEFAULT_SOUND;
    public QuestionEnums.Effect effect = QuestionEnums.Effect.TITLE;
    public String message = "";
    public UUID createdBy;
    public String createdByName = "";
    public long createdAt, modifiedAt;
    public int revision;
    public final List<QuestionAttempt> attempts = new ArrayList<>();
    public final List<ModeChange> modeHistory = new ArrayList<>();

    public Question(UUID id, UUID investigationId) {
        this.id = id;
        this.investigationId = investigationId;
    }

    /** Só a configuração (o que o editor envia e recebe), sem tentativas nem histórico. */
    public CompoundTag saveConfig() {
        CompoundTag t = new CompoundTag();
        t.putString("text", text);
        t.putString("type", type.name());
        ListTag o = new ListTag();
        options.forEach(s -> o.add(StringTag.valueOf(s)));
        t.put("options", o);
        t.put("correct", new IntArrayTag(correctOptions.stream().mapToInt(Integer::intValue).toArray()));
        ListTag a = new ListTag();
        answers.forEach(s -> a.add(StringTag.valueOf(s)));
        t.put("answers", a);
        t.putBoolean("case", caseSensitive);
        t.putBoolean("trim", trimSpaces);
        t.putBoolean("exact", exact);
        t.putString("mode", mode.name());
        t.putString("team", team);
        t.putString("visibility", visibility.name());
        t.putString("sound", sound);
        t.putString("effect", effect.name());
        t.putString("message", message);
        return t;
    }

    public CompoundTag save() {
        CompoundTag t = saveConfig();
        t.putUUID("id", id);
        t.putUUID("inv", investigationId);
        if (createdBy != null) t.putUUID("by", createdBy);
        t.putString("byName", createdByName);
        t.putLong("created", createdAt);
        t.putLong("modified", modifiedAt);
        t.putInt("rev", revision);
        ListTag at = new ListTag();
        attempts.forEach(x -> at.add(x.save()));
        t.put("attempts", at);
        ListTag mh = new ListTag();
        modeHistory.forEach(x -> mh.add(x.save()));
        t.put("modeHistory", mh);
        return t;
    }

    public static Question load(CompoundTag t) {
        Question q = new Question(t.getUUID("id"), t.getUUID("inv"));
        readConfigInto(q, t);
        q.createdBy = t.hasUUID("by") ? t.getUUID("by") : null;
        q.createdByName = t.getString("byName");
        q.createdAt = t.getLong("created");
        q.modifiedAt = t.getLong("modified");
        q.revision = t.getInt("rev");
        ListTag at = t.getList("attempts", Tag.TAG_COMPOUND);
        for (int i = 0; i < at.size(); i++) q.attempts.add(QuestionAttempt.load(at.getCompound(i)));
        ListTag mh = t.getList("modeHistory", Tag.TAG_COMPOUND);
        for (int i = 0; i < mh.size(); i++) q.modeHistory.add(ModeChange.load(mh.getCompound(i)));
        return q;
    }

    /** Lê a configuração crua (sem validar); a validação fica em {@code QuestionManager}. */
    public static void readConfigInto(Question q, CompoundTag t) {
        q.text = t.getString("text");
        q.type = QuestionEnums.Type.byName(t.getString("type"));
        q.options.clear();
        ListTag o = t.getList("options", Tag.TAG_STRING);
        for (int i = 0; i < o.size(); i++) q.options.add(o.getString(i));
        q.correctOptions.clear();
        for (int i : t.getIntArray("correct")) q.correctOptions.add(i);
        q.answers.clear();
        ListTag a = t.getList("answers", Tag.TAG_STRING);
        for (int i = 0; i < a.size(); i++) q.answers.add(a.getString(i));
        q.caseSensitive = t.getBoolean("case");
        q.trimSpaces = !t.contains("trim") || t.getBoolean("trim");
        q.exact = t.getBoolean("exact");
        q.mode = QuestionEnums.Mode.byName(t.getString("mode"));
        q.team = t.getString("team");
        q.visibility = QuestionEnums.Visibility.byName(t.getString("visibility"));
        q.sound = t.contains("sound") ? t.getString("sound") : DEFAULT_SOUND;
        q.effect = QuestionEnums.Effect.byName(t.getString("effect"));
        q.message = t.getString("message");
    }
}
