package br.com.closelook.network.packets;

import br.com.closelook.core.DocumentAccess;
import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.DocumentService;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.SharingManager;
import br.com.closelook.document.DocAccess;
import br.com.closelook.document.DocResult;
import br.com.closelook.document.DocumentRules;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.network.DocContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Operação em um documento. O acesso é resolvido de novo no servidor pelo contexto e os argumentos
 * (inclusive a página inteira, limitada em tamanho) são saneados pelo {@link DocumentManager}.
 */
public record C2SDocumentOp(DocContext context, Op op, CompoundTag args) {
    private static final long MAX_ARGS_BYTES = DocumentRules.MAX_PAGE_BYTES + 2048;

    public enum Op {SAVE_PAGE, ADD_PAGE, REMOVE_PAGE, MOVE_PAGE, SET_TITLE, ADD_NOTE, RESTORE, VIEW_REVISION, INSERT_INTO, RETRIEVE_ITEM, TAKE_NOTE, PLACE_NOTE, TEAR_PAGE, ATTACH_SAMPLE, DETACH_SAMPLE, STROKE, ERASE_STROKE}

    public static C2SDocumentOp savePage(DocContext ctx, int page, int revision, CompoundTag pageTag) {
        CompoundTag t = base(page, revision);
        // A página do livro não se edita: o servidor mantém a que tem.
        CompoundTag data = pageTag.copy();
        data.remove("book");
        data.remove("bookMarks");
        data.remove("strokes");
        t.put("data", data);
        return new C2SDocumentOp(ctx, Op.SAVE_PAGE, t);
    }

    public static C2SDocumentOp pageOp(DocContext ctx, Op op, int page, int revision, int delta) {
        CompoundTag t = base(page, revision);
        t.putInt("delta", delta);
        return new C2SDocumentOp(ctx, op, t);
    }

    public static C2SDocumentOp setTitle(DocContext ctx, String title) {
        CompoundTag t = new CompoundTag();
        t.putString("title", title);
        return new C2SDocumentOp(ctx, Op.SET_TITLE, t);
    }

    public static C2SDocumentOp revision(DocContext ctx, Op op, int number) {
        CompoundTag t = new CompoundTag();
        t.putInt("n", number);
        return new C2SDocumentOp(ctx, op, t);
    }

    /** Insere a página {@code page} deste documento no documento que está no slot {@code targetSlot}. */
    public static C2SDocumentOp insertInto(DocContext ctx, int page, int targetSlot) {
        return insertInto(ctx, page, targetSlot, false);
    }

    /** {@code confirmed}: o jogador já aceitou adicionar a um documento que tem conteúdo. */
    public static C2SDocumentOp insertInto(DocContext ctx, int page, int targetSlot, boolean confirmed) {
        CompoundTag t = base(page, -1);
        t.putInt("target", targetSlot);
        t.putBoolean("confirmed", confirmed);
        return new C2SDocumentOp(ctx, Op.INSERT_INTO, t);
    }

    /** Retira a nota {@code slot} do grupo da página {@code page}. */
    public static C2SDocumentOp takeNote(DocContext ctx, int page, int revision, int slot) {
        CompoundTag t = base(page, revision);
        t.putInt("slot", slot);
        return new C2SDocumentOp(ctx, Op.TAKE_NOTE, t);
    }

    /** Coloca no grupo a nota pequena do slot de inventário {@code invSlot}. */
    public static C2SDocumentOp placeNote(DocContext ctx, int page, int revision, int invSlot) {
        CompoundTag t = base(page, revision);
        t.putInt("target", invSlot);
        return new C2SDocumentOp(ctx, Op.PLACE_NOTE, t);
    }

    /** Prende ao papel a amostra do slot {@code invSlot}. */
    public static C2SDocumentOp attachSample(DocContext ctx, int invSlot) {
        CompoundTag t = base(0, -1);
        t.putInt("target", invSlot);
        return new C2SDocumentOp(ctx, Op.ATTACH_SAMPLE, t);
    }

    /** Risca a página a lápis, caneta ou marca-texto. */
    public static C2SDocumentOp stroke(DocContext ctx, int page, br.com.closelook.document.PageStroke s) {
        CompoundTag t = base(page, -1);
        t.put("stroke", s.save());
        return new C2SDocumentOp(ctx, Op.STROKE, t);
    }

    public static C2SDocumentOp eraseStroke(DocContext ctx, int page, int index) {
        return pageOp(ctx, Op.ERASE_STROKE, page, -1, index);
    }

    /** Devolve ao jogador o item físico que foi transferido para a investigação. */
    public static C2SDocumentOp retrieveItem(DocContext ctx) {
        return new C2SDocumentOp(ctx, Op.RETRIEVE_ITEM, new CompoundTag());
    }

