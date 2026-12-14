package br.com.closelook.audio;

import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.S2CTapeSound;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Os sons do ambiente de uma fita tocando: cada um sai do aparelho no instante em que foi gravado. */
public final class TapeSounds {
    private static final double RANGE = 24;
    /** Atraso acima disto (servidor travado, jogo pausado): o som já passou, não toca amontoado. */
    private static final int LATE_MS = 600;
    private final Recording.Sound[] sounds;
    private final ServerLevel level;
    private final BlockPos pos;
    /** Quem leva o aparelho; nulo se ele está parado num bloco. */
    @javax.annotation.Nullable
    private final net.minecraft.world.entity.Entity holder;
    private int next;
    private boolean played;

    public TapeSounds(ServerLevel level, BlockPos pos, Recording rec, int fromMs) {
        this(level, pos.immutable(), null, rec, fromMs);
    }

    public TapeSounds(ServerLevel level, net.minecraft.world.entity.Entity holder, Recording rec, int fromMs) {
        this(level, holder.blockPosition(), holder, rec, fromMs);
    }

    private TapeSounds(ServerLevel level, BlockPos pos, @javax.annotation.Nullable net.minecraft.world.entity.Entity holder, Recording rec, int fromMs) {
        this.level = level;
        this.pos = pos;
        this.holder = holder;
        sounds = rec.sounds();
        while (next < sounds.length && sounds[next].timeMs() < fromMs) next++;
    }

    public void tick(int headMs) {
        for (; next < sounds.length && sounds[next].timeMs() <= headMs; next++) {
            Recording.Sound s = sounds[next];
            boolean end = s.volume() == 0;
            if (!end && headMs - s.timeMs() > LATE_MS) continue;
            send(new S2CTapeSound(pos, who(), s.id(), s.volume(), s.pitch()));
            played = true;
            // um gravador perto, gravando, também ouve esta fita
            if (!end) RecorderSessions.sound(level.dimension(), at(), s.id(), s.volume(), s.pitch(), 16);
        }
    }

    public void stop() {
        if (played) send(new S2CTapeSound(pos, who(), "", 0, 1));
        played = false;
        next = sounds.length;
    }

    private int who() {
        return holder == null ? -1 : holder.getId();
    }

    private Vec3 at() {
        return holder == null ? Vec3.atCenterOf(pos) : holder.getEyePosition();
    }

    private void send(S2CTapeSound m) {
        Vec3 c = at();
        // o aviso de parar vai mais longe: quem se afastou também precisa dele
        double r = m.volume() == 0 ? RANGE * 4 : RANGE;
        for (ServerPlayer p : level.players()) if (p.distanceToSqr(c) <= r * r) NetworkHandler.sendTo(p, m);
    }
}
