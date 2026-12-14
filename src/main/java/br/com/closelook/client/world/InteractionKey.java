package br.com.closelook.client.world;

import br.com.closelook.CloseLook;
import br.com.closelook.entity.PhotoFrameEntity;
import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.world.InteractionMode;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** A tecla que liga e desliga o {@link InteractionMode}, o aviso na tela e a mãozinha ao lado da barra de itens. */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT)
public final class InteractionKey {
    public static final KeyMapping TOGGLE = new KeyMapping("key.closelook.interact", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H, "key.categories.closelook");
    private static final ResourceLocation ICON = CloseLook.id("textures/gui/interact.png");
    /** Depois de alguns lembretes a pessoa já sabe da tecla. */
    private static int reminders = 3;

    private InteractionKey() {
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        while (TOGGLE.consumeClick()) if (mc.player != null) toggle(mc);
    }

    private static void toggle(Minecraft mc) {
        InteractionMode.on = !InteractionMode.on;
        mc.player.displayClientMessage(Component.translatable(InteractionMode.on ? "closelook.interact.on" : "closelook.interact.off",
                TOGGLE.getTranslatedKeyMessage()), true);
        mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.25f, InteractionMode.on ? 1.6f : 1.2f);
    }

    /** Cada vez que se entra num mundo, começa desligado. */
    @SubscribeEvent
    public static void onJoin(ClientPlayerNetworkEvent.LoggingIn e) {
        InteractionMode.on = false;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onClick(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        if (InteractionMode.on || mc.player == null || e.getHand() != InteractionHand.MAIN_HAND) return;
        // Livro na mesa: dá para ler, não para pegar nem derrubar.
        if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof PlacedCassetteEntity
                && (e.isAttack() || e.isUseItem() && mc.player.isShiftKeyDown())) {
            e.setSwingHand(false);
            e.setCanceled(true);
            remind(mc);
        } else if (e.isUseItem() && mc.player.getMainHandItem().isEmpty() && skipped(mc)) remind(mc);
    }

    private static void remind(Minecraft mc) {
        if (reminders <= 0) return;
        reminders--;
        mc.player.displayClientMessage(Component.translatable("closelook.interact.hint", TOGGLE.getTranslatedKeyMessage()), true);
    }

    /** Há um objeto na mira, antes do bloco, que o modo desligado deixou passar? */
    private static boolean skipped(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition(1), to = eye.add(mc.player.getViewVector(1).scale(mc.player.getEntityReach()));
        double limit = mc.hitResult == null || mc.hitResult.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : mc.hitResult.getLocation().distanceToSqr(eye);
        for (Entity o : mc.player.level().getEntities(mc.player, new AABB(eye, to).inflate(1),
                o -> o instanceof PlacedCassetteEntity || o instanceof PhotoFrameEntity)) {
            var at = o.getBoundingBox().inflate(o.getPickRadius()).clip(eye, to);
            if (at.isPresent() && at.get().distanceToSqr(eye) <= limit) return true;
        }
        return false;
    }

    /** Modo ligado: uma mãozinha ao lado da barra de itens. */
    public static final class Overlay implements IGuiOverlay {
        @Override
        public void render(ForgeGui gui, GuiGraphics g, float pt, int width, int height) {
            Minecraft mc = Minecraft.getInstance();
            if (!InteractionMode.on || mc.options.hideGui || mc.player == null || mc.player.isSpectator()) return;
            boolean left = mc.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
            // Do lado contrário ao da mão secundária; com o indicador de ataque ali, um pouco mais longe.
            int gap = mc.options.attackIndicator().get() == net.minecraft.client.AttackIndicatorStatus.HOTBAR ? 28 : 5;
            g.blit(ICON, left ? width / 2 - 91 - gap - 16 : width / 2 + 91 + gap, height - 19, 0, 0, 16, 16, 16, 16);
        }
    }
}
