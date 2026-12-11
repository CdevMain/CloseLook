package br.com.closelook.network.dto;

import br.com.closelook.network.FolderContext;
import net.minecraft.network.FriendlyByteBuf;

import java.util.List;
import java.util.UUID;

/** Conteúdo de uma pasta enviado a quem pode consultá-la. {@code siblings}: outras pastas organizáveis do mesmo Arquivo. */
public record FolderView(FolderContext context, UUID id, String name, String ownerName, long createdAt, long modifiedAt,
                         List<Entry> entries, List<Member> members, boolean canEdit, boolean canManage, List<Sibling> siblings) {
    public record Entry(UUID id, String kind, UUID ref, String title, String detail, boolean exists) {
    }

    public record Member(UUID id, String name, String role) {
    }

    public record Sibling(UUID id, String name) {
    }

    public void write(FriendlyByteBuf buf) {
        context.write(buf);
        buf.writeUUID(id);
        buf.writeUtf(name);
        buf.writeUtf(ownerName);
        buf.writeLong(createdAt);
        buf.writeLong(modifiedAt);
        buf.writeCollection(entries, (b, e) -> {
            b.writeUUID(e.id());
            b.writeUtf(e.kind());
            b.writeUUID(e.ref());
            b.writeUtf(e.title());
            b.writeUtf(e.detail());
            b.writeBoolean(e.exists());
        });
        buf.writeCollection(members, (b, m) -> {
            b.writeUUID(m.id());
            b.writeUtf(m.name());
            b.writeUtf(m.role());
        });
        buf.writeBoolean(canEdit);
        buf.writeBoolean(canManage);
        buf.writeCollection(siblings, (b, s) -> {
            b.writeUUID(s.id());
            b.writeUtf(s.name());
        });
    }

    public static FolderView read(FriendlyByteBuf buf) {
        return new FolderView(FolderContext.read(buf), buf.readUUID(), buf.readUtf(), buf.readUtf(), buf.readLong(), buf.readLong(),
                buf.readList(b -> new Entry(b.readUUID(), b.readUtf(), b.readUUID(), b.readUtf(), b.readUtf(), b.readBoolean())),
                buf.readList(b -> new Member(b.readUUID(), b.readUtf(), b.readUtf())), buf.readBoolean(), buf.readBoolean(),
                buf.readList(b -> new Sibling(b.readUUID(), b.readUtf())));
    }
}
