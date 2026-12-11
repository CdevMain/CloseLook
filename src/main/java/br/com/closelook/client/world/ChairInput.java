package br.com.closelook.client.world;

import br.com.closelook.CloseLook;
import br.com.closelook.entity.ChairSeatEntity;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SChairTurn;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * Sentado na cadeira giratória: segurando a tecla de girar (Ctrl), o mouse para os lados gira a cadeira — o assento
 * acompanha o olhar e o corpo vai junto. Sem a tecla, só a cabeça olha em volta.
 */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT)
public final class ChairInput {
    public static final KeyMapping SWIVEL = new KeyMapping("key.closelook.swivel", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_CONTROL, "key.categories.closelook");
    private static float lastSent = Float.NaN;
    private static int cooldown;

    private ChairInput() {
    }

    /** Lido direto do teclado: o Ctrl padrão também é a tecla de correr, que não faz nada sentado. */
    public static boolean swivelHeld() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) return false;
        InputConstants.Key key = SWIVEL.getKey();
        return key.getType() == InputConstants.Type.KEYSYM && key.getValue() != InputConstants.UNKNOWN.getValue()
                ? InputConstants.isKeyDown(mc.getWindow().getWindow(), key.getValue()) : SWIVEL.isDown();
    }

    /** A cada quadro (não só a cada tick): o assento acompanha o mouse sem trancos enquanto a tecla está segurada. */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.player.getVehicle() instanceof ChairSeatEntity seat) || !swivelHeld()) return;
        var chair = seat.chair();
        if (chair == null) return;
        float yaw = mc.player.getViewYRot(event.renderTickTime);
        chair.setYawClient(yaw);
        mc.player.setYBodyRot(yaw);
        mc.player.yBodyRotO = yaw;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.player.getVehicle() instanceof ChairSeatEntity seat)) {
            lastSent = Float.NaN;
            return;
        }
        var chair = seat.chair();
        if (chair == null) return;
        if (cooldown > 0) cooldown--;
        if (!swivelHeld()) return;
        float yaw = Mth.wrapDegrees(mc.player.getYRot());
        chair.setYawClient(yaw);
        mc.player.setYBodyRot(yaw);
        // Até 10 envios por segundo, só quando muda de verdade.
        if ((Float.isNaN(lastSent) || Math.abs(Mth.wrapDegrees(yaw - lastSent)) > 0.5f) && cooldown == 0) {
            NetworkHandler.sendToServer(new C2SChairTurn(yaw));
            lastSent = yaw;
            cooldown = 2;
        }
    }
}
