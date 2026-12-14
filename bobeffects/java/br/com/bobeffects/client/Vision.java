package br.com.bobeffects.client;

import br.com.bobeffects.BobConfig;
import br.com.bobeffects.BobEffects;
import br.com.bobeffects.Symptom;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.PostPass;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.io.IOException;

/**
 * O que se sente, na tela: duas passadas de um só shader sobre a imagem do mundo, antes da barra de vida e do
 * inventário (que continuam nítidos). Nas telas de leitura a passada é por cima de tudo, e o papel fica embaçado também.
 */
@Mod.EventBusSubscriber(modid = BobEffects.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class Vision {
    private static final int N = Symptom.values().length;
    private static final float[] LAST = new float[N], NOW = new float[N];
    private static float clock;
    private static PostPass first, second;
    private static RenderTarget temp;
    private static boolean broken;

    private Vision() {
    }

    /** Recursos recarregados: os shaders são lidos de novo. */
    public static void reload() {
        free();
        broken = false;
    }

    private static void free() {
        if (first != null) first.close();
        if (second != null) second.close();
        if (temp != null) temp.destroyBuffers();
        first = second = null;
        temp = null;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        clock++;
        for (Symptom s : Symptom.values()) {
            int i = s.ordinal();
            LAST[i] = NOW[i];
            float want = mc.player == null ? 0 : s.felt(mc.player);
            // pôr os óculos conserta na hora; o resto chega e passa aos poucos
            NOW[i] += (want - NOW[i]) * (s == Symptom.MYOPIA ? 0.45f : 0.06f);
            if (Math.abs(want - NOW[i]) < 0.004f) NOW[i] = want;
        }
    }

    private static boolean reading() {
        Screen s = Minecraft.getInstance().screen;
        if (s == null) return false;
        String name = s.getClass().getName();
        for (String prefix : BobConfig.READING_SCREENS.get()) if (name.startsWith(prefix)) return true;
        return false;
    }

    /** Mundo e mão prontos, barra de vida ainda não. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHud(RenderGuiEvent.Pre e) {
        if (reading()) return;
        e.getGuiGraphics().flush();
        draw(e.getPartialTick());
    }

    /** Com a interface escondida (F1) não há barra de vida para esperar. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onWorld(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && mc.options.hideGui && mc.screen == null) draw(e.getPartialTick());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onScreen(ScreenEvent.Render.Post e) {
        if (!reading()) return;
        e.getGuiGraphics().flush();
        draw(e.getPartialTick());
    }

    private static void draw(float pt) {
        boolean any = false;
        for (int i = 0; i < N; i++) any |= NOW[i] > 0 || LAST[i] > 0;
        if (!any || broken) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        try {
            if (first == null || temp.width != main.width || temp.height != main.height) {
                free();
                temp = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
                temp.setFilterMode(9729);
                first = new PostPass(mc.getResourceManager(), "bobeffects:vision", main, temp);
                second = new PostPass(mc.getResourceManager(), "bobeffects:vision", temp, main);
                Matrix4f ortho = new Matrix4f().setOrtho(0, main.width, 0, main.height, 0.1f, 1000f);
                first.setOrthoMatrix(ortho);
                second.setOrthoMatrix(ortho);
            }
        } catch (IOException | RuntimeException ex) {
            LogUtils.getLogger().error("Bob Effects: o shader não abriu; os efeitos de tela ficam desligados", ex);
            free();
            broken = true;
            main.bindWrite(true);
            return;
        }
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        uniforms(first, 0, pt);
        first.process(pt);
        uniforms(second, 1, pt);
        second.process(pt);
        main.bindWrite(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
    }

    private static void uniforms(PostPass pass, float stage, float pt) {
        var fx = pass.getEffect();
        fx.safeGetUniform("Stage").set(stage);
        fx.safeGetUniform("Clock").set((clock + pt) / 20f % 3600);
        // quem desliga a distorção nas opções do Minecraft não fica enjoado aqui
        fx.safeGetUniform("Motion").set(Minecraft.getInstance().options.screenEffectScale().get().floatValue());
        for (Symptom s : Symptom.values()) {
            int i = s.ordinal();
            fx.safeGetUniform(s.id).set(LAST[i] + (NOW[i] - LAST[i]) * pt);
        }
    }
}
