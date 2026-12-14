package br.com.closelook.client;

import br.com.closelook.CloseLook;
import br.com.closelook.client.board.BoardViewState;
import br.com.closelook.client.screen.BoardScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Eventos do cliente: ao sair do mundo/servidor, descarta o estado local dos quadros. */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientEvents {
    private ClientEvents() {
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        BoardScreen.forget();
        BoardViewState.clearAll();
        br.com.closelook.client.document.DocumentScreen.forget();
        br.com.closelook.client.character.CharacterScreen.forget();
        br.com.closelook.client.archive.ArchiveScreen.forget();
        br.com.closelook.client.archive.FolderScreen.forget();
        br.com.closelook.client.archive.FolderBookScreen.forget();
        br.com.closelook.client.admin.AdminScreen.forget();
        br.com.closelook.client.world.PileScreen.forget();
        br.com.closelook.client.document.ClientDocuments.clear();
        br.com.closelook.client.world.StaticMeshes.clear();
        br.com.closelook.client.document.ClientImages.clear();
        br.com.closelook.client.book.BookPageRender.clear();
        br.com.closelook.client.audio.TapeSoundPlayer.clear();
    }
}
