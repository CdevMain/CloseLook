package br.com.closelook.backup;

import br.com.closelook.CloseLook;
import br.com.closelook.admin.AdminManager.Stores;
import br.com.closelook.archive.ArchiveFolder;
import br.com.closelook.archive.FolderEntry;
import br.com.closelook.board.BoardRules;
import br.com.closelook.character.CharacterSheet;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.question.Question;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Backups individuais: um conjunto por jogador (pasta com o UUID), um backup por dia, só os dois mais
 * recentes. O snapshot reúne as investigações do jogador (com quadro, relações, participantes e permissões),
 * as perguntas delas, os documentos/fichas/pastas dele e os que essas investigações e pastas referenciam.
 * Imagens ficam de fora: são referenciadas pelo hash no armazenamento persistente.
 */
public final class BackupManager {
    public static final int KEEP = 2;
    public static final int FORMAT = 1;
    private static final String FILE = "backup.dat";

    private BackupManager() {
    }

    // ------------------------------------------------------------------ snapshot

    /** Jogadores com algum dado próprio (dono de investigação, documento, ficha ou pasta). */
    public static Set<UUID> playersWithData(Stores s) {
        Set<UUID> out = new LinkedHashSet<>();
        s.investigations().all().forEach(i -> out.add(i.owner()));
        for (DocumentStorage.Entry e : s.documents().entries()) if (e.owner() != null) out.add(e.owner());
        s.characters().all().forEach(c -> {
            if (c.owner != null) out.add(c.owner);
        });
        s.folders().all().forEach(f -> {
            if (f.owner != null) out.add(f.owner);
        });
        return out;
    }

    public static CompoundTag snapshot(Stores s, UUID player, long now) {
        List<Investigation> owned = s.investigations().ownedBy(player);
        Set<UUID> docIds = new LinkedHashSet<>(), charIds = new LinkedHashSet<>();
        for (Investigation inv : owned)
            for (InvestigationElement e : inv.elements().values()) {
                UUID d = BoardRules.documentId(e), c = BoardRules.characterId(e);
                if (d != null) docIds.add(d);
                if (c != null) charIds.add(c);
            }
        List<ArchiveFolder> folders = new ArrayList<>();
        for (ArchiveFolder f : s.folders().all())
            if (player.equals(f.owner)) {
                folders.add(f);
                for (FolderEntry e : f.entries) (e.kind() == FolderEntry.Kind.CHARACTER ? charIds : docIds).add(e.ref());
            }
        for (DocumentStorage.Entry e : s.documents().entries()) if (player.equals(e.owner())) docIds.add(e.id());
        for (CharacterSheet c : s.characters().all()) if (player.equals(c.owner)) charIds.add(c.id);

        CompoundTag t = new CompoundTag();
        t.putInt("format", FORMAT);
        t.putUUID("player", player);
        t.putLong("created", now);
        ListTag inv = new ListTag(), q = new ListTag(), docs = new ListTag(), chars = new ListTag(), fl = new ListTag();
        ListTag names = new ListTag();
        for (Investigation i : owned) {
            inv.add(i.save());
            names.add(StringTag.valueOf(i.name()));
            for (Question x : s.questions().of(i.id())) q.add(x.save());
        }
        Set<String> images = new HashSet<>();
        for (UUID id : docIds) {
            Document d = s.documents().get(id);
            if (d == null) continue;
            docs.add(d.save());
            d.pages().forEach(p -> p.layers.forEach(l -> {
                if (!l.image.isEmpty()) images.add(l.image);
            }));
        }
        for (UUID id : charIds) {
            CharacterSheet c = s.characters().get(id);
            if (c != null) chars.add(c.save());
        }
        folders.forEach(f -> fl.add(f.save()));
        t.put("investigations", inv);
        t.put("questions", q);
        t.put("documents", docs);
        t.put("characters", chars);
        t.put("folders", fl);
        CompoundTag meta = new CompoundTag();
        meta.put("names", names);
        meta.putInt("investigations", inv.size());
        meta.putInt("documents", docs.size());
        meta.putInt("characters", chars.size());
        meta.putInt("folders", fl.size());
        meta.putInt("questions", q.size());
        meta.putInt("images", images.size());
        t.put("meta", meta);
        return t;
    }

