package br.com.closelook.network.packets;

import br.com.closelook.archive.FolderRole;
import br.com.closelook.core.ArchiveService;
import br.com.closelook.network.FolderContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Operações numa pasta de arquivo. O servidor resolve a pasta pelo contexto e revalida o acesso. */
public record C2SFolderOp(FolderContext context, Op op, CompoundTag args) {
    public enum Op {OPEN, CLOSE, CREATE, RENAME, STORE, TAKE, MOVE, TRANSFER, SHARE, UNSHARE, BOOK, STORE_AT}

    public static C2SFolderOp of(FolderContext ctx, Op op) {
        return new C2SFolderOp(ctx, op, new CompoundTag());
    }

    public static C2SFolderOp named(FolderContext ctx, Op op, String name) {
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        return new C2SFolderOp(ctx, op, t);
    }

    public static C2SFolderOp slot(FolderContext ctx, int slot) {
        CompoundTag t = new CompoundTag();
        t.putInt("slot", slot);
        return new C2SFolderOp(ctx, Op.STORE, t);
    }

    /** Pede o conteúdo de uma entrada para a leitura como livro. */
    public static C2SFolderOp book(FolderContext ctx, UUID entry) {
        CompoundTag t = new CompoundTag();
        t.putUUID("entry", entry);
        return new C2SFolderOp(ctx, Op.BOOK, t);
    }

    /** Guarda o item do slot na posição {@code at} da pasta. */
    public static C2SFolderOp storeAt(FolderContext ctx, int slot, int at) {
        CompoundTag t = new CompoundTag();
        t.putInt("slot", slot);
        t.putInt("at", at);
        return new C2SFolderOp(ctx, Op.STORE_AT, t);
    }

    public static C2SFolderOp entry(FolderContext ctx, Op op, UUID entry, int delta, UUID target) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", entry);
        t.putInt("delta", delta);
        if (target != null) t.putUUID("target", target);
        return new C2SFolderOp(ctx, op, t);
    }

    public static C2SFolderOp share(FolderContext ctx, String player, FolderRole role) {
        CompoundTag t = new CompoundTag();
        t.putString("name", player);
        t.putString("role", role.name());
        return new C2SFolderOp(ctx, Op.SHARE, t);
    }

    public static C2SFolderOp unshare(FolderContext ctx, UUID player) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", player);
        return new C2SFolderOp(ctx, Op.UNSHARE, t);
    }

    public void encode(FriendlyByteBuf buf) {
        context.write(buf);
        buf.writeEnum(op);
        buf.writeNbt(args);
    }

    public static C2SFolderOp decode(FriendlyByteBuf buf) {
        FolderContext c = FolderContext.read(buf);
        Op op = buf.readEnum(Op.class);
        CompoundTag t = buf.readNbt(new NbtAccounter(4096));
        return new C2SFolderOp(c, op, t == null ? new CompoundTag() : t);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null) process(p);
        ctx.get().setPacketHandled(true);
    }

    private void process(ServerPlayer p) {
        UUID id = args.hasUUID("id") ? args.getUUID("id") : null;
        switch (op) {
            case OPEN -> ArchiveService.openFolder(p, context);
            case CLOSE -> ArchiveService.untrackFolder(p.getUUID());
            case CREATE -> ArchiveService.createFromItem(p, context.slot(), args.getString("name"));
            case RENAME -> ArchiveService.rename(p, context, args.getString("name"));
            case STORE -> ArchiveService.store(p, context, args.getInt("slot"));
            case STORE_AT -> ArchiveService.store(p, context, args.getInt("slot"), Math.max(0, args.getInt("at")));
            case BOOK -> {
                if (args.hasUUID("entry")) ArchiveService.bookEntry(p, context, args.getUUID("entry"));
            }
            case TAKE -> {
                if (id != null) ArchiveService.take(p, context, id);
            }
            case MOVE -> {
                if (id != null) ArchiveService.move(p, context, id, args.getInt("delta"));
            }
            case TRANSFER -> {
                if (id != null && args.hasUUID("target")) ArchiveService.transfer(p, context, id, args.getUUID("target"));
            }
            case SHARE -> ArchiveService.share(p, context, args.getString("name"), FolderRole.byName(args.getString("role")));
            case UNSHARE -> {
                if (id != null) ArchiveService.unshare(p, context, id);
            }
        }
    }
}
