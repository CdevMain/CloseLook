package br.com.closelook.event;

import br.com.closelook.CloseLook;
import br.com.closelook.command.CloseLookCommands;
import br.com.closelook.config.CloseLookConfig;
import br.com.closelook.core.DocumentService;
import br.com.closelook.core.ImageTransfer;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.core.InvestigationSync;
import br.com.closelook.core.SharingManager;
import br.com.closelook.core.SharingService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Eventos do lado servidor: gravação periódica dos dados alterados (frequência configurável),
 * registro de comandos, nomes atualizados e lembrete de convites ao entrar.
 */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ServerEvents {
    private static int ticks;

    private ServerEvents() {
    }

    /** Mesa e quadro só são quebrados pelo dono do bloco ou por um administrador (quebrar desfaz o vínculo). */
    @SubscribeEvent
    public static void onBreak(net.minecraftforge.event.level.BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof net.minecraft.server.level.ServerPlayer sp)) return;
        if (!(event.getLevel() instanceof net.minecraft.world.level.Level level)) return;
        var be = br.com.closelook.core.BlockLinks.mainOf(level, event.getPos(), event.getState());
        if (be != null && !br.com.closelook.core.BlockLinks.canBreak(sp, be)) {
            event.setCanceled(true);
            br.com.closelook.core.BlockLinks.denyBreak(sp, be);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        br.com.closelook.core.ImageTransfer.tick(event.getServer());
        int interval = CloseLookConfig.SERVER.saveIntervalSeconds.get() * 20;
        if (++ticks < interval) return;
        ticks = 0;
        br.com.closelook.audio.RecordingStore.get(event.getServer()).flushLater();
        flushData(event.getServer());
    }

    /** Antes de qualquer dado do mod ser lido: recupera arquivos corrompidos a partir da cópia anterior. */
    @SubscribeEvent
    public static void onAboutToStart(net.minecraftforge.event.server.ServerAboutToStartEvent event) {
        br.com.closelook.core.SafeData.recover(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        flush(event.getServer());
        ticks = 0;
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        br.com.closelook.audio.RecorderSessions.clear();
        br.com.closelook.audio.RecordingStore.close(event.getServer());
        InvestigationSync.clear();
        DocumentService.clear();
        br.com.closelook.book.BookStorage.get(event.getServer()).flush();
        br.com.closelook.core.BookService.clear();
        br.com.closelook.core.CharacterService.clear();
        br.com.closelook.core.ArchiveService.clear();
        br.com.closelook.core.QuestionService.clear();
        ImageTransfer.clear();
    }

    /** Atualiza o nome do jogador nas investigações e lembra convites recebidos enquanto estava offline. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        SharingManager.refreshPlayerName(storage, player.getUUID(), player.getGameProfile().getName());
        SharingService.remindPending(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        InvestigationSync.untrack(event.getEntity().getUUID());
        DocumentService.untrack(event.getEntity().getUUID());
        br.com.closelook.core.BookService.untrack(event.getEntity().getUUID());
        br.com.closelook.core.CharacterService.untrack(event.getEntity().getUUID());
        br.com.closelook.core.ArchiveService.untrack(event.getEntity().getUUID());
        br.com.closelook.core.QuestionService.untrack(event.getEntity().getUUID());
        ImageTransfer.forget(event.getEntity().getUUID());
    }

    /** Grava no disco apenas se houver alterações pendentes. */
    public static void flush(MinecraftServer server) {
        // Fitas em uso que mudaram vão para o disco junto com o salvamento periódico.
        br.com.closelook.audio.RecordingStore.get(server).flush();
        flushData(server);
    }

    private static void flushData(MinecraftServer server) {
        br.com.closelook.book.BookStorage.get(server).flush();
        InvestigationStorage storage = InvestigationStorage.get(server);
        if (storage.isDirty() || DocumentStorage.get(server).isDirty()
                || br.com.closelook.character.CharacterStorage.get(server).isDirty()
                || br.com.closelook.archive.FolderStorage.get(server).isDirty()
                || br.com.closelook.question.QuestionStorage.get(server).isDirty()
                || br.com.closelook.lore.LoreStorage.get(server).isDirty()
                || br.com.closelook.admin.AdminStorage.get(server).isDirty()
                || br.com.closelook.core.EvidenceRegistry.get(server).isDirty()) {
            server.overworld().getDataStorage().save();
            CloseLook.LOGGER.debug("Close Look: dados de investigações gravados");
        }
    }

    /**
     * Início de um novo ciclo do servidor: backup do dia de cada jogador, a partir do estado gravado no
     * encerramento anterior (reinícios no mesmo dia substituem o backup daquele dia).
     */
    @SubscribeEvent
    public static void onServerStarted(net.minecraftforge.event.server.ServerStartedEvent event) {
        try {
            br.com.closelook.core.BackupService.backupAll(event.getServer());
        } catch (RuntimeException e) {
            CloseLook.LOGGER.error("Close Look: rotina de backup falhou; nenhum dado principal foi alterado", e);
        }
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CloseLookCommands.register(event.getDispatcher());
    }
}
