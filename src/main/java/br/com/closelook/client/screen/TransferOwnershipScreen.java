package br.com.closelook.client.screen;

import br.com.closelook.investigation.Investigation;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.MembersView;
import br.com.closelook.network.packets.C2STransferOwnership;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.UUID;

/**
 * Confirmação explícita da transferência de propriedade: é preciso digitar o nome exato da
 * investigação. O servidor confere o nome novamente.
 */
public class TransferOwnershipScreen extends Screen implements InvestigationScreen {
    private final MembersScreen parent;
    private final MembersView.Member target;
    private EditBox confirmBox;
    private Button confirm;
    private String typed = "";
    private int px, py, pw, ph;

    public TransferOwnershipScreen(MembersScreen parent, MembersView.Member target) {
        super(Component.translatable("closelook.screen.transfer.title"));
        this.parent = parent;
        this.target = target;
    }

    public MembersScreen parent() {
        return parent;
    }

    @Override
    public UUID investigationId() {
        return parent.investigationId();
    }

    private String expected() {
        return parent.view().investigationName();
    }

    @Override
    protected void init() {
        pw = Math.min(320, width - 20);
        ph = Math.min(170, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        confirmBox = new EditBox(font, px + 12, py + 94, pw - 24, 18, Component.translatable("closelook.field.name"));
        confirmBox.setMaxLength(Investigation.MAX_NAME);
        confirmBox.setValue(typed);
        confirmBox.setResponder(s -> {
            typed = s;
            if (confirm != null) confirm.active = s.trim().equals(expected());
        });
        addRenderableWidget(confirmBox);
        setInitialFocus(confirmBox);
        int bw = (pw - 28) / 2;
        confirm = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.transfer_confirm"),
                b -> NetworkHandler.sendToServer(new C2STransferOwnership(parent.view().investigationId(), target.id(),
                        typed, parent.view().context()))).bounds(px + 12, py + ph - 30, bw, 20).build());
        confirm.active = typed.trim().equals(expected());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(px + 16 + bw, py + ph - 30, bw, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, title, px + 10, py + 8, CloseLookUi.PAPER, false);
        g.drawWordWrap(font, Component.translatable("closelook.screen.transfer.warning", target.name(), expected()),
                px + 12, py + 32, pw - 24, CloseLookUi.LABEL);
        g.drawString(font, Component.translatable("closelook.screen.transfer.type_name"), px + 12, py + 82, CloseLookUi.ACCENT, false);
        super.render(g, mx, my, pt);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
