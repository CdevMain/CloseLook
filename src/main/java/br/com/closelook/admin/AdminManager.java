package br.com.closelook.admin;

import br.com.closelook.archive.ArchiveFolder;
import br.com.closelook.archive.FolderStorage;
import br.com.closelook.character.CharacterSheet;
import br.com.closelook.character.CharacterStorage;
import br.com.closelook.core.InvestigationManager;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.lore.LoreObject;
import br.com.closelook.lore.LoreStorage;
import br.com.closelook.question.Question;
import br.com.closelook.question.QuestionStorage;
import br.com.closelook.sharing.InvestigationMember;
import br.com.closelook.sharing.InvestigationRole;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Operações da administração sobre os dados do servidor, independentes de rede: estatísticas, busca global,
 * detecção de duplicatas, exportação/importação, duplicação, transferência e exclusão de investigações.
 */
public final class AdminManager {
    public static final int MAX_HITS = 100;
    public static final int EXPORT_FORMAT = 1;

    private AdminManager() {
    }

    /** Todos os armazenamentos do Close Look. */
    public record Stores(InvestigationStorage investigations, DocumentStorage documents, CharacterStorage characters,
                         FolderStorage folders, QuestionStorage questions, LoreStorage lore, AdminStorage admin) {
        public static Stores of(MinecraftServer server) {
            return new Stores(InvestigationStorage.get(server), DocumentStorage.get(server), CharacterStorage.get(server),
                    FolderStorage.get(server), QuestionStorage.get(server), LoreStorage.get(server), AdminStorage.get(server));
        }
    }

    public record Stats(int investigations, int players, int documents, int copies, int sheets, int photos, int questions,
                        int lore, int folders) {
    }

    public static Stats stats(Stores s) {
        int docs = 0, copies = 0, photos = 0;
        for (DocumentStorage.Entry e : s.documents().entries()) {
            docs++;
            if (e.parent() != null) copies++;
            if (e.type() == DocumentType.PHOTO) photos++;
        }
        return new Stats(s.investigations().all().size(), s.investigations().players().size(), docs, copies,
                s.characters().all().size(), photos, s.questions().all().size(), s.lore().all().size(), s.folders().all().size());
    }

    // ------------------------------------------------------------------ busca global

    public enum HitKind {INVESTIGATION, DOCUMENT, CHARACTER, LORE, QUESTION, TRUTH, FOLDER}

    public record Hit(HitKind kind, UUID id, String title, String detail) {
    }

    private static boolean has(String haystack, String q) {
        return haystack != null && haystack.toLowerCase(Locale.ROOT).contains(q);
    }

    /** Busca por texto em todos os registros (documentos: título e texto das páginas). */
    public static List<Hit> search(Stores s, String query) {
        List<Hit> out = new ArrayList<>();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return out;
        for (Investigation inv : s.investigations().all())
            if (has(inv.name(), q) || has(inv.description(), q) || has(inv.ownerName(), q))
                out.add(new Hit(HitKind.INVESTIGATION, inv.id(), inv.name(), inv.ownerName()));
        for (DocumentStorage.Entry e : s.documents().entries()) {
            if (out.size() >= MAX_HITS) break;
            boolean match = has(e.title(), q);
            String where = "";
            if (!match) {
                Document d = s.documents().get(e.id());
                if (d != null) {
                    for (int i = 0; i < d.pages().size() && !match; i++)
                        for (DocumentLayer l : d.pages().get(i).layers)
                            if (l.kind == DocumentLayer.Kind.TEXT && has(l.text, q)) {
                                match = true;
                                where = "p. " + (i + 1);
                                break;
                            }
                }
            }
            if (match) out.add(new Hit(HitKind.DOCUMENT, e.id(), e.title(), where.isEmpty() ? e.type().name() : e.type().name() + " · " + where));
        }
        for (CharacterSheet c : s.characters().all())
            if (has(c.name, q) || has(c.nicknames, q) || has(c.customId, q) || has(c.description, q) || has(c.notes, q))
                out.add(new Hit(HitKind.CHARACTER, c.id, c.name, c.ownerName == null ? "" : c.ownerName));
        for (LoreObject o : s.lore().all())
            if (has(o.name, q) || has(o.category, q) || has(o.description, q))
                out.add(new Hit(HitKind.LORE, o.id, o.name, o.category));
        for (Question qu : s.questions().all())
            if (has(qu.text, q)) out.add(new Hit(HitKind.QUESTION, qu.id, qu.text, ""));
        for (AdminStorage.TruthEntry t : s.admin().truths())
            if (has(t.title, q) || has(t.text, q)) out.add(new Hit(HitKind.TRUTH, t.id, t.title, t.category.name()));
        for (ArchiveFolder f : s.folders().all())
            if (has(f.name, q)) out.add(new Hit(HitKind.FOLDER, f.id, f.name, f.ownerName));
        return out.size() > MAX_HITS ? new ArrayList<>(out.subList(0, MAX_HITS)) : out;
    }

