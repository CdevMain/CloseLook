package br.com.closelook.client.carry;

import br.com.closelook.CloseLook;
import br.com.closelook.carry.Carry;
import br.com.closelook.carry.CaseBlockEntity;
import br.com.closelook.carry.CaseItem;
import br.com.closelook.carry.MetalShelfBlock;
import br.com.closelook.carry.MetalShelfBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** Levando uma caixa: ela e os dois braços embaixo da tela, e a barra de itens presa. E o balão com o nome das caixas. */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT)
public final class CarryClient {
    private CarryClient() {
    }

    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.screen == null && CaseItem.burdened(mc.player)) {
            e.setCanceled(true);
            stuck(mc);
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.phase != TickEvent.Phase.START || mc.player == null || mc.screen != null || !CaseItem.carrying(mc.player)) return;
        if (!CaseItem.burdened(mc.player)) {
            // vazia: troca-se de item à vontade, só não vai para a outra mão
            boolean swap = false;
            while (mc.options.keySwapOffhand.consumeClick()) swap = true;
            if (swap) mc.gui.setOverlayMessage(Component.translatable("closelook.case.two_hands"), false);
            return;
        }
        boolean tried = false;
        for (var k : mc.options.keyHotbarSlots) while (k.consumeClick()) tried = true;
        while (mc.options.keySwapOffhand.consumeClick()) tried = true;
        if (tried) stuck(mc);
    }

    /** O corpo costuma ficar até 50 graus atrás da cabeça, e a caixa, presa nele, parecia de lado: com ela, ele olha para onde a pessoa olha. */
    @SubscribeEvent
    public static void onPlayer(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !e.player.level().isClientSide || !CaseItem.carrying(e.player)) return;
        float off = net.minecraft.util.Mth.wrapDegrees(e.player.yHeadRot - e.player.yBodyRot);
        e.player.yBodyRot += net.minecraft.util.Mth.clamp(off, -25, 25);
    }

    private static void stuck(Minecraft mc) {
        mc.gui.setOverlayMessage(Component.translatable("closelook.case.hands_full"), false);
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !CaseItem.carrying(mc.player)) return;
        e.setCanceled(true);
        if (e.getHand() != InteractionHand.MAIN_HAND) return;
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        pose.translate(0, -0.7 - e.getEquipProgress() * 0.6, -1.1);
        pose.mulPose(Axis.XP.rotationDegrees(8));
        if (!mc.player.isInvisible()) {
            arm(mc, pose, e, true);
            arm(mc, pose, e, false);
        }
        pose.pushPose();
        pose.scale(1.12f, 1.12f, 1.12f);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.translate(-0.5, -0.25, -0.5);
        CaseRenderer.item(e.getItemStack(), pose, e.getMultiBufferSource(), e.getPackedLight());
        pose.popPose();
        pose.popPose();
    }

    /** Cada braço vem de trás e segura um lado da caixa. */
    private static void arm(Minecraft mc, PoseStack pose, RenderHandEvent e, boolean right) {
        AbstractClientPlayer p = mc.player;
        PlayerRenderer r = (PlayerRenderer) mc.getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(p);
        float s = right ? 1 : -1;
        pose.pushPose();
        pose.translate(s * 0.54, 0.02, 0.62);
        pose.mulPose(Axis.YP.rotationDegrees(s * 5));
        // o braço do modelo vai do ombro, em (∓5, 2) pixels, na direção +y: deitado, aponta para a frente
        pose.mulPose(Axis.XP.rotationDegrees(-80));
        pose.scale(0.9f, 0.9f, 0.9f);
        pose.translate(s * 0.3125, -0.125, 0);
        CarryPose.firstPerson = true;
        try {
            if (right) r.renderRightHand(pose, e.getMultiBufferSource(), e.getPackedLight(), p);
            else r.renderLeftHand(pose, e.getMultiBufferSource(), e.getPackedLight(), p);
        } finally {
            CarryPose.firstPerson = false;
        }
        pose.popPose();
    }

    /** Balão de quem mira: o nome (uma linha para cada parte separada por /) e, na prateleira, quantos há. */
    public static final class Overlay implements IGuiOverlay {
        @Override
        public void render(ForgeGui gui, GuiGraphics g, float pt, int width, int height) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.options.hideGui || mc.screen != null || mc.level == null || !(mc.hitResult instanceof BlockHitResult hit)) return;
            var be = mc.level.getBlockEntity(hit.getBlockPos());
            List<Component> lines = new ArrayList<>();
            if (be instanceof CaseBlockEntity c) {
                if (c.name().isEmpty()) return;
                name(lines, c.name());
            } else if (be instanceof MetalShelfBlockEntity shelf) {
                ItemStack s = shelf.item(shelf.aimed(hit));
                if (s.isEmpty()) return;
                name(lines, s.getHoverName().getString());
                if (s.getCount() > 1) lines.add(Component.literal("× " + s.getCount()).withStyle(net.minecraft.ChatFormatting.GRAY));
            } else return;
            g.renderComponentTooltip(mc.font, lines, width / 2 + 6, height / 2 - 4);
        }

        private static void name(List<Component> out, String name) {
            String[] parts = name.split("/");
            for (int i = 0; i < parts.length && i < 4; i++)
                if (!parts[i].isBlank()) out.add(Component.literal(parts[i].trim()).withStyle(i == 0 ? net.minecraft.ChatFormatting.WHITE : net.minecraft.ChatFormatting.GRAY));
        }
    }
}
