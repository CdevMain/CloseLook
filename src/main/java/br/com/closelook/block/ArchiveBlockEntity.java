package br.com.closelook.block;

import br.com.closelook.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Gavetas do Arquivo: guarda só os UUIDs das pastas que estão dentro dele. O conteúdo das pastas
 * fica no {@code FolderStorage}; quebrar o bloco devolve as pastas como itens.
 */
public class ArchiveBlockEntity extends BlockEntity {
    private final List<UUID> folders = new ArrayList<>();

    public ArchiveBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ARCHIVE.get(), pos, state);
    }

    public List<UUID> folders() {
        return Collections.unmodifiableList(folders);
    }

    public boolean contains(UUID folder) {
        return folders.contains(folder);
    }

    public void add(UUID folder) {
        if (!folders.contains(folder)) {
            folders.add(folder);
            setChanged();
        }
    }

    public boolean remove(UUID folder) {
        boolean r = folders.remove(folder);
        if (r) setChanged();
        return r;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ListTag l = new ListTag();
        folders.forEach(id -> l.add(NbtUtils.createUUID(id)));
        tag.put("folders", l);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        folders.clear();
        ListTag l = tag.getList("folders", Tag.TAG_INT_ARRAY);
        for (Tag t : l) folders.add(NbtUtils.loadUUID(t));
    }
}
