package br.com.closelook.client.audio;

import br.com.closelook.CloseLook;
import br.com.closelook.audio.CassetteTier;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SRecorderAction;
import br.com.closelook.network.packets.S2CRecorderHud;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** As teclas do gravador que a pessoa leva e o aviso no canto: o quadrado vermelho que pisca enquanto grava. */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT)
public final class RecorderHud {
    public static final KeyMapping RECORD = new KeyMapping("key.closelook.recorder_record", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "key.categories.closelook");
    public static final KeyMapping OPEN = new KeyMapping("key.closelook.recorder_open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.closelook");
    /** Faltando isto para o fim da fita, o tempo fica amarelo. */
    private static final int ENDING_MS = 15_000;
    private static int mode, head, total;
    private static long at;

    private RecorderHud() {
    }

    public static void receive(S2CRecorderHud m) {
        mode = m.mode();
        head = m.headMs();
        total = m.totalMs();
        at = Util.getMillis();
    }

    @SubscribeEvent
    public static void onJoin(ClientPlayerNetworkEvent.LoggingIn e) {
        mode = 0;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || Minecraft.getInstance().player == null) return;
        while (RECORD.consumeClick()) NetworkHandler.sendToServer(new C2SRecorderAction(C2SRecorderAction.WORN_TOGGLE, ""));
        while (OPEN.consumeClick()) NetworkHandler.sendToServer(new C2SRecorderAction(C2SRecorderAction.WORN_OPEN, ""));
    }

    public static final class Overlay implements IGuiOverlay {
        @Override
        public void render(ForgeGui gui, GuiGraphics g, float pt, int width, int height) {
            Minecraft mc = Minecraft.getInstance();
            if (mode == 0 || mc.options.hideGui || mc.player == null) return;
            // entre um aviso e outro do servidor, o relógio anda sozinho
            int now = mode == 3 ? head : Math.min(total, head + (int) Math.min(1500, Util.getMillis() - at));
            String time = total > 0 ? CassetteTier.clock(now) + " / " + CassetteTier.clock(total) : CassetteTier.clock(now);
            int w = 17 + mc.font.width(time), x = width - w - 4, y = height - 18;
            g.fill(x, y, x + w, y + 14, 0x90100E0D);
            if (mode == 1) {
                if (Util.getMillis() / 500 % 2 == 0) {
                    g.fill(x + 4, y + 4, x + 10, y + 10, 0xFFE8322C);
                    g.fill(x + 4, y + 4, x + 9, y + 5, 0xFFFF8A80);
                } else g.renderOutline(x + 4, y + 4, 6, 6, 0xFF6A2420);
            } else for (int i = 0; i < 4; i++) {
                // seta de tocar, ou a de voltar
                int px = mode == 2 ? x + 4 + i : x + 9 - i;
                g.fill(px, y + 3 + i, px + 1, y + 11 - i, mode == 2 ? 0xFF5AD07A : 0xFFE0B040);
            }
            g.drawString(mc.font, time, x + 14, y + 3, mode == 1 && total - now <= ENDING_MS ? 0xFFF2C230 : 0xFFEDE6DA, false);
        }
    }
}
