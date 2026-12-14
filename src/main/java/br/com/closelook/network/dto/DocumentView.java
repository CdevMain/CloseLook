package br.com.closelook.network.dto;

import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentState;
import br.com.closelook.document.DocumentType;
import br.com.closelook.network.DocContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Documento como o cliente o vê. {@code shownRevision} &gt; 0 indica que {@code pages} são de uma
 * revisão anterior (somente leitura). {@code mode}: OPEN abre a tela, REFRESH só atualiza uma tela
 * aberta e PREVIEW alimenta miniaturas do quadro.
 */
public record DocumentView(UUID id, DocumentType type, String title, DocumentState state, String ownerName,
                           int revision, long modifiedAt, List<DocumentPage> pages, boolean canEdit, DocContext context,
                           List<RevisionLine> revisions, Lineage lineage, int shownRevision, Mode mode,
                           Source source, boolean canTake, int flags, List<CompoundTag> attachments) {
    public static final int OFFICIAL = 1, EDIT_LOCKED = 2, ARCHIVED = 4;

    public enum Mode {OPEN, REFRESH, PREVIEW}

    /**
     * Origem de livro/fotografia importado de outro mod. {@code rawPages}: conteúdo original para o
     * leitor do jogo; {@code canRetrieve}: quem vê pode retirar o item físico guardado.
     */
    public record Source(String kind, String adapter, String level, String itemId, String author, List<String> rawPages,
                         boolean hasStoredItem, boolean canRetrieve) {
    }

    public record RevisionLine(int number, String author, long time, String action) {
    }

    /** Linhagem de uma cópia. {@code copies}: cópias feitas diretamente deste documento (títulos e donos). */
    public record Lineage(String parentTitle, boolean parentExists, String rootTitle, int generation, int sourceRevision,
                          String copiedBy, long copiedAt, List<String> copies, int copyCount) {
    }

    public boolean isRevision() {
        return shownRevision > 0;
    }

    public DocumentView withMode(Mode m) {
        return new DocumentView(id, type, title, state, ownerName, revision, modifiedAt, pages, canEdit, context, revisions,
                lineage, shownRevision, m, source, canTake, flags, attachments);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeUUID(id);
        buf.writeEnum(type);
        buf.writeUtf(title);
        buf.writeEnum(state);
        buf.writeUtf(ownerName);
        buf.writeVarInt(revision);
        buf.writeLong(modifiedAt);
        CompoundTag t = new CompoundTag();
        t.put("p", DocumentPage.saveAll(pages));
        net.minecraft.nbt.ListTag att = new net.minecraft.nbt.ListTag();
        att.addAll(attachments);
        t.put("att", att);
        buf.writeNbt(t);
        buf.writeBoolean(canEdit);
        context.write(buf);
        buf.writeVarInt(revisions.size());
        for (RevisionLine r : revisions) {
            buf.writeVarInt(r.number());
            buf.writeUtf(r.author());
            buf.writeLong(r.time());
            buf.writeUtf(r.action());
        }
        buf.writeVarInt(lineage.generation());
        buf.writeUtf(lineage.parentTitle());
        buf.writeBoolean(lineage.parentExists());
        buf.writeUtf(lineage.rootTitle());
        buf.writeVarInt(lineage.sourceRevision());
        buf.writeUtf(lineage.copiedBy());
        buf.writeLong(lineage.copiedAt());
        buf.writeCollection(lineage.copies(), FriendlyByteBuf::writeUtf);
        buf.writeVarInt(lineage.copyCount());
        buf.writeVarInt(shownRevision);
        buf.writeEnum(mode);
        buf.writeBoolean(source != null);
        if (source != null) {
            buf.writeUtf(source.kind());
            buf.writeUtf(source.adapter());
            buf.writeUtf(source.level());
            buf.writeUtf(source.itemId());
            buf.writeUtf(source.author());
            buf.writeCollection(source.rawPages(), (b, p) -> b.writeUtf(p, 32767));
            buf.writeBoolean(source.hasStoredItem());
            buf.writeBoolean(source.canRetrieve());
        }
        buf.writeBoolean(canTake);
        buf.writeVarInt(flags);
    }

    public static DocumentView read(FriendlyByteBuf buf) {
        UUID id = buf.readUUID();
        DocumentType type = buf.readEnum(DocumentType.class);
        String title = buf.readUtf();
        DocumentState state = buf.readEnum(DocumentState.class);
        String owner = buf.readUtf();
        int rev = buf.readVarInt();
        long modified = buf.readLong();
        CompoundTag t = buf.readAnySizeNbt();
        List<DocumentPage> pages = t == null ? new ArrayList<>() : DocumentPage.loadAll(t.getList("p", Tag.TAG_COMPOUND));
        boolean canEdit = buf.readBoolean();
        DocContext ctx = DocContext.read(buf);
        int n = buf.readVarInt();
        List<RevisionLine> revs = new ArrayList<>();
        for (int i = 0; i < n; i++) revs.add(new RevisionLine(buf.readVarInt(), buf.readUtf(), buf.readLong(), buf.readUtf()));
        int gen = buf.readVarInt();
        Lineage lineage = new Lineage(buf.readUtf(), buf.readBoolean(), buf.readUtf(), gen, buf.readVarInt(), buf.readUtf(),
                buf.readLong(), buf.readList(FriendlyByteBuf::readUtf), buf.readVarInt());
        int shown = buf.readVarInt();
        Mode mode = buf.readEnum(Mode.class);
        Source source = null;
        if (buf.readBoolean())
            source = new Source(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(),
                    buf.readList(b -> b.readUtf(32767)), buf.readBoolean(), buf.readBoolean());
        boolean canTake = buf.readBoolean();
        int flags = buf.readVarInt();
        return new DocumentView(id, type, title, state, owner, rev, modified, pages, canEdit, ctx, revs, lineage,
                shown, mode, source, canTake, flags, t == null ? List.of()
                : t.getList("att", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast).toList());
    }
}
