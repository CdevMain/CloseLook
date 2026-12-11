package br.com.closelook.network.packets;

import br.com.closelook.core.QuestionService;
import br.com.closelook.network.AccessContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Pedidos sobre perguntas. O servidor confere VIEW na investigação e, para gerenciar, a administração. */
public record C2SQuestionOp(UUID investigation, AccessContext context, Op op, CompoundTag args) {
    public enum Op {LIST, OPEN, CLOSE, SUBMIT, SAVE, DELETE}

    private static final long MAX_ARGS_BYTES = 16384;

    public static C2SQuestionOp list(UUID investigation, AccessContext ctx) {
        return new C2SQuestionOp(investigation, ctx, Op.LIST, new CompoundTag());
    }

    public static C2SQuestionOp question(UUID investigation, AccessContext ctx, Op op, UUID question) {
        CompoundTag t = new CompoundTag();
        if (question != null) t.putUUID("q", question);
        return new C2SQuestionOp(investigation, ctx, op, t);
    }

    public static C2SQuestionOp submit(UUID investigation, AccessContext ctx, UUID question, String answer) {
        CompoundTag t = new CompoundTag();
        t.putUUID("q", question);
        t.putString("answer", answer);
        return new C2SQuestionOp(investigation, ctx, Op.SUBMIT, t);
    }

    public static C2SQuestionOp save(UUID investigation, AccessContext ctx, UUID question, CompoundTag config) {
        CompoundTag t = new CompoundTag();
        if (question != null) t.putUUID("q", question);
        t.put("config", config);
        return new C2SQuestionOp(investigation, ctx, Op.SAVE, t);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(investigation);
        context.write(buf);
        buf.writeEnum(op);
        buf.writeNbt(args);
    }

    public static C2SQuestionOp decode(FriendlyByteBuf buf) {
        UUID inv = buf.readUUID();
        AccessContext ctx = AccessContext.read(buf);
        Op op = buf.readEnum(Op.class);
        CompoundTag t = buf.readNbt(new NbtAccounter(MAX_ARGS_BYTES));
        return new C2SQuestionOp(inv, ctx, op, t == null ? new CompoundTag() : t);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null) {
            UUID q = args.hasUUID("q") ? args.getUUID("q") : null;
            switch (op) {
                case LIST -> QuestionService.list(p, investigation, context);
                case OPEN -> {
                    if (q != null) QuestionService.open(p, q, context);
                }
                case CLOSE -> QuestionService.untrack(p.getUUID());
                case SUBMIT -> {
                    if (q != null) QuestionService.submit(p, q, args.getString("answer"));
                }
                case SAVE -> QuestionService.save(p, investigation, q, args.getCompound("config"), context);
                case DELETE -> {
                    if (q != null) QuestionService.delete(p, q);
                }
            }
        }
        ctx.get().setPacketHandled(true);
    }
}