    private static CompoundTag base(int page, int revision) {
        CompoundTag t = new CompoundTag();
        t.putInt("page", page);
        t.putInt("rev", revision);
        return t;
    }

    public void encode(FriendlyByteBuf buf) {
        context.write(buf);
        buf.writeEnum(op);
        buf.writeNbt(args);
    }

    public static C2SDocumentOp decode(FriendlyByteBuf buf) {
        DocContext c = DocContext.read(buf);
        Op op = buf.readEnum(Op.class);
        CompoundTag t = buf.readNbt(new NbtAccounter(MAX_ARGS_BYTES));
        return new C2SDocumentOp(c, op, t == null ? new CompoundTag() : t);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) process(player);
        ctx.get().setPacketHandled(true);
    }

    private void process(ServerPlayer player) {
        if (op == Op.VIEW_REVISION) {
            DocumentService.openRevision(player, context, args.getInt("n"));
            return;
        }
        if (op == Op.TAKE_NOTE) {
            DocumentService.takeNote(player, context, args.getInt("page"), args.getInt("slot"), args.getInt("rev"));
            return;
        }
        if (op == Op.PLACE_NOTE) {
            DocumentService.placeNote(player, context, args.getInt("page"), args.getInt("target"), args.getInt("rev"));
            return;
        }
        if (op == Op.TEAR_PAGE) {
            DocumentService.tearPage(player, context, args.getInt("page"), args.getInt("rev"));
            return;
        }
        if (op == Op.ATTACH_SAMPLE) {
            DocumentService.attachSample(player, context, args.getInt("target"));
            return;
        }
        if (op == Op.DETACH_SAMPLE) {
            DocumentService.detachSample(player, context, args.getInt("page"));
            return;
        }
        if (op == Op.STROKE) {
            DocumentService.stroke(player, context, args.getInt("page"), br.com.closelook.document.PageStroke.load(args.getCompound("stroke")));
            return;
        }
        if (op == Op.ERASE_STROKE) {
            DocumentService.eraseStroke(player, context, args.getInt("page"), args.getInt("delta"));
            return;
        }
        if (op == Op.RETRIEVE_ITEM) {
            br.com.closelook.core.ExternalService.retrieve(player, context);
            return;
        }
        DocumentStorage docs = DocumentStorage.get(player.server);
        SharingManager.Actor actor = SharingManager.Actor.of(InvestigationStorage.get(player.server), player);
        DocAccess acc = DocumentAccess.resolve(player, context);
        int page = args.getInt("page"), rev = args.getInt("rev");
        if (op == Op.INSERT_INTO && !args.getBoolean("confirmed") && acc != null && acc.read()) {
            DocAccess target = DocumentAccess.resolve(player, DocContext.item(args.getInt("target")));
            if (target != null && target.document() != null && target.edit() && DocumentManager.hasContent(target.document())) {
                br.com.closelook.network.NetworkHandler.sendTo(player, new S2CInsertConfirm(page, args.getInt("target"),
                        target.document().title()));
                return;
            }
        }
        DocResult r = switch (op) {
            case SAVE_PAGE -> DocumentManager.savePage(docs, acc, actor, page, rev, args.getCompound("data"),
                    id -> br.com.closelook.item.StampItem.held(player, id),
                    hash -> br.com.closelook.core.Markers.has(hash) || br.com.closelook.item.PaperIconItem.holds(player, hash));
            case ADD_PAGE -> DocumentManager.addPage(docs, acc, actor, page, rev);
            case REMOVE_PAGE -> DocumentManager.removePage(docs, acc, actor, page, rev);
            case MOVE_PAGE -> DocumentManager.movePage(docs, acc, actor, page, args.getInt("delta"), rev);
            case SET_TITLE -> DocumentManager.setTitle(docs, acc, actor, args.getString("title"));
            case ADD_NOTE -> DocumentManager.addNote(docs, acc, actor, page, rev);
            case RESTORE -> DocumentManager.restore(docs, acc, actor, args.getInt("n"));
            case INSERT_INTO -> {
                DocAccess target = DocumentAccess.resolve(player, DocContext.item(args.getInt("target")));
                yield DocumentManager.insertPage(docs, acc, target, actor, page);
            }
            case VIEW_REVISION, RETRIEVE_ITEM, TAKE_NOTE, PLACE_NOTE, TEAR_PAGE, ATTACH_SAMPLE, DETACH_SAMPLE, STROKE, ERASE_STROKE -> throw new IllegalStateException();
        };
        if (op == Op.INSERT_INTO && r.ok()) {
            DocumentService.changed(player.server, r.document(), player.getUUID());
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("closelook.document.page_inserted",
                    r.document().title()), true);
            return;
        }
        DocumentService.reply(player, context, r);
    }
}
