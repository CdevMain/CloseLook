package br.com.closelook.api;

import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.item.LetterItem;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/** O que está escrito num papel do Close Look (título e textos das páginas), para outro mod poder ler. */
public final class Papers {
    private Papers() {
    }

    /** Vazio se não é um papel escrito. A carta lacrada ainda não foi lida: não conta. */
    public static String text(MinecraftServer server, ItemStack s) {
        if (LetterItem.isLetter(s)) return LetterItem.seal(s) == LetterItem.Seal.SEALED ? "" : text(server, LetterItem.content(s));
        UUID id = DocumentItem.documentId(s);
        Document d = id == null ? null : DocumentStorage.get(server).get(id);
        if (d == null) return "";
        StringBuilder out = new StringBuilder(d.title());
        for (DocumentPage p : d.pages()) for (DocumentLayer l : p.layers) if (!l.text.isEmpty()) out.append('\n').append(l.text);
        return out.toString();
    }
}
