package br.com.closelook.network.packets;

import br.com.closelook.board.BoardResult;
import br.com.closelook.core.BoardManager;
import br.com.closelook.core.DocumentAccess;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.core.InvestigationAccess;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.InvestigationSync;
import br.com.closelook.core.SharingManager;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.network.AccessContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Operação no quadro. Os argumentos chegam em NBT (tamanho limitado) e são todos revalidados pelo
 * {@link BoardManager}. Itens são lidos do inventário do próprio jogador no servidor, pelo slot.
 * Use os construtores estáticos para montar a operação no cliente.
 */
public record C2SBoardOp(UUID investigationId, Op op, CompoundTag args, AccessContext context) {
    private static final long MAX_ARGS_BYTES = 16 * 1024;

    public enum Op {
        ADD_NOTE, ADD_ITEM, MOVE, TRANSFORM, EDIT, REMOVE,
        ADD_RELATION, EDIT_RELATION, REMOVE_RELATION,
        CREATE_GROUP, EDIT_GROUP, REMOVE_GROUP, SET_GROUP,
        ADD_DOCUMENT, SET_DISPLAY, ADD_CHARACTER
    }

    // ------------------------------------------------------------ construtores (cliente)

    private static C2SBoardOp of(UUID inv, Op op, AccessContext ctx, CompoundTag t) {
        return new C2SBoardOp(inv, op, t, ctx);
    }

    public static C2SBoardOp addNote(UUID inv, AccessContext ctx, float x, float y, String title, String text, int color, UUID linked) {
        CompoundTag t = new CompoundTag();
        t.putFloat("x", x);
        t.putFloat("y", y);
        t.putString("title", title);
        t.putString("text", text);
        t.putInt("color", color);
        if (linked != null) t.putUUID("linked", linked);
        return of(inv, Op.ADD_NOTE, ctx, t);
    }

    public static C2SBoardOp addItem(UUID inv, AccessContext ctx, float x, float y, int slot) {
        CompoundTag t = new CompoundTag();
        t.putFloat("x", x);
        t.putFloat("y", y);
        t.putInt("slot", slot);
        return of(inv, Op.ADD_ITEM, ctx, t);
    }

    /** Anexa ao quadro o documento que está no slot informado do inventário. */
    public static C2SBoardOp addDocument(UUID inv, AccessContext ctx, float x, float y, int slot) {
        CompoundTag t = new CompoundTag();
        t.putFloat("x", x);
        t.putFloat("y", y);
        t.putInt("slot", slot);
        return of(inv, Op.ADD_DOCUMENT, ctx, t);
    }

    public static C2SBoardOp addCharacter(UUID inv, AccessContext ctx, float x, float y, int slot) {
        CompoundTag t = new CompoundTag();
        t.putFloat("x", x);
        t.putFloat("y", y);
        t.putInt("slot", slot);
        return of(inv, Op.ADD_CHARACTER, ctx, t);
    }

