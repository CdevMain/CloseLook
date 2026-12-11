package br.com.closelook.question;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/**
 * Uma tentativa registrada pelo servidor. {@code seq} é a ordem global de chegada (define o primeiro
 * acerto na modalidade competitiva, nunca o relógio do cliente); {@code mode} é a modalidade vigente
 * no momento, para que mudanças posteriores não reescrevam o histórico.
 */
public record QuestionAttempt(UUID player, String name, String team, String answer, boolean correct, long time, long seq,
                              QuestionEnums.Mode mode) {
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("p", player);
        t.putString("n", name);
        t.putString("team", team);
        t.putString("a", answer);
        t.putBoolean("ok", correct);
        t.putLong("t", time);
        t.putLong("seq", seq);
        t.putString("mode", mode.name());
        return t;
    }

    public static QuestionAttempt load(CompoundTag t) {
        return new QuestionAttempt(t.getUUID("p"), t.getString("n"), t.getString("team"), t.getString("a"), t.getBoolean("ok"),
                t.getLong("t"), t.getLong("seq"), QuestionEnums.Mode.byName(t.getString("mode")));
    }
}
