package br.com.closelook.client.backup;

import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SBackupOp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

import java.util.UUID;

/**
 * Backups do próprio jogador (os dois mais recentes): data, investigações, dados incluídos e restauração,
 * sempre com confirmação. Restaurar não altera o backup; o outro continua disponível.
 */
public class BackupScreen extends Screen {
    private static final int ROW = 15;
    private CompoundTag data;
    private int px, py, pw, ph;

    public BackupScreen(CompoundTag data) {
        super(Component.translatable("closelook.screen.backups.title"));
        this.data = data;
    }

    public static void receive(CompoundTag d) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof BackupScreen b) {
            b.data = d;
            b.rebuildWidgets();
        } else if (mc.screen == null || mc.screen instanceof ChatScreen) {
            mc.setScreen(new BackupScreen(d));
        }
    }

    private ListTag backups() {
        return data.getList("backups", Tag.TAG_COMPOUND);
    }

    private int columnW() {
        return (pw - 30) / 2;
    }

    @Override
    protected void init() {
        pw = Math.min(width - 20, 520);
        ph = Math.min(height - 20, 300);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        ListTag list = backups();
        int cw = columnW();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag b = list.getCompound(i);
            String day = b.getString("day");
            int x = px + 10 + i * (cw + 10);
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.backup.restore_all"), btn ->
                    confirm(Component.translatable("closelook.backup.confirm_all", day), day, null))
                    .bounds(x, py + ph - 52, cw, 20).build());
            ListTag invs = b.getList("investigations", Tag.TAG_COMPOUND);
            int maxRows = Math.max(0, (py + ph - 60 - (py + 88)) / ROW);
            for (int j = 0; j < Math.min(maxRows, invs.size()); j++) {
                CompoundTag inv = invs.getCompound(j);
                UUID id = inv.getUUID("id");
                String name = inv.getString("name");
                // Botão com nome, em vez de um ícone pequeno: "Restaurar" só esta investigação.
                int rbw = font.width(Component.translatable("closelook.backup.restore_one")) + 10;
                addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.backup.restore_one"), btn ->
                        confirm(Component.translatable("closelook.backup.confirm_one", name, day), day, id))
                        .bounds(x + cw - rbw, py + 88 + j * ROW, rbw, ROW - 2).build());
            }
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(px + pw - 80, py + ph - 26, 70, 20).build());
    }

    private void confirm(Component question, String day, UUID investigation) {
        Minecraft.getInstance().setScreen(new ConfirmScreen(ok -> {
            Minecraft.getInstance().setScreen(this);
            if (ok) NetworkHandler.sendToServer(new C2SBackupOp(C2SBackupOp.Op.RESTORE, day, investigation));
        }, Component.translatable("closelook.backup.confirm_title"), question));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, getTitle(), px + 10, py + 8, CloseLookUi.PAPER, false);
        ListTag list = backups();
        if (list.isEmpty())
            g.drawString(font, Component.translatable("closelook.backup.none"), px + 10, py + 30, CloseLookUi.MUTED, false);
        int cw = columnW();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag b = list.getCompound(i);
            CompoundTag meta = b.getCompound("meta");
            int x = px + 10 + i * (cw + 10), y = py + 26;
            CloseLookUi.section(g, font, Component.literal(b.getString("day")), x, y, cw);
            y += 14;
            g.drawString(font, Component.translatable("closelook.backup.created", CloseLookUi.date(b.getLong("created"))), x, y, CloseLookUi.MUTED, false);
            y += 12;
            g.drawString(font, CloseLookUi.ellipsize(font, Component.translatable("closelook.backup.contents",
                    meta.getInt("investigations"), meta.getInt("documents"), meta.getInt("characters")).getString(), cw), x, y, CloseLookUi.LABEL, false);
            y += 10;
            g.drawString(font, CloseLookUi.ellipsize(font, Component.translatable("closelook.backup.contents2",
                    meta.getInt("folders"), meta.getInt("questions"), meta.getInt("images")).getString(), cw), x, y, CloseLookUi.LABEL, false);
            ListTag invs = b.getList("investigations", Tag.TAG_COMPOUND);
            int maxRows = Math.max(0, (py + ph - 60 - (py + 88)) / ROW);
            CloseLookUi.section(g, font, Component.translatable("closelook.backup.investigations"), x, py + 74, cw);
            int rbw = font.width(Component.translatable("closelook.backup.restore_one")) + 14;
            for (int j = 0; j < Math.min(maxRows, invs.size()); j++) {
                CompoundTag inv = invs.getCompound(j);
                if (j % 2 == 0) g.fill(x, py + 87 + j * ROW, x + cw, py + 87 + (j + 1) * ROW - 1, 0x18FFFFFF);
                String line = inv.getString("name") + " · " + Component.translatable("closelook.backup.inv_detail",
                        inv.getInt("elements"), inv.getInt("members")).getString();
                g.drawString(font, CloseLookUi.ellipsize(font, line, cw - rbw), x + 2, py + 90 + j * ROW, CloseLookUi.PAPER, false);
            }
            if (invs.size() > maxRows)
                g.drawString(font, "+" + (invs.size() - maxRows), x, py + 90 + maxRows * ROW, CloseLookUi.MUTED, false);
        }
        g.drawWordWrap(font, Component.translatable("closelook.backup.hint"), px + 10, py + ph - 25, pw - 100, CloseLookUi.MUTED);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