    // ------------------------------------------------------------------ gravação

    public static Path playerDir(Path root, UUID player) {
        return root.resolve(player.toString());
    }

    /**
     * Grava o backup do dia com segurança: arquivo temporário, releitura para validar, troca atômica. Só depois
     * aplica a retenção. Em qualquer falha os backups existentes ficam intactos.
     */
    public static boolean write(Path root, UUID player, LocalDate day, CompoundTag snapshot) {
        Path dir = playerDir(root, player).resolve(day.toString());
        Path tmp = dir.resolve(FILE + ".tmp"), file = dir.resolve(FILE);
        try {
            Files.createDirectories(dir);
            NbtIo.writeCompressed(snapshot, tmp.toFile());
            CompoundTag check = NbtIo.readCompressed(tmp.toFile());
            if (!valid(check, player) || !check.equals(snapshot)) throw new IOException("validação do backup falhou");
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException e) {
            CloseLook.LOGGER.error("Close Look: backup de {} ({}) falhou; os backups anteriores foram mantidos", player, day, e);
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
                // o temporário será substituído na próxima tentativa
            }
            return false;
        }
        prune(root, player);
        return true;
    }

    private static boolean valid(CompoundTag t, UUID player) {
        return t != null && t.getInt("format") == FORMAT && t.hasUUID("player") && t.getUUID("player").equals(player);
    }

    /** Dias com backup válido, do mais recente para o mais antigo. */
    public static List<LocalDate> days(Path root, UUID player) {
        List<LocalDate> out = new ArrayList<>();
        Path dir = playerDir(root, player);
        if (!Files.isDirectory(dir)) return out;
        try (Stream<Path> s = Files.list(dir)) {
            s.forEach(p -> {
                try {
                    LocalDate d = LocalDate.parse(p.getFileName().toString());
                    if (Files.isRegularFile(p.resolve(FILE))) out.add(d);
                } catch (DateTimeParseException ignored) {
                    // pasta que não é de backup
                }
            });
        } catch (IOException e) {
            CloseLook.LOGGER.warn("Close Look: não foi possível listar os backups de {}", player, e);
        }
        out.sort(Comparator.reverseOrder());
        return out;
    }

    /** Mantém só os {@link #KEEP} backups válidos mais recentes do jogador. */
    public static void prune(Path root, UUID player) {
        List<LocalDate> days = days(root, player);
        int keep = Math.max(KEEP, br.com.closelook.config.CloseLookConfig.backupsPerPlayer());
        for (int i = keep; i < days.size(); i++) deleteTree(playerDir(root, player).resolve(days.get(i).toString()));
    }

    private static void deleteTree(Path dir) {
        try (Stream<Path> s = Files.walk(dir)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    CloseLook.LOGGER.warn("Close Look: não foi possível apagar {}", p, e);
                }
            });
        } catch (IOException e) {
            CloseLook.LOGGER.warn("Close Look: não foi possível apagar o backup antigo {}", dir, e);
        }
    }

    /** Lê um backup (somente leitura); null se não existir, não for do jogador ou estiver fora da retenção. */
    @Nullable
    public static CompoundTag read(Path root, UUID player, LocalDate day) {
        if (!days(root, player).contains(day)) return null;
        try {
            CompoundTag t = NbtIo.readCompressed(playerDir(root, player).resolve(day.toString()).resolve(FILE).toFile());
            return valid(t, player) ? t : null;
        } catch (IOException | RuntimeException e) {
            CloseLook.LOGGER.error("Close Look: backup {} de {} ilegível", day, player, e);
            return null;
        }
    }

    // ------------------------------------------------------------------ restauração

    public record RestoreResult(List<UUID> investigations, List<Document> documents, List<CharacterSheet> characters,
                                List<ArchiveFolder> folders, int skipped) {
        public int total() {
            return investigations.size() + documents.size() + characters.size() + folders.size();
        }
    }

    /**
     * Restaura dados do jogador a partir do snapshot (que não é alterado). Com {@code only}, apenas essa
     * investigação e os documentos/fichas dela que pertencem ao jogador. Nunca altera registros que hoje
     * pertencem a outro jogador (investigação transferida, documento de um participante): esses são ignorados.
     */
    public static RestoreResult restore(Stores s, CompoundTag snap, UUID player, @Nullable UUID only) {
        List<UUID> invs = new ArrayList<>();
        List<Document> docs = new ArrayList<>();
        List<CharacterSheet> chars = new ArrayList<>();
        List<ArchiveFolder> folders = new ArrayList<>();
        int skipped = 0;
        if (!valid(snap, player)) return new RestoreResult(invs, docs, chars, folders, 0);
        Set<UUID> refDocs = new HashSet<>(), refChars = new HashSet<>();
        ListTag il = snap.getList("investigations", Tag.TAG_COMPOUND);
        for (int i = 0; i < il.size(); i++) {
            Investigation inv = Investigation.load(il.getCompound(i));
            if (only != null && !only.equals(inv.id())) continue;
            Investigation current = s.investigations().get(inv.id());
            if (!player.equals(inv.owner()) || (current != null && !current.isOwner(player))) {
                skipped++;
                continue;
            }
            s.investigations().put(inv);
            invs.add(inv.id());
            for (Question q : s.questions().of(inv.id())) s.questions().remove(q.id);
            for (InvestigationElement e : inv.elements().values()) {
                UUID d = BoardRules.documentId(e), c = BoardRules.characterId(e);
                if (d != null) refDocs.add(d);
                if (c != null) refChars.add(c);
            }
        }
        ListTag ql = snap.getList("questions", Tag.TAG_COMPOUND);
        for (int i = 0; i < ql.size(); i++) {
            Question q = Question.load(ql.getCompound(i));
            if (invs.contains(q.investigationId)) s.questions().put(q);
        }
        ListTag dl = snap.getList("documents", Tag.TAG_COMPOUND);
        for (int i = 0; i < dl.size(); i++) {
            Document d = Document.load(dl.getCompound(i));
            if (only != null && !refDocs.contains(d.id())) continue;
            Document current = s.documents().get(d.id());
            if (!d.isOwner(player) || (current != null && !current.isOwner(player))) {
                skipped++;
                continue;
            }
            s.documents().put(d);
            docs.add(d);
        }
        ListTag cl = snap.getList("characters", Tag.TAG_COMPOUND);
        for (int i = 0; i < cl.size(); i++) {
            CharacterSheet c = CharacterSheet.load(cl.getCompound(i));
            if (only != null && !refChars.contains(c.id)) continue;
            CharacterSheet current = s.characters().get(c.id);
            if (!player.equals(c.owner) || (current != null && !player.equals(current.owner))) {
                skipped++;
                continue;
            }
            s.characters().put(c);
            chars.add(c);
        }
        if (only == null) {
            ListTag fl = snap.getList("folders", Tag.TAG_COMPOUND);
            for (int i = 0; i < fl.size(); i++) {
                ArchiveFolder f = ArchiveFolder.load(fl.getCompound(i));
                ArchiveFolder current = s.folders().get(f.id);
                if (!player.equals(f.owner) || (current != null && !player.equals(current.owner))) {
                    skipped++;
                    continue;
                }
                s.folders().put(f);
                folders.add(f);
            }
        }
        s.investigations().setDirty();
        return new RestoreResult(invs, docs, chars, folders, skipped);
    }
}
