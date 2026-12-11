package br.com.closelook.network.packets;

import br.com.closelook.character.CharAccess;
import br.com.closelook.character.CharResult;
import br.com.closelook.character.CharacterStorage;
import br.com.closelook.core.CharacterAccess;
import br.com.closelook.core.CharacterManager;
import br.com.closelook.core.CharacterService;
import br.com.closelook.core.DocumentAccess;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.SharingManager;
import br.com.closelook.document.DocAccess;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.dto.CharacterView;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * Operações sobre uma ficha. {@code target} indica outra ficha (relação) ou um documento (vínculo)
 * pelo contexto por onde quem pede tem acesso a ele: não basta conhecer o UUID.
 */
public record C2SCharacterOp(DocContext context, Op op, CompoundTag args, @Nullable DocContext target) {
    private static final long MAX_ARGS_BYTES = 16_384;

    public enum Op {OPEN, PREVIEW, CLOSE, SAVE, ADD_RELATION, REMOVE_RELATION, LINK_DOCUMENT, UNLINK_DOCUMENT, PHOTO_FROM_DOCUMENT}

    public static C2SCharacterOp simple(DocContext ctx, Op op) {
        return new C2SCharacterOp(ctx, op, new CompoundTag(), null);
    }

    public static C2SCharacterOp save(DocContext ctx, int revision, CompoundTag fields) {
        CompoundTag t = new CompoundTag();
        t.putInt("rev", revision);
        t.put("fields", fields);
        return new C2SCharacterOp(ctx, Op.SAVE, t, null);
    }

    public static C2SCharacterOp addRelation(DocContext ctx, DocContext target, String label) {
        CompoundTag t = new CompoundTag();
        t.putString("label", label);
        return new C2SCharacterOp(ctx, Op.ADD_RELATION, t, target);
    }

    public static C2SCharacterOp linkDocument(DocContext ctx, DocContext document) {
        return new C2SCharacterOp(ctx, Op.LINK_DOCUMENT, new CompoundTag(), document);
    }

    public static C2SCharacterOp byId(DocContext ctx, Op op, java.util.UUID id) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        return new C2SCharacterOp(ctx, op, t, null);
    }

    public void encode(FriendlyByteBuf buf) {
        context.write(buf);
        buf.writeEnum(op);
        buf.writeNbt(args);
        buf.writeBoolean(target != null);
        if (target != null) target.write(buf);
    }

    public static C2SCharacterOp decode(FriendlyByteBuf buf) {
        DocContext c = DocContext.read(buf);
        Op op = buf.readEnum(Op.class);
        CompoundTag t = buf.readNbt(new NbtAccounter(MAX_ARGS_BYTES));
        DocContext target = buf.readBoolean() ? DocContext.read(buf) : null;
        return new C2SCharacterOp(c, op, t == null ? new CompoundTag() : t, target);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) process(player);
        ctx.get().setPacketHandled(true);
    }

    private void process(ServerPlayer player) {
        switch (op) {
            case OPEN -> {
                CharacterService.open(player, context, CharacterView.Mode.OPEN);
                return;
            }
            case PREVIEW -> {
                CharacterService.open(player, context, CharacterView.Mode.PREVIEW);
                return;
            }
            case CLOSE -> {
                CharacterService.untrack(player.getUUID());
                return;
            }
            default -> {
            }
        }
        CharacterStorage chars = CharacterStorage.get(player.server);
        DocumentStorage docs = DocumentStorage.get(player.server);
        SharingManager.Actor actor = SharingManager.Actor.of(InvestigationStorage.get(player.server), player);
        CharAccess acc = CharacterAccess.resolve(player, context);
        CharResult r = switch (op) {
            case SAVE -> CharacterManager.update(chars, docs, acc, actor, args.getInt("rev"), args.getCompound("fields"));
            case ADD_RELATION -> {
                CharAccess t = CharacterAccess.resolve(player, target);
                yield CharacterManager.addRelation(chars, acc, t.read() ? t.sheet() : null, args.getString("label"));
            }
            case REMOVE_RELATION -> CharacterManager.removeRelation(chars, acc, args.getUUID("id"));
            case LINK_DOCUMENT -> {
                DocAccess d = DocumentAccess.resolve(player, target);
                yield CharacterManager.linkDocument(chars, acc, d.read() ? d.document() : null);
            }
            case UNLINK_DOCUMENT -> CharacterManager.unlinkDocument(chars, acc, args.getUUID("id"));
            case PHOTO_FROM_DOCUMENT -> CharacterManager.photoFromDocument(chars, acc,
                    args.hasUUID("id") ? docs.get(args.getUUID("id")) : null);
            default -> throw new IllegalStateException();
        };
        CharacterService.reply(player, context, r);
    }
}
