package br.com.closelook.client.world;

import br.com.closelook.document.DocumentType;
import br.com.closelook.entity.DocumentPileEntity;
import br.com.closelook.entity.WallDocumentEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

import java.util.ArrayList;
import java.util.List;

/** Tooltip ao mirar um papel na parede ou uma pilha: título, tipo e o que cada clique faz. */
public final class PaperTooltipOverlay implements IGuiOverlay {
    @Override
    public void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || !(mc.hitResult instanceof EntityHitResult hit)) return;
        List<Component> lines = new ArrayList<>();
        if (hit.getEntity() instanceof WallDocumentEntity wall) {
            CompoundTag s = wall.display();
            if (!s.hasUUID("doc")) return;
            DocumentType t = PaperRender.type(s);
            lines.add(Component.literal(s.getString("title").isEmpty() ? Component.translatable(t.translationKey()).getString() : s.getString("title")));
            lines.add(Component.translatable(t.translationKey()).withStyle(net.minecraft.ChatFormatting.GRAY));
            lines.add(Component.translatable("closelook.world.wall_hint").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        } else if (hit.getEntity() instanceof DocumentPileEntity pile) {
            List<CompoundTag> sheets = pile.display();
            if (sheets.isEmpty()) return;
            lines.add(Component.translatable("closelook.world.pile", sheets.size()));
            String top = sheets.get(sheets.size() - 1).getString("title");
            if (!top.isEmpty()) lines.add(Component.translatable("closelook.world.pile_top", top).withStyle(net.minecraft.ChatFormatting.GRAY));
            lines.add(Component.translatable("closelook.world.pile_hint").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        } else return;
        int y = height / 2 + 12;
        for (Component c : lines) {
            g.drawCenteredString(mc.font, c, width / 2, y, 0xFFFFFF);
            y += 10;
        }
    }
}
