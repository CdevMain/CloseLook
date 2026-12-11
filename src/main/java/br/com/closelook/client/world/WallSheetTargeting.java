package br.com.closelook.client.world;

import br.com.closelook.CloseLook;
import br.com.closelook.entity.WallDocumentEntity;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SOpenWallSheet;
import br.com.closelook.world.WallLayout;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Papel olhado na parede: contorno branco exatamente em volta do papel (não da hitbox) e clique abre aquele papel.
 * Só vale para papéis na parede. Sem papel identificado, o clique segue o caminho normal (abre o da frente).
 */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class WallSheetTargeting {
    private WallSheetTargeting() {
    }

    private record Target(WallDocumentEntity entity, int index, CompoundTag sheet, List<CompoundTag> all) {
    }

    @Nullable
    private static Target target() {
        Minecraft mc = Minecraft.getInstance();
        HitResult hit = mc.hitResult;
        if (mc.player == null || !(hit instanceof EntityHitResult eh) || !(eh.getEntity() instanceof WallDocumentEntity wall)) return null;
        List<CompoundTag> sheets = wall.displays();
        if (sheets.isEmpty()) return null;
        List<float[]> sizes = new ArrayList<>();
        for (CompoundTag s : sheets) sizes.add(WallLayout.halfSize(s));
        Vec3 eye = mc.player.getEyePosition(1f), dir = mc.player.getViewVector(1f);
        int i = WallLayout.pick(eye, dir, wall.position(), wall.getYRot(), sheets, sizes, 8.0);
        return i < 0 ? null : new Target(wall, i, sheets.get(i), sheets);
    }

    @SubscribeEvent
    public static void onHighlight(RenderHighlightEvent.Entity event) {
        if (!(event.getTarget().getEntity() instanceof WallDocumentEntity)) return;
        Target t = target();
        if (t == null) return;
        float[] hs = WallLayout.halfSize(t.sheet());
        Vec3[] c = WallLayout.corners(t.entity().position(), t.entity().getYRot(), t.all(), t.index(), hs[0] + 0.01f, hs[1] + 0.01f);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        VertexConsumer vc = event.getMultiBufferSource().getBuffer(RenderType.lines());
        // Contorno um pouco à frente do papel para não piscar com ele.
        Vec3 n = c[1].subtract(c[0]).cross(c[3].subtract(c[0])).normalize().scale(-0.004);
        for (int i = 0; i < 4; i++) {
            Vec3 a = c[i].add(n).subtract(cam), b = c[(i + 1) % 4].add(n).subtract(cam);
            Vec3 d = b.subtract(a).normalize();
            var m = pose.last();
            vc.vertex(m.pose(), (float) a.x, (float) a.y, (float) a.z).color(255, 255, 255, 230).normal(m.normal(), (float) d.x, (float) d.y, (float) d.z).endVertex();
            vc.vertex(m.pose(), (float) b.x, (float) b.y, (float) b.z).color(255, 255, 255, 230).normal(m.normal(), (float) d.x, (float) d.y, (float) d.z).endVertex();
        }
    }

    @SubscribeEvent
    public static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        Minecraft mc = Minecraft.getInstance();
        // Com documento na mão, o clique prende mais um papel (servidor).
        if (mc.player == null || br.com.closelook.item.DocumentItem.isDocument(mc.player.getMainHandItem())) return;
        Target t = target();
        if (t == null || !t.sheet().hasUUID("doc")) return;
        NetworkHandler.sendToServer(new C2SOpenWallSheet(t.entity().getUUID(), t.sheet().getUUID("doc")));
        event.setSwingHand(true);
        event.setCanceled(true);
    }
}