    // ------------------------------------------------------------------ duplicatas

    /** Assinatura de conteúdo do documento: tipo, título e páginas, ignorando os identificadores das camadas. */
    public static String signature(Document d) {
        ListTag pages = DocumentPage.saveAll(d.pages());
        for (Tag p : pages)
            for (Tag l : ((CompoundTag) p).getList("layers", Tag.TAG_COMPOUND)) ((CompoundTag) l).remove("id");
        return d.type().name() + "|" + d.title() + "|" + pages;
    }

    /** Grupos de documentos com conteúdo idêntico (dois ou mais registros diferentes). */
    public static List<List<Document>> duplicateDocuments(DocumentStorage docs) {
        Map<String, List<Document>> groups = new LinkedHashMap<>();
        for (DocumentStorage.Entry e : docs.entries()) {
            Document d = docs.get(e.id());
            if (d != null) groups.computeIfAbsent(signature(d), k -> new ArrayList<>()).add(d);
        }
        List<List<Document>> out = new ArrayList<>();
        for (List<Document> g : groups.values()) if (g.size() > 1) out.add(g);
        return out;
    }

    /** Objetos de lore com aviso de duplicação (mesmo UUID visto em dois lugares). */
    public static List<LoreObject> duplicateLore(LoreStorage lore) {
        List<LoreObject> out = new ArrayList<>();
        for (LoreObject o : lore.all())
            if (o.events.stream().anyMatch(e -> e.kind() == br.com.closelook.lore.LoreEvent.Kind.DUPLICATE)) out.add(o);
        return out;
    }

    // ------------------------------------------------------------------ investigações

    /** Cópia da investigação com UUID novo, do mesmo dono, sem participantes nem histórico anterior. */
    public static Investigation duplicate(InvestigationStorage storage, Investigation inv, UUID actor, String actorName, long now) {
        CompoundTag t = inv.save();
        UUID id = UUID.randomUUID();
        t.putUUID("id", id);
        t.putString("name", InvestigationManager.sanitizeName(inv.name() + " (cópia)"));
        t.put("members", new ListTag());
        t.put("history", new ListTag());
        t.putBoolean("archived", false);
        t.putBoolean("locked", false);
        t.putLong("created", now);
        Investigation copy = Investigation.load(t);
        copy.touch(now, actor, actorName, "duplicated_from", inv.name());
        storage.put(copy);
        return copy;
    }

    /** Transferência feita pela administração: o novo dono não precisa ser participante; o antigo vira administrador. */
    public static boolean transfer(InvestigationStorage storage, Investigation inv, UUID target, String targetName, UUID actor,
                                   String actorName, long now) {
        if (inv == null || target == null || inv.isOwner(target)) return false;
        UUID oldOwner = inv.owner();
        String oldName = inv.ownerName();
        inv.members().remove(target);
        inv.members().put(oldOwner, new InvestigationMember(oldOwner, oldName, InvestigationRole.ADMIN, now, target));
        inv.setOwner(target, targetName);
        inv.touch(now, actor, actorName, "ownership_transferred", targetName);
        storage.setDirty();
        return true;
    }

    /** Exclui a investigação, suas perguntas e convites pendentes. */
    public static boolean delete(Stores s, UUID id) {
        Investigation inv = s.investigations().remove(id);
        if (inv == null) return false;
        for (Question q : s.questions().of(id)) s.questions().remove(q.id);
        return true;
    }

    // ------------------------------------------------------------------ exportação e importação

    /** Pacote com todos os registros (imagens ficam fora: são referenciadas pelo hash). */
    public static CompoundTag export(Stores s, long now) {
        CompoundTag t = new CompoundTag();
        t.putInt("format", EXPORT_FORMAT);
        t.putLong("exported", now);
        ListTag inv = new ListTag();
        s.investigations().all().forEach(i -> inv.add(i.save()));
        t.put("investigations", inv);
        ListTag docs = new ListTag();
        for (DocumentStorage.Entry e : s.documents().entries()) {
            Document d = s.documents().get(e.id());
            if (d != null) docs.add(d.save());
        }
        t.put("documents", docs);
        ListTag chars = new ListTag();
        s.characters().all().forEach(c -> chars.add(c.save()));
        t.put("characters", chars);
        ListTag folders = new ListTag();
        s.folders().all().forEach(f -> folders.add(f.save()));
        t.put("folders", folders);
        ListTag questions = new ListTag();
        s.questions().all().forEach(q -> questions.add(q.save()));
        t.put("questions", questions);
        ListTag lore = new ListTag();
        s.lore().all().forEach(o -> lore.add(o.save()));
        t.put("lore", lore);
        ListTag truths = new ListTag();
        s.admin().truths().forEach(x -> truths.add(x.save()));
        t.put("truths", truths);
        return t;
    }

