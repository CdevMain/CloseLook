package br.com.closelook.client.document;

import br.com.closelook.CloseLook;
import br.com.closelook.document.PaperIcon;
import br.com.closelook.item.PaperIconItem;
import br.com.closelook.registry.ModItems;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** O desenho por cima do papelzinho no inventário. */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PaperIconArt {
    private PaperIconArt() {
    }

    public static void draw(GuiGraphics g, byte[] px, int x, int y, float size) {
        float k = size / PaperIcon.SIZE;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1);
        for (int i = 0; i < px.length; i++) {
            if (px[i] == 0) continue;
            int col = i % PaperIcon.SIZE, row = i / PaperIcon.SIZE, run = 1;
            while (col + run < PaperIcon.SIZE && px[i + run] == px[i]) run++;
            g.fill(col, row, col + run, row + 1, 0xFF000000 | PaperIcon.COLORS[px[i]]);
            i += run - 1;
        }
        g.pose().popPose();
    }

    @SubscribeEvent
    public static void onDecorations(RegisterItemDecorationsEvent e) {
        e.register(ModItems.PAPER_ICON.get(), (g, font, s, x, y) -> {
            byte[] px = PaperIconItem.pixels(s);
            if (px.length == 0) return false;
            g.pose().pushPose();
            g.pose().translate(0, 0, 160);
            draw(g, px, x + 3, y + 3, 10);
            g.pose().popPose();
            return false;
        });
    }
}
