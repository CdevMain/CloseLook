package br.com.closelook.network.dto;

import br.com.closelook.network.AccessContext;
import br.com.closelook.sharing.InvestigationPermission;
import br.com.closelook.sharing.InvestigationRole;
import net.minecraft.network.FriendlyByteBuf;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Gerenciamento de participantes enviado a quem pode visualizar a investigação.
 * {@code permissions} são as permissões de quem recebe; servem só para habilitar controles.
 */
public record MembersView(UUID investigationId, String investigationName, UUID ownerId, String ownerName,
                          boolean ownerOnline, EnumSet<InvestigationPermission> permissions, boolean invitesEnabled,
                          int maxParticipants, List<Member> members, List<PendingInvite> invites,
                          AccessContext context) {

    public record Member(UUID id, String name, InvestigationRole role, EnumSet<InvestigationPermission> effective,
                         long joinedAt, boolean online) {
        void write(FriendlyByteBuf buf) {
            buf.writeUUID(id);
            buf.writeUtf(name);
            buf.writeEnum(role);
            buf.writeEnumSet(effective, InvestigationPermission.class);
            buf.writeLong(joinedAt);
            buf.writeBoolean(online);
        }

        static Member read(FriendlyByteBuf buf) {
            return new Member(buf.readUUID(), buf.readUtf(), buf.readEnum(InvestigationRole.class),
                    buf.readEnumSet(InvestigationPermission.class), buf.readLong(), buf.readBoolean());
        }
    }

    public record PendingInvite(UUID id, String inviteeName, String inviterName, InvestigationRole role,
                                EnumSet<InvestigationPermission> permissions, long createdAt, boolean cancellable) {
        void write(FriendlyByteBuf buf) {
            buf.writeUUID(id);
            buf.writeUtf(inviteeName);
            buf.writeUtf(inviterName);
            buf.writeEnum(role);
            buf.writeEnumSet(permissions, InvestigationPermission.class);
            buf.writeLong(createdAt);
            buf.writeBoolean(cancellable);
        }

        static PendingInvite read(FriendlyByteBuf buf) {
            return new PendingInvite(buf.readUUID(), buf.readUtf(), buf.readUtf(), buf.readEnum(InvestigationRole.class),
                    buf.readEnumSet(InvestigationPermission.class), buf.readLong(), buf.readBoolean());
        }
    }

    public boolean can(InvestigationPermission p) {
        return permissions.contains(p);
    }

    public int participantCount() {
        return members.size() + invites.size();
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeUUID(investigationId);
        buf.writeUtf(investigationName);
        buf.writeUUID(ownerId);
        buf.writeUtf(ownerName);
        buf.writeBoolean(ownerOnline);
        buf.writeEnumSet(permissions, InvestigationPermission.class);
        buf.writeBoolean(invitesEnabled);
        buf.writeVarInt(maxParticipants);
        buf.writeCollection(members, (b, m) -> m.write(b));
        buf.writeCollection(invites, (b, i) -> i.write(b));
        context.write(buf);
    }

    public static MembersView read(FriendlyByteBuf buf) {
        return new MembersView(buf.readUUID(), buf.readUtf(), buf.readUUID(), buf.readUtf(), buf.readBoolean(),
                buf.readEnumSet(InvestigationPermission.class), buf.readBoolean(), buf.readVarInt(),
                buf.readList(Member::read), buf.readList(PendingInvite::read), AccessContext.read(buf));
    }
}
