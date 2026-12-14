package br.com.closelook.document;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Documento do Close Look. Cada documento (original ou cópia) tem UUID, conteúdo, histórico de
 * revisões e, se for cópia, a linhagem. Fica gravado em arquivo próprio
 * (world/closelook/documents/&lt;uuid&gt;.dat) pelo {@link DocumentStorage}.
 */
public final class Document {
    /** Quantas amostras cabem presas a um papel. */
    public static final int MAX_ATTACHMENTS = 3;

    private final UUID id;
    private final DocumentType type;
    private String title;
    private UUID owner;
    private String ownerName;
    private final long createdAt;
    private long modifiedAt;
    private int revision;
    private final List<DocumentPage> pages = new ArrayList<>();
    private final List<DocumentRevision> revisions = new ArrayList<>();
    private DocumentLineage lineage;
    private boolean alteredSinceCopy;
    private DocumentSource source;
    private boolean official, editLocked, archived;
    private final List<CompoundTag> attachments = new ArrayList<>();

    public Document(UUID id, DocumentType type, String title, UUID owner, String ownerName, long createdAt) {
        this.id = id;
        this.type = type;
        this.title = title;
        this.owner = owner;
        this.ownerName = ownerName;
        this.createdAt = createdAt;
        this.modifiedAt = createdAt;
    }

    public UUID id() { return id; }
    public DocumentType type() { return type; }
    public String title() { return title; }
    public void setTitle(String t) { this.title = t; }
    public UUID owner() { return owner; }
    public String ownerName() { return ownerName; }
    public boolean isOwner(UUID player) { return owner != null && owner.equals(player); }
    public long createdAt() { return createdAt; }
    public long modifiedAt() { return modifiedAt; }
    /** Número da revisão atual (a última da lista). */
    public int revision() { return revision; }
    public List<DocumentPage> pages() { return pages; }
    public List<DocumentRevision> revisions() { return revisions; }
    public DocumentLineage lineage() { return lineage; }
    public boolean isCopy() { return lineage != null; }
    /** Origem externa (livro/fotografia de outro mod), ou null para documentos do Close Look. */
    public DocumentSource source() { return source; }
    public void setSource(DocumentSource s) { this.source = s; }
    /** Marcado pela DM como documento oficial da narrativa. */
    public boolean isOfficial() { return official; }
    public void setOfficial(boolean v) { this.official = v; }
    /** Edição bloqueada pela DM (só a administração edita). */
    public boolean isEditLocked() { return editLocked; }
    public void setEditLocked(boolean v) { this.editLocked = v; }
    /** Arquivado pela DM: só leitura até ser recuperado. */
    public boolean isArchived() { return archived; }
    public void setArchived(boolean v) { this.archived = v; }
    /** Amostra ou lâmina presa ao papel (o item inteiro), ou null. */
    /** Amostras, lâminas e tiras presas ao papel, na ordem em que foram presas. */
    public List<CompoundTag> attachments() { return attachments; }
    /** Livros importados são registro fiel do original: só leitura. */
    public boolean isReadOnlyImport() { return source != null && source.kind() == DocumentSource.Kind.BOOK; }

    public DocumentState state() {
        if (lineage == null) return DocumentState.ORIGINAL;
        return alteredSinceCopy ? DocumentState.ALTERED_COPY : DocumentState.COPY;
    }

    public DocumentRevision revision(int number) {
        for (DocumentRevision r : revisions) if (r.number() == number) return r;
        return null;
    }

    /** Registra o conteúdo atual como nova revisão, mantendo a primeira e no máximo {@link DocumentRules#MAX_REVISIONS}. */
    public void commit(UUID author, String authorName, long now, String action) {
        revision++;
        modifiedAt = now;
        if (lineage != null && revision > 1) alteredSinceCopy = true;
        revisions.add(new DocumentRevision(revision, author, authorName, now, action, title, DocumentPage.copyAll(pages)));
        while (revisions.size() > DocumentRules.MAX_REVISIONS) revisions.remove(1);
    }

    /** Nova cópia independente: conteúdo copiado, UUID próprio, histórico começando do zero. */
    public Document copyAs(UUID newId, UUID by, String byName, long now) {
        Document c = new Document(newId, type, title, by, byName, now);
        c.pages.addAll(DocumentPage.copyAll(pages));
        UUID root = lineage == null ? id : lineage.root();
        int gen = lineage == null ? 1 : lineage.generation() + 1;
        c.lineage = new DocumentLineage(id, title, root, gen, revision, by, byName, now);
        c.commit(by, byName, now, "copied");
        return c;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("format", 1);
        t.putUUID("id", id);
        t.putString("type", type.name());
        t.putString("title", title);
        if (owner != null) t.putUUID("owner", owner);
        t.putString("ownerName", ownerName == null ? "" : ownerName);
        t.putLong("created", createdAt);
        t.putLong("modified", modifiedAt);
        t.putInt("rev", revision);
        t.put("pages", DocumentPage.saveAll(pages));
        ListTag revs = new ListTag();
        for (DocumentRevision r : revisions) revs.add(r.save());
        t.put("revisions", revs);
        if (lineage != null) t.put("lineage", lineage.save());
        if (source != null) t.put("source", source.save());
        t.putBoolean("altered", alteredSinceCopy);
        t.putBoolean("official", official);
        t.putBoolean("editLocked", editLocked);
        t.putBoolean("archived", archived);
        if (!attachments.isEmpty()) {
            ListTag l = new ListTag();
            l.addAll(attachments);
            t.put("attachments", l);
        }
        return t;
    }

    public static Document load(CompoundTag t) {
        Document d = new Document(t.getUUID("id"), DocumentType.byName(t.getString("type")), t.getString("title"),
                t.hasUUID("owner") ? t.getUUID("owner") : null, t.getString("ownerName"), t.getLong("created"));
        d.modifiedAt = t.getLong("modified");
        d.revision = t.getInt("rev");
        d.pages.addAll(DocumentPage.loadAll(t.getList("pages", Tag.TAG_COMPOUND)));
        ListTag revs = t.getList("revisions", Tag.TAG_COMPOUND);
        for (int i = 0; i < revs.size(); i++) d.revisions.add(DocumentRevision.load(revs.getCompound(i)));
        if (t.contains("lineage", Tag.TAG_COMPOUND)) d.lineage = DocumentLineage.load(t.getCompound("lineage"));
        d.alteredSinceCopy = t.getBoolean("altered");
        if (t.contains("source", Tag.TAG_COMPOUND)) d.source = DocumentSource.load(t.getCompound("source"));
        d.official = t.getBoolean("official");
        d.editLocked = t.getBoolean("editLocked");
        d.archived = t.getBoolean("archived");
        if (t.contains("attachment", Tag.TAG_COMPOUND)) d.attachments.add(t.getCompound("attachment"));
        ListTag att = t.getList("attachments", Tag.TAG_COMPOUND);
        for (int i = 0; i < att.size() && i < MAX_ATTACHMENTS; i++) d.attachments.add(att.getCompound(i));
        return d;
    }
}