    public static C2SBoardOp setDisplay(UUID inv, AccessContext ctx, UUID id, InvestigationElement.DisplayMode mode) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putString("mode", mode.name());
        return of(inv, Op.SET_DISPLAY, ctx, t);
    }

    public static C2SBoardOp move(UUID inv, AccessContext ctx, UUID id, float x, float y) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putFloat("x", x);
        t.putFloat("y", y);
        return of(inv, Op.MOVE, ctx, t);
    }

    public static C2SBoardOp transform(UUID inv, AccessContext ctx, UUID id, float w, float h, float rot, float scale) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putFloat("w", w);
        t.putFloat("h", h);
        t.putFloat("rot", rot);
        t.putFloat("scale", scale);
        return of(inv, Op.TRANSFORM, ctx, t);
    }

    public static C2SBoardOp edit(UUID inv, AccessContext ctx, UUID id, int version, String title, String text, int color, String category) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putInt("ver", version);
        t.putString("title", title);
        t.putString("text", text);
        t.putInt("color", color);
        t.putString("cat", category);
        return of(inv, Op.EDIT, ctx, t);
    }

    public static C2SBoardOp remove(UUID inv, AccessContext ctx, UUID id) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        return of(inv, Op.REMOVE, ctx, t);
    }

    public static C2SBoardOp addRelation(UUID inv, AccessContext ctx, UUID from, UUID to, int color, String type, String label, String desc) {
        CompoundTag t = relationArgs(color, type, label, desc);
        t.putUUID("from", from);
        t.putUUID("to", to);
        return of(inv, Op.ADD_RELATION, ctx, t);
    }

    public static C2SBoardOp editRelation(UUID inv, AccessContext ctx, UUID id, int color, String type, String label, String desc) {
        CompoundTag t = relationArgs(color, type, label, desc);
        t.putUUID("id", id);
        return of(inv, Op.EDIT_RELATION, ctx, t);
    }

    private static CompoundTag relationArgs(int color, String type, String label, String desc) {
        CompoundTag t = new CompoundTag();
        t.putInt("color", color);
        t.putString("type", type);
        t.putString("label", label);
        t.putString("desc", desc);
        return t;
    }

    public static C2SBoardOp removeRelation(UUID inv, AccessContext ctx, UUID id) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        return of(inv, Op.REMOVE_RELATION, ctx, t);
    }

    public static C2SBoardOp createGroup(UUID inv, AccessContext ctx, String name, int color, UUID firstElement) {
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        t.putInt("color", color);
        if (firstElement != null) t.putUUID("element", firstElement);
        return of(inv, Op.CREATE_GROUP, ctx, t);
    }

    public static C2SBoardOp editGroup(UUID inv, AccessContext ctx, UUID id, String name, int color) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putString("name", name);
        t.putInt("color", color);
        return of(inv, Op.EDIT_GROUP, ctx, t);
    }

    public static C2SBoardOp removeGroup(UUID inv, AccessContext ctx, UUID id) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        return of(inv, Op.REMOVE_GROUP, ctx, t);
    }

    public static C2SBoardOp setGroup(UUID inv, AccessContext ctx, UUID element, UUID group) {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", element);
        if (group != null) t.putUUID("group", group);
        return of(inv, Op.SET_GROUP, ctx, t);
    }

    // ------------------------------------------------------------ rede

    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(investigationId);
        buf.writeEnum(op);
        buf.writeNbt(args);
        context.write(buf);
    }

    public static C2SBoardOp decode(FriendlyByteBuf buf) {
        UUID id = buf.readUUID();
        Op op = buf.readEnum(Op.class);
        CompoundTag t = buf.readNbt(new NbtAccounter(MAX_ARGS_BYTES));
        return new C2SBoardOp(id, op, t == null ? new CompoundTag() : t, AccessContext.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) process(player);
        ctx.get().setPacketHandled(true);
    }

    private static UUID uuid(CompoundTag t, String key) {
        return t.hasUUID(key) ? t.getUUID(key) : null;
    }

    private void process(ServerPlayer player) {
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        Investigation inv = storage.get(investigationId);
        SharingManager.Actor actor = SharingManager.Actor.of(storage, player);
        int max = BoardManager.maxElements();
        CompoundTag t = args;
        BoardResult result = switch (op) {
            case ADD_NOTE -> BoardManager.addNote(storage, max, inv, actor, t.getFloat("x"), t.getFloat("y"),
                    t.getString("title"), t.getString("text"), t.getInt("color"), uuid(t, "linked"));
            case ADD_ITEM -> {
                int slot = t.getInt("slot");
                ItemStack stack = slot >= 0 && slot < player.getInventory().getContainerSize()
                        ? player.getInventory().getItem(slot) : ItemStack.EMPTY;
                // Fotografias e livros de outros mods entram como documento (imagem/texto real), não como item.
                if (br.com.closelook.compat.CompatRegistry.isExternal(stack)) {
                    br.com.closelook.core.ExternalService.handle(player, investigationId, context, t.getFloat("x"), t.getFloat("y"),
                            slot, br.com.closelook.core.ExternalService.Action.ATTACH);
                    yield null;
                }
                yield BoardManager.addItem(storage, max, inv, actor, t.getFloat("x"), t.getFloat("y"), stack);
            }
            case MOVE -> BoardManager.move(storage, inv, actor, uuid(t, "id"), t.getFloat("x"), t.getFloat("y"));
            case TRANSFORM -> BoardManager.transform(storage, inv, actor, uuid(t, "id"), t.getFloat("w"), t.getFloat("h"),
                    t.getFloat("rot"), t.getFloat("scale"));
            case EDIT -> BoardManager.edit(storage, inv, actor, uuid(t, "id"), t.getInt("ver"), t.getString("title"),
                    t.getString("text"), t.getInt("color"), t.getString("cat"));
            case REMOVE -> BoardManager.remove(storage, inv, actor, uuid(t, "id"));
            case ADD_RELATION -> BoardManager.addRelation(storage, max, inv, actor, uuid(t, "from"), uuid(t, "to"),
                    t.getInt("color"), t.getString("type"), t.getString("label"), t.getString("desc"));
            case EDIT_RELATION -> BoardManager.editRelation(storage, inv, actor, uuid(t, "id"), t.getInt("color"),
                    t.getString("type"), t.getString("label"), t.getString("desc"));
            case REMOVE_RELATION -> BoardManager.removeRelation(storage, inv, actor, uuid(t, "id"));
            case CREATE_GROUP -> BoardManager.createGroup(storage, inv, actor, t.getString("name"), t.getInt("color"),
                    uuid(t, "element"));
            case EDIT_GROUP -> BoardManager.editGroup(storage, inv, actor, uuid(t, "id"), t.getString("name"), t.getInt("color"));
            case REMOVE_GROUP -> BoardManager.removeGroup(storage, inv, actor, uuid(t, "id"));
            case SET_GROUP -> BoardManager.setGroup(storage, inv, actor, uuid(t, "id"), uuid(t, "group"));
            case ADD_DOCUMENT -> {
                // Só o documento que está de fato no inventário de quem pede pode ser anexado.
                ItemStack stack = DocumentAccess.stackAt(player, t.getInt("slot"));
                Document doc = DocumentItem.isDocument(stack)
                        ? DocumentStorage.get(player.server).get(DocumentItem.documentId(stack)) : null;
                yield BoardManager.addDocument(storage, max, inv, actor, t.getFloat("x"), t.getFloat("y"), doc);
            }
            case ADD_CHARACTER -> {
                // Só a ficha que está no inventário de quem pede pode ser anexada.
                ItemStack stack = DocumentAccess.stackAt(player, t.getInt("slot"));
                var sheet = br.com.closelook.character.CharacterStorage.get(player.server)
                        .get(br.com.closelook.item.CharacterSheetItem.sheetId(stack));
                yield BoardManager.addCharacter(storage, max, inv, actor, t.getFloat("x"), t.getFloat("y"), sheet);
            }
            case SET_DISPLAY -> {
                InvestigationElement.DisplayMode mode;
                try {
                    mode = InvestigationElement.DisplayMode.valueOf(t.getString("mode"));
                } catch (IllegalArgumentException e) {
                    mode = null;
                }
                yield BoardManager.setDisplayMode(storage, inv, actor, uuid(t, "id"), mode);
            }
        };
        if (result == null) return; // tratado pelo serviço de itens externos
        if (result.status().ok()) {
            InvestigationSync.boardChanged(player.server, inv.id(), result.delta(), player.getUUID());
            return;
        }
        player.displayClientMessage(Component.translatable(result.status().translationKey()), true);
        // Desfaz no cliente qualquer alteração local (ex.: arrasto) reenviando o estado autoritativo.
        if (inv != null)
            InvestigationAccess.sendBoard(player, inv.id(), InvestigationAccess.effectiveContext(player, context), true);
    }
}
