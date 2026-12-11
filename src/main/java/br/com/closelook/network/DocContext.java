package br.com.closelook.network;

import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/**
 * Por onde o jogador acessa um documento: pelo item em um slot do próprio inventário ou por um
 * elemento do quadro de uma investigação. O servidor revalida tudo a cada pedido.
 */
public record DocContext(Kind kind, int slot, UUID investigationId, UUID elementId, AccessContext access) {
    public enum Kind {ITEM, BOARD, FOLDER, WORLD, ADMIN, LETTER, TYPEWRITER}

    public static DocContext item(int slot) {
        return new DocContext(Kind.ITEM, slot, null, null, AccessContext.RECORDER);
    }

    public static DocContext board(UUID investigationId, UUID elementId, AccessContext access) {
        return new DocContext(Kind.BOARD, -1, investigationId, elementId, access);
    }

    /** Dentro de uma pasta de arquivo: {@code investigationId} é a pasta e {@code elementId} o registro guardado. */
    public static DocContext folder(UUID folderId, UUID refId) {
        return new DocContext(Kind.FOLDER, -1, folderId, refId, AccessContext.RECORDER);
    }

    /** Papel físico no mundo: {@code investigationId} é a entidade (parede ou pilha) e {@code elementId} o documento. */
    public static DocContext world(UUID entityId, UUID documentId) {
        return new DocContext(Kind.WORLD, -1, entityId, documentId, AccessContext.RECORDER);
    }

    /** Papel ou foto dentro da carta que está no slot {@code slot} do inventário. */
    public static DocContext letter(int slot) {
        return new DocContext(Kind.LETTER, slot, null, null, AccessContext.RECORDER);
    }

    /** Folha na máquina de escrever em {@code pos} ({@code investigationId} carrega a posição). */
    public static DocContext typewriter(net.minecraft.core.BlockPos pos, UUID documentId) {
        return new DocContext(Kind.TYPEWRITER, -1, new UUID(pos.asLong(), 0L), documentId, AccessContext.RECORDER);
    }

    public net.minecraft.core.BlockPos typewriterPos() {
        return net.minecraft.core.BlockPos.of(investigationId.getMostSignificantBits());
    }

    /** Aberto pelo painel da DM: só a administração resolve este contexto. */
    public static DocContext admin(UUID documentId) {
        return new DocContext(Kind.ADMIN, -1, documentId, documentId, AccessContext.RECORDER);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeEnum(kind);
        if (kind == Kind.ITEM || kind == Kind.LETTER) buf.writeVarInt(slot);
        else if (kind == Kind.FOLDER || kind == Kind.WORLD || kind == Kind.ADMIN || kind == Kind.TYPEWRITER) {
            buf.writeUUID(investigationId);
            buf.writeUUID(elementId);
        } else {
            buf.writeUUID(investigationId);
            buf.writeUUID(elementId);
            access.write(buf);
        }
    }

    public static DocContext read(FriendlyByteBuf buf) {
        Kind k = buf.readEnum(Kind.class);
        if (k == Kind.ITEM) return item(buf.readVarInt());
        if (k == Kind.LETTER) return letter(buf.readVarInt());
        if (k == Kind.TYPEWRITER) {
            UUID p = buf.readUUID();
            return new DocContext(Kind.TYPEWRITER, -1, p, buf.readUUID(), AccessContext.RECORDER);
        }
        if (k == Kind.FOLDER) return folder(buf.readUUID(), buf.readUUID());
        if (k == Kind.WORLD) return world(buf.readUUID(), buf.readUUID());
        if (k == Kind.ADMIN) {
            buf.readUUID();
            return admin(buf.readUUID());
        }
        return board(buf.readUUID(), buf.readUUID(), AccessContext.read(buf));
    }
}
