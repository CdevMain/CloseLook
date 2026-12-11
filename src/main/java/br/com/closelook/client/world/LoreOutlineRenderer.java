package br.com.closelook.client.world;

import br.com.closelook.CloseLook;
import br.com.closelook.core.LoreManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Contorno dos objetos de lore caídos no mundo, na cor configurada pela DM (o item carrega a cor e se o
 * contorno está ligado). Só itens próximos são desenhados.
 */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LoreOutlineRenderer {
    private static final double RANGE = 32;

    private LoreOutlineRenderer() {
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (!br.com.closelook.config.CloseLookConfig.loreOutlines() || !br.com.closelook.config.CloseLookConfig.visualEffects()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Vec3 cam = event.getCamera().getPosition();
        AABB area = mc.player.getBoundingBox().inflate(RANGE);
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer lines = null;
        float partial = event.getPartialTick();
        for (ItemEntity e : mc.level.getEntitiesOfClass(ItemEntity.class, area, e -> LoreManager.outlineOf(e.getItem()))) {
            if (lines == null) lines = buffers.getBuffer(RenderType.lines());
            int c = LoreManager.colorOf(e.getItem());
            float r = ((c >> 16) & 0xFF) / 255f, g = ((c >> 8) & 0xFF) / 255f, b = (c & 0xFF) / 255f;
            double x = e.xo + (e.getX() - e.xo) * partial, y = e.yo + (e.getY() - e.yo) * partial, z = e.zo + (e.getZ() - e.zo) * partial;
            // Mesma flutuação do desenho do item, para o contorno acompanhar.
            float bob = (float) Math.sin((e.getAge() + partial) / 10.0F + e.bobOffs) * 0.1F + 0.1F;
            AABB box = new AABB(x - 0.18, y + bob, z - 0.18, x + 0.18, y + bob + 0.36, z + 0.18).move(-cam.x, -cam.y, -cam.z);
            LevelRenderer.renderLineBox(pose, lines, box, r, g, b, 1f);
        }
        if (lines != null) buffers.endBatch(RenderType.lines());
    }
}
