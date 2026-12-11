package br.com.closelook.network.packets;

import br.com.closelook.core.BackupService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Pedido do jogador sobre os próprios backups: listar ou restaurar (tudo ou uma investigação). O dono do
 * backup é sempre quem pede; a administração restaura backups de outros pelo painel.
 */
public record C2SBackupOp(Op op, String day, @Nullable UUID investigation) {
    public enum Op {LIST, RESTORE}

    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(op);
        buf.writeUtf(day, 16);
        buf.writeBoolean(investigation != null);
        if (investigation != null) buf.writeUUID(investigation);
    }

    public static C2SBackupOp decode(FriendlyByteBuf buf) {
        Op op = buf.readEnum(Op.class);
        String day = buf.readUtf(16);
        UUID inv = buf.readBoolean() ? buf.readUUID() : null;
        return new C2SBackupOp(op, day, inv);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null) {
            if (op == Op.RESTORE) {
                LocalDate d = BackupService.day(day);
                if (d != null) BackupService.restore(p, p.getUUID(), d, investigation);
            }
            BackupService.sendList(p);
        }
        ctx.get().setPacketHandled(true);
    }
}
