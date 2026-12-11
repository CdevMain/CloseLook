package br.com.closelook.client.screen;

import br.com.closelook.CloseLook;
import br.com.closelook.config.CloseLookConfig;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Configurações de cliente aplicadas a todas as telas do Close Look:
 * <ul>
 *     <li><b>Escala da interface</b>: enquanto uma tela do Close Look está aberta, a escala da GUI é a do
 *     Minecraft multiplicada pela escala configurada; ao sair, volta à do Minecraft.</li>
 *     <li><b>Animações</b>: entrada discreta (leve aproximação em 140 ms) ao abrir uma tela.</li>
 * </ul>
 * Nada aqui altera regras do servidor.
 */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ScreenPresentation {
    private static final long OPEN_MS = 140;
    private static Screen animated;
    /** Tela que já recebeu a animação de entrada; reconstruções (cliques em botões) não animam de novo. */
    private static java.lang.ref.WeakReference<Screen> introduced = new java.lang.ref.WeakReference<>(null);
    private static long openedAt;
    /** Quando uma tela do Close Look foi fechada pela última vez (troca de tela = fechar e abrir na hora). */
    private static long closedAt = Long.MIN_VALUE / 2;
    /** Janela em que abrir outra tela do Close Look conta como troca, não como abertura nova. */
    private static final long SWAP_MS = 300;
    private static boolean scaled;

    private ScreenPresentation() {
    }

    static boolean ours(Screen s) {
        return s != null && s.getClass().getName().startsWith("br.com.closelook.client.");
    }

    private static double vanillaScale(Minecraft mc) {
        return mc.getWindow().calculateScale(mc.options.guiScale().get(), mc.options.forceUnicodeFont().get());
    }

    /** Escala desejada para a tela (a do Minecraft se a tela não for do Close Look). */
    private static double target(Minecraft mc, Screen s) {
        double base = vanillaScale(mc);
        if (!ours(s)) return base;
        return Math.max(1.0, base * CloseLookConfig.uiScale());
    }

    /** Ajusta a escala e devolve true se mudou (a tela precisa ser reorganizada). */
    private static boolean apply(Minecraft mc, double scale) {
        Window w = mc.getWindow();
        if (Math.abs(w.getGuiScale() - scale) < 1e-6) return false;
        w.setGuiScale(scale);
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInit(ScreenEvent.Init.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Screen s = event.getScreen();
        if (mc.screen != s) return;
        boolean mine = ours(s);
        if (mine || scaled) {
            if (apply(mc, target(mc, s))) {
                scaled = mine;
                Window w = mc.getWindow();
                s.resize(mc, w.getGuiScaledWidth(), w.getGuiScaledHeight());
                return;
            }
            scaled = mine && Math.abs(CloseLookConfig.uiScale() - 1.0) > 1e-6;
        }
        if (mine && introduced.get() != s) {
            introduced = new java.lang.ref.WeakReference<>(s);
            // Só anima quem abre vindo do jogo; trocar de tela do Close Look (resposta do servidor a um
            // clique, voltar, abrir subtela) não pode encolher e voltar a tela.
            if (Util.getMillis() - closedAt > SWAP_MS) {
                animated = s;
                openedAt = Util.getMillis();
            }
        }
    }

    @SubscribeEvent
    public static void onClosing(ScreenEvent.Closing event) {
        Minecraft mc = Minecraft.getInstance();
        if (ours(event.getScreen())) closedAt = Util.getMillis();
        if (scaled && ours(event.getScreen())) {
            // A escala só volta à do Minecraft se a próxima tela não for do Close Look; trocar de uma tela
            // nossa para outra mantém a escala (antes ela voltava e era aplicada de novo, e a tela pulava).
            mc.execute(() -> {
                if (scaled && !ours(mc.screen)) {
                    apply(mc, vanillaScale(mc));
                    scaled = false;
                    if (mc.screen != null) {
                        Window w = mc.getWindow();
                        mc.screen.resize(mc, w.getGuiScaledWidth(), w.getGuiScaledHeight());
                    }
                }
            });
        }
        if (animated == event.getScreen()) animated = null;
        if (introduced.get() == event.getScreen()) introduced = new java.lang.ref.WeakReference<>(null);
    }

    @SubscribeEvent
    public static void onRenderPre(ScreenEvent.Render.Pre event) {
        Screen s = event.getScreen();
        if (s != animated || !CloseLookConfig.animations()) return;
        float t = Math.min(1f, (Util.getMillis() - openedAt) / (float) OPEN_MS);
        if (t >= 1f) {
            animated = null;
            return;
        }
        float ease = 1f - (1f - t) * (1f - t);
        float k = 0.96f + 0.04f * ease;
        var pose = event.getGuiGraphics().pose();
        pose.pushPose();
        pose.translate(s.width / 2f, s.height / 2f, 0);
        pose.scale(k, k, 1f);
        pose.translate(-s.width / 2f, -s.height / 2f, 0);
        pushed = true;
    }

    private static boolean pushed;

    @SubscribeEvent
    public static void onRenderPost(ScreenEvent.Render.Post event) {
        if (!pushed) return;
        pushed = false;
        event.getGuiGraphics().pose().popPose();
    }
}