    public record ImportResult(Map<String, Integer> added, Map<String, Integer> skipped, @Nullable String error) {
        public int totalAdded() {
            return added.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    /**
     * Importa só registros que ainda não existem (pelo UUID); nada existente é sobrescrito. Registros
     * ilegíveis são contados como ignorados.
     */
    public static ImportResult importBundle(Stores s, CompoundTag t) {
        Map<String, Integer> added = new LinkedHashMap<>(), skipped = new LinkedHashMap<>();
        if (t.getInt("format") != EXPORT_FORMAT) return new ImportResult(added, skipped, "format");
        each(t, "investigations", added, skipped, c -> {
            Investigation x = Investigation.load(c);
            if (s.investigations().get(x.id()) != null) return false;
            s.investigations().put(x);
            return true;
        });
        each(t, "documents", added, skipped, c -> {
            Document x = Document.load(c);
            if (s.documents().exists(x.id())) return false;
            s.documents().put(x);
            return true;
        });
        each(t, "characters", added, skipped, c -> {
            CharacterSheet x = CharacterSheet.load(c);
            if (s.characters().get(x.id) != null) return false;
            s.characters().put(x);
            return true;
        });
        each(t, "folders", added, skipped, c -> {
            ArchiveFolder x = ArchiveFolder.load(c);
            if (s.folders().get(x.id) != null) return false;
            s.folders().put(x);
            return true;
        });
        each(t, "questions", added, skipped, c -> {
            Question x = Question.load(c);
            if (s.questions().get(x.id) != null) return false;
            s.questions().put(x);
            return true;
        });
        each(t, "lore", added, skipped, c -> {
            LoreObject x = LoreObject.load(c);
            if (s.lore().get(x.id) != null) return false;
            s.lore().put(x);
            return true;
        });
        each(t, "truths", added, skipped, c -> {
            AdminStorage.TruthEntry x = AdminStorage.TruthEntry.load(c);
            if (s.admin().truth(x.id) != null) return false;
            s.admin().putTruth(x);
            return true;
        });
        return new ImportResult(added, skipped, null);
    }

    private interface Importer {
        boolean add(CompoundTag c);
    }

    private static void each(CompoundTag t, String key, Map<String, Integer> added, Map<String, Integer> skipped, Importer importer) {
        ListTag l = t.getList(key, Tag.TAG_COMPOUND);
        int a = 0, sk = 0;
        for (int i = 0; i < l.size(); i++) {
            boolean ok;
            try {
                ok = importer.add(l.getCompound(i));
            } catch (RuntimeException e) {
                ok = false;
            }
            if (ok) a++;
            else sk++;
        }
        added.put(key, a);
        skipped.put(key, sk);
    }

    /** Relatório em texto para a DM (contagens e números por jogador). */
    public static String report(Stores s, long now) {
        Stats st = stats(s);
        StringBuilder b = new StringBuilder();
        b.append("Close Look — relatório ").append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new java.util.Date(now))).append('\n');
        b.append("Investigações: ").append(st.investigations()).append('\n');
        b.append("Jogadores: ").append(st.players()).append('\n');
        b.append("Documentos: ").append(st.documents()).append(" (cópias: ").append(st.copies()).append(", fotografias: ")
                .append(st.photos()).append(")\n");
        b.append("Fichas: ").append(st.sheets()).append('\n');
        b.append("Pastas: ").append(st.folders()).append('\n');
        b.append("Perguntas: ").append(st.questions()).append('\n');
        b.append("Objetos de lore: ").append(st.lore()).append("\n\n");
        b.append("Por jogador (investigações próprias / documentos / fichas):\n");
        s.investigations().players().stream().sorted(Comparator.comparing(p -> p.lastKnownName().toLowerCase(Locale.ROOT))).forEach(p -> {
            b.append("- ").append(p.lastKnownName().isEmpty() ? p.playerId().toString() : p.lastKnownName()).append(": ")
                    .append(s.investigations().ownedBy(p.playerId()).size()).append(" / ")
                    .append(s.documents().countOwnedBy(p.playerId())).append(" / ")
                    .append(s.characters().countOwnedBy(p.playerId()));
            if (p.isEditLocked()) b.append(" [edição bloqueada]");
            b.append('\n');
        });
        List<List<Document>> dup = duplicateDocuments(s.documents());
        b.append("\nDocumentos duplicados: ").append(dup.size()).append(" grupo(s)\n");
        for (List<Document> g : dup) b.append("- ").append(g.get(0).title()).append(" ×").append(g.size()).append('\n');
        return b.toString();
    }
}
