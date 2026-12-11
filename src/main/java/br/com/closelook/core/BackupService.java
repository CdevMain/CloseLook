package br.com.closelook.core;

import br.com.closelook.CloseLook;
import br.com.closelook.admin.AdminManager;
import br.com.closelook.admin.AdminStorage;
import br.com.closelook.archive.ArchiveFolder;
import br.com.closelook.backup.BackupManager;
import br.com.closelook.character.CharacterSheet;
import br.com.closelook.document.Document;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.S2CBackupList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

/**
 * Backups no ciclo do servidor: ao iniciar, cada jogador com dados ganha o backup do dia (gerado do estado
 * gravado no último encerramento). O dono consulta e restaura os seus; a administração restaura de qualquer um.
 */
public final class BackupService {
    private BackupService() {
    }

    public static Path root(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(CloseLook.MODID).resolve("backups");
    }

    /** Gera o backup do dia de cada jogador. Falha de um jogador não afeta os outros nem os dados principais. */
    public static void backupAll(MinecraftServer server) {
        if (!br.com.closelook.config.CloseLookConfig.automaticBackups()) {
            CloseLook.LOGGER.info("Close Look: backups automáticos desativados na configuração");
            return;
        }
        AdminManager.Stores s = AdminManager.Stores.of(server);
        Path root = root(server);
        LocalDate today = LocalDate.now();
        long now = System.currentTimeMillis();
        int ok = 0, failed = 0;
        for (UUID player : BackupManager.playersWithData(s)) {
            try {
                if (BackupManager.write(root, player, today, BackupManager.snapshot(s, player, now))) ok++;
                else failed++;
            } catch (RuntimeException e) {
                failed++;
                CloseLook.LOGGER.error("Close Look: snapshot de {} falhou; backups anteriores mantidos", player, e);
            }
        }
        CloseLook.LOGGER.info("Close Look: backups do dia {} gerados para {} jogador(es){}", today, ok, failed > 0 ? ", " + failed + " falha(s)" : "");
    }

    @Nullable
    public static LocalDate day(String s) {
        try {
            return LocalDate.parse(s);
        } catch (DateTimeParseException | NullPointerException e) {
            return null;
        }
    }

    /** Lista dos backups de {@code owner} (até dois) com data, investigações e dados incluídos. */
    public static CompoundTag listTag(MinecraftServer server, UUID owner) {
        CompoundTag out = new CompoundTag();
        out.putUUID("owner", owner);
        ListTag list = new ListTag();
        for (LocalDate d : BackupManager.days(root(server), owner)) {
            CompoundTag snap = BackupManager.read(root(server), owner, d);
            if (snap == null) continue;
            CompoundTag e = new CompoundTag();
            e.putString("day", d.toString());
            e.putLong("created", snap.getLong("created"));
            e.put("meta", snap.getCompound("meta").copy());
            ListTag invs = new ListTag();
            ListTag il = snap.getList("investigations", Tag.TAG_COMPOUND);
            for (int i = 0; i < il.size(); i++) {
                CompoundTag x = new CompoundTag();
                x.putUUID("id", il.getCompound(i).getUUID("id"));
                x.putString("name", il.getCompound(i).getString("name"));
                x.putInt("elements", il.getCompound(i).getList("elements", Tag.TAG_COMPOUND).size());
                x.putInt("members", il.getCompound(i).getList("members", Tag.TAG_COMPOUND).size());
                invs.add(x);
            }
            e.put("investigations", invs);
            list.add(e);
        }
        out.put("backups", list);
        return out;
    }

    public static void sendList(ServerPlayer player) {
        NetworkHandler.sendTo(player, new S2CBackupList(listTag(player.server, player.getUUID())));
    }

    /**
     * Restaura um backup de {@code owner}. Quem pede precisa ser o próprio dono ou administrador. Retorna o
     * resultado (null se o backup não existir).
     */
    @Nullable
    public static BackupManager.RestoreResult restore(ServerPlayer actor, UUID owner, LocalDate day, @Nullable UUID investigation) {
        boolean admin = br.com.closelook.admin.AdminPermissions.isAdmin(actor);
        if (!actor.getUUID().equals(owner) && !admin) {
            actor.displayClientMessage(Component.translatable("closelook.backup.denied"), true);
            return null;
        }
        MinecraftServer server = actor.server;
        CompoundTag snap = BackupManager.read(root(server), owner, day);
        if (snap == null) {
            actor.displayClientMessage(Component.translatable("closelook.backup.missing"), true);
            return null;
        }
        AdminManager.Stores s = AdminManager.Stores.of(server);
        BackupManager.RestoreResult r = BackupManager.restore(s, snap, owner, investigation);
        // Propaga: telas abertas, quadros e pastas voltam ao estado restaurado.
        for (UUID id : r.investigations()) InvestigationSync.changed(server, id);
        for (Document d : r.documents()) DocumentService.changed(server, d, actor.getUUID());
        for (CharacterSheet c : r.characters()) CharacterService.changed(server, c, actor.getUUID());
        for (ArchiveFolder f : r.folders()) ArchiveService.folderChanged(actor, f);
        AdminStorage.get(server).log(System.currentTimeMillis(), actor.getUUID(), actor.getGameProfile().getName(), "backup_restored",
                owner.toString(), day + (investigation == null ? "" : " " + investigation) + " · " + r.total() + " registro(s), " + r.skipped() + " ignorado(s)");
        actor.displayClientMessage(Component.translatable("closelook.backup.restored", day.toString(), r.total(), r.skipped()), false);
        return r;
    }

    public static List<LocalDate> days(MinecraftServer server, UUID owner) {
        return BackupManager.days(root(server), owner);
    }
}
