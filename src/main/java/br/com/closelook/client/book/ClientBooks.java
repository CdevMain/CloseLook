package br.com.closelook.client.book;

import br.com.closelook.core.BookService;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SBookOp;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.UUID;

/** Livros importados no cliente: pedidos ao servidor e entrega das respostas à tela aberta. */
public final class ClientBooks {
    private ClientBooks() {
    }

    static void send(String op, CompoundTag args) {
        args.putString("op", op);
        NetworkHandler.sendToServer(new C2SBookOp(args));
    }

    public static void useItem(int slot, boolean blank) {
        if (blank) Minecraft.getInstance().setScreen(new BookImportScreen());
        else open(BookService.slotContext(slot));
    }

    /** Livro deixado na mesa. */
    public static void openEntity(UUID entity) {
        open(BookService.entityContext(entity));
    }

    private static void open(CompoundTag ctx) {
        CompoundTag t = new CompoundTag();
        t.put("ctx", ctx);
        send("open", t);
    }

    public static void receive(CompoundTag t) {
        Minecraft mc = Minecraft.getInstance();
        switch (t.getString("kind")) {
            case "open" -> mc.setScreen(new BookScreen(t));
            case "page" -> {
                if (mc.screen instanceof BookScreen s) s.receivePage(t);
            }
            case "gone" -> {
                if (mc.screen instanceof BookScreen s) s.onClose();
            }
            case "fail" -> {
                if (mc.screen instanceof BookImportScreen s) s.fail(t.getString("error"));
                else if (mc.player != null) mc.player.displayClientMessage(Component.translatable(t.getString("error")), false);
            }
            case "done" -> {
                if (mc.screen instanceof BookImportScreen s) s.receive(t);
                else if (mc.player != null)
                    mc.player.displayClientMessage(Component.translatable("closelook.book.done", t.getString("title"), t.getInt("pages")), false);
            }
            default -> {
                if (mc.screen instanceof BookImportScreen s) s.receive(t);
            }
        }
    }
}
