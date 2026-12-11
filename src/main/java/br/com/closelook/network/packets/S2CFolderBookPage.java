package br.com.closelook.network.packets;

import br.com.closelook.network.dto.CharacterView;
import br.com.closelook.network.dto.DocumentView;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Conteúdo de uma entrada da pasta para a leitura como livro: o documento (páginas) ou a ficha. Os dois
 * nulos significam que o conteúdo não existe mais ou não pode ser lido por quem pediu.
 */
public record S2CFolderBookPage(UUID folder, UUID entry, @Nullable DocumentView document, @Nullable CharacterView character) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(folder);
        buf.writeUUID(entry);
        buf.writeByte(document != null ? 1 : character != null ? 2 : 0);
        if (document != null) document.write(buf);
        else if (character != null) character.write(buf);
    }

    public static S2CFolderBookPage decode(FriendlyByteBuf buf) {
        UUID folder = buf.readUUID(), entry = buf.readUUID();
        int kind = buf.readByte();
        DocumentView d = kind == 1 ? DocumentView.read(buf) : null;
        CharacterView c = kind == 2 ? CharacterView.read(buf) : null;
        return new S2CFolderBookPage(folder, entry, d, c);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> br.com.closelook.client.archive.FolderBookScreen.receive(this)));
        ctx.get().setPacketHandled(true);
    }
}
