package br.com.closelook.compat.voice;

import br.com.closelook.CloseLook;
import br.com.closelook.audio.RecorderSessions;
import br.com.closelook.audio.VoiceBridge;
import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import net.minecraft.server.level.ServerPlayer;

/**
 * Plugin do Simple Voice Chat (carregado só quando o Voice Chat está instalado): capta a voz perto dos gravadores
 * que estão gravando e registra o backend que toca as fitas.
 */
@ForgeVoicechatPlugin
public class CloseLookVoicePlugin implements VoicechatPlugin {
    @Override
    public String getPluginId() {
        return CloseLook.MODID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, this::started);
        registration.registerEvent(VoicechatServerStoppedEvent.class, e -> VoiceBridge.set(null));
        registration.registerEvent(MicrophonePacketEvent.class, this::microphone);
    }

    private void started(VoicechatServerStartedEvent event) {
        VoiceBridge.set(new VoicePlayback(event.getVoicechat()));
    }

    private void microphone(MicrophonePacketEvent event) {
        if (RecorderSessions.active() == 0) return;
        VoicechatConnection sender = event.getSenderConnection();
        if (sender == null || sender.isInGroup() || sender.isDisabled()) return;
        if (!(sender.getPlayer().getPlayer() instanceof ServerPlayer p) || p.isSpectator()) return;
        VoicechatServerApi api = event.getVoicechat();
        double range = api.getVoiceChatDistance();
        if (event.getPacket().isWhispering()) range *= 0.5;
        RecorderSessions.capture(p.level().dimension(), p.getEyePosition(), p.getUUID(), event.getPacket().getOpusEncodedData(), range);
    }
}
