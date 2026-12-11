package br.com.closelook.core;

import br.com.closelook.CloseLook;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;

/**
 * Gravação segura dos dados do mod: o arquivo novo é escrito ao lado e trocado de uma vez (uma queda no meio da
 * gravação não deixa o arquivo pela metade) e a versão anterior fica como {@code .bak}. Ao iniciar, um arquivo
 * ilegível é recuperado do {@code .bak} antes de o jogo carregá-lo — sem isso o Minecraft criaria dados vazios
 * e os gravaria por cima.
 */
public final class SafeData {
    public static final List<String> NAMES = List.of(InvestigationStorage.DATA_NAME, EvidenceRegistry.DATA_NAME,
            br.com.closelook.admin.AdminStorage.DATA_NAME, br.com.closelook.document.DocumentStorage.DATA_NAME,
            br.com.closelook.character.CharacterStorage.DATA_NAME, br.com.closelook.archive.FolderStorage.DATA_NAME,
            br.com.closelook.question.QuestionStorage.DATA_NAME, br.com.closelook.lore.LoreStorage.DATA_NAME);

    private SafeData() {
    }

    /** Substitui {@link SavedData#save(File)}: escrita atômica com cópia da versão anterior. */
    public static void write(SavedData data, File file) {
        if (!data.isDirty()) return;
        CompoundTag tag = new CompoundTag();
        tag.put("data", data.save(new CompoundTag()));
        NbtUtils.addCurrentDataVersion(tag);
        Path target = file.toPath();
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            Files.createDirectories(target.getParent());
            NbtIo.writeCompressed(tag, tmp.toFile());
            if (Files.exists(target)) Files.copy(target, target.resolveSibling(target.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            data.setDirty(false);
        } catch (IOException e) {
            // Continua sujo: tenta de novo no próximo salvamento; o arquivo anterior fica intacto.
            CloseLook.LOGGER.error("Close Look: não foi possível gravar {}", target, e);
        }
    }

    private static boolean readable(Path p) {
        try {
            return Files.isRegularFile(p) && NbtIo.readCompressed(p.toFile()).contains("data");
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** Antes de carregar o mundo: arquivo corrompido volta da cópia anterior (o corrompido é guardado à parte). */
    public static void recover(MinecraftServer server) {
        Path dir = server.getWorldPath(LevelResource.ROOT).resolve("data");
        for (String name : NAMES) {
            Path file = dir.resolve(name + ".dat"), bak = dir.resolve(name + ".dat.bak");
            if (!Files.exists(file) || readable(file)) continue;
            if (!readable(bak)) {
                CloseLook.LOGGER.error("Close Look: {} está ilegível e não há cópia anterior válida", file);
                continue;
            }
            try {
                Files.move(file, dir.resolve(name + ".dat.corrupt-" + System.currentTimeMillis()), StandardCopyOption.REPLACE_EXISTING);
                Files.copy(bak, file, StandardCopyOption.REPLACE_EXISTING);
                CloseLook.LOGGER.warn("Close Look: {} estava corrompido; restaurado da cópia anterior", file);
            } catch (IOException e) {
                CloseLook.LOGGER.error("Close Look: falha ao recuperar {}", file, e);
            }
        }
    }
}
