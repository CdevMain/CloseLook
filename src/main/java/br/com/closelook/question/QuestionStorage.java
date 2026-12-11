package br.com.closelook.question;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Perguntas do mundo (world/data/closelook_questions.dat) e o contador global de chegada das tentativas. */
public final class QuestionStorage extends SavedData {
    public static final String DATA_NAME = "closelook_questions";
    private final Map<UUID, Question> questions = new LinkedHashMap<>();
    private long seq;

    public static QuestionStorage get(MinecraftServer server) {
        return server.getLevel(Level.OVERWORLD).getDataStorage().computeIfAbsent(QuestionStorage::load, QuestionStorage::new, DATA_NAME);
    }

    public Question get(UUID id) {
        return id == null ? null : questions.get(id);
    }

    public Collection<Question> all() {
        return questions.values();
    }

    public List<Question> of(UUID investigation) {
        List<Question> l = new ArrayList<>();
        for (Question q : questions.values()) if (q.investigationId.equals(investigation)) l.add(q);
        l.sort(Comparator.comparingLong(q -> q.createdAt));
        return l;
    }

    public void put(Question q) {
        questions.put(q.id, q);
        setDirty();
    }

    public Question remove(UUID id) {
        Question q = questions.remove(id);
        if (q != null) setDirty();
        return q;
    }

    /** Próximo número de chegada (ordem definida pelo servidor). */
    public long nextSeq() {
        setDirty();
        return ++seq;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag l = new ListTag();
        questions.values().forEach(q -> l.add(q.save()));
        tag.put("questions", l);
        tag.putLong("seq", seq);
        tag.putInt("format", 1);
        return tag;
    }

    public static QuestionStorage load(CompoundTag tag) {
        QuestionStorage s = new QuestionStorage();
        ListTag l = tag.getList("questions", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            Question q = Question.load(l.getCompound(i));
            s.questions.put(q.id, q);
        }
        s.seq = tag.getLong("seq");
        return s;
    }

    /** Gravação atômica com cópia da versão anterior (ver {@link br.com.closelook.core.SafeData}). */
    @Override
    public void save(java.io.File file) {
        br.com.closelook.core.SafeData.write(this, file);
    }
}
