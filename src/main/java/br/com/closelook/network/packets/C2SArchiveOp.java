package br.com.closelook.network.packets;

import br.com.closelook.core.ArchiveService;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Operações no Bloco de Arquivo (abrir, criar pasta, guardar pasta do inventário, retirar pasta). */
public record C2SArchiveOp(BlockPos pos, Op op, CompoundTag args) {
    public enum Op {OPEN, CLOSE, CREATE_FOLDER, INSERT_FOLDER, TAKE_FOLDER}

    public static C2SArchiveOp of(BlockPos pos, Op op) {
        return new C2SArchiveOp(pos, op, new CompoundTag());
    }

    public static C2SArchiveOp create(BlockPos pos, String name) {
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        return new C2SArchiveOp(pos, Op.CREATE_FOLDER, t);
    }

    public static C2SArchiveOp insert(BlockPos pos, int slot) {
        CompoundTag t = new CompoundTag();
        t.putInt("slot", slot);
        return new C2SArchiveOp(pos, Op.INSERT_FOLDER, t);
    }

    public static C2SArchiveOp take(BlockPos pos, UUID folder) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", folder);
        return new C2SArchiveOp(pos, Op.TAKE_FOLDER, t);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeEnum(op);
        buf.writeNbt(args);
    }

    public static C2SArchiveOp decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        Op op = buf.readEnum(Op.class);
        CompoundTag t = buf.readNbt(new NbtAccounter(4096));
        return new C2SArchiveOp(pos, op, t == null ? new CompoundTag() : t);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null) {
            switch (op) {
                case OPEN -> ArchiveService.openArchive(p, pos);
                case CLOSE -> ArchiveService.untrack(p.getUUID());
                case CREATE_FOLDER -> ArchiveService.createFolder(p, pos, args.getString("name"));
                case INSERT_FOLDER -> ArchiveService.insertSlot(p, pos, args.getInt("slot"));
                case TAKE_FOLDER -> {
                    if (args.hasUUID("id")) ArchiveService.takeFolder(p, pos, args.getUUID("id"));
                }
            }
        }
        ctx.get().setPacketHandled(true);
    }
}
