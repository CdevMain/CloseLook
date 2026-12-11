package br.com.closelook.network.dto;

import br.com.closelook.sharing.InvestigationPermission;
import br.com.closelook.sharing.InvestigationRole;
import net.minecraft.network.FriendlyByteBuf;

import java.util.EnumSet;
import java.util.UUID;

/** Convite pendente como o jogador convidado o vê (sem dados internos da investigação). */
public record ReceivedInvite(UUID id, String investigationName, String ownerName, String inviterName,
                             InvestigationRole role, EnumSet<InvestigationPermission> permissions, long createdAt) {

    public void write(FriendlyByteBuf buf) {
        buf.writeUUID(id);
        buf.writeUtf(investigationName);
        buf.writeUtf(ownerName);
        buf.writeUtf(inviterName);
        buf.writeEnum(role);
        buf.writeEnumSet(permissions, InvestigationPermission.class);
        buf.writeLong(createdAt);
    }

    public static ReceivedInvite read(FriendlyByteBuf buf) {
        return new ReceivedInvite(buf.readUUID(), buf.readUtf(), buf.readUtf(), buf.readUtf(),
                buf.readEnum(InvestigationRole.class), buf.readEnumSet(InvestigationPermission.class), buf.readLong());
    }
}
