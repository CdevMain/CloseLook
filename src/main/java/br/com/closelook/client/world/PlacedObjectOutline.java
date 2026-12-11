package br.com.closelook.client.world;

import br.com.closelook.CloseLook;
import br.com.closelook.entity.DocumentPileEntity;
import br.com.closelook.entity.PhotoFrameEntity;
import br.com.closelook.entity.PlacedCassetteEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Contorno de seleção dos objetos do mod no chão e na mesa (copos, xícaras, taças, frascos, tubos, fitas, lápis,
 * pilhas de papéis, porta-retratos e molduras): o mesmo traço branco usado nos papéis da parede.
 */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PlacedObjectOutline {
    private static final int R = 255, G = 255, B = 255, A = 230;

    private PlacedObjectOutline() {
    }

    @SubscribeEvent
    public static void onHighlight(RenderHighlightEvent.Entity event) {
        Entity e = event.getTarget().getEntity();
        if (!(e instanceof PlacedCassetteEntity) && !(e instanceof DocumentPileEntity) && !(e instanceof PhotoFrameEntity)) return;
        Vec3 cam = event.getCamera().getPosition();
        float pt = event.getPartialTick();
        Vec3 lerp = new Vec3(e.xo + (e.getX() - e.xo) * pt - e.getX(), e.yo + (e.getY() - e.yo) * pt - e.getY(),
                e.zo + (e.getZ() - e.zo) * pt - e.getZ());
        VertexConsumer vc = event.getMultiBufferSource().getBuffer(RenderType.lines());
        PoseStack pose = event.getPoseStack();
        if (e instanceof PhotoFrameEntity f && f.isWall()) {
            // Moldura de parede: retângulo no plano da parede, como os papéis.
            Vec3[] c = f.quad();
            Vec3 n = c[1].subtract(c[0]).cross(c[3].subtract(c[0])).normalize().scale(-0.004);
            for (int i = 0; i < 4; i++) line(pose, vc, c[i].add(n).subtract(cam), c[(i + 1) % 4].add(n).subtract(cam));
            return;
        }
        if (e instanceof DocumentPileEntity pile) {
            // Papéis no chão: contorno em volta da folha olhada, como na parede.
            var mc = net.minecraft.client.Minecraft.getInstance();
            var sheets = pile.display();
            if (mc.player == null || sheets.isEmpty()) return;
            Vec3 origin = pile.position().add(lerp);
            int i = br.com.closelook.world.PileLayout.pick(mc.player.getEyePosition(pt), mc.player.getViewVector(pt), origin, pile.getYRot(), sheets, 8);
            if (i < 0) i = sheets.size() - 1;
            Vec3[] c = br.com.closelook.world.PileLayout.corners(origin, pile.getYRot(), sheets, i, 0.01f);
            for (int k = 0; k < 4; k++) line(pose, vc, c[k].add(0, 0.004, 0).subtract(cam), c[(k + 1) % 4].add(0, 0.004, 0).subtract(cam));
            return;
        }
        AABB b = e.getBoundingBox().inflate(0.01).move(lerp).move(-cam.x, -cam.y, -cam.z);
        Vec3[] p = {new Vec3(b.minX, b.minY, b.minZ), new Vec3(b.maxX, b.minY, b.minZ), new Vec3(b.maxX, b.minY, b.maxZ),
                new Vec3(b.minX, b.minY, b.maxZ), new Vec3(b.minX, b.maxY, b.minZ), new Vec3(b.maxX, b.maxY, b.minZ),
                new Vec3(b.maxX, b.maxY, b.maxZ), new Vec3(b.minX, b.maxY, b.maxZ)};
        for (int i = 0; i < 4; i++) {
            line(pose, vc, p[i], p[(i + 1) % 4]);
            line(pose, vc, p[4 + i], p[4 + (i + 1) % 4]);
            line(pose, vc, p[i], p[4 + i]);
        }
    }

    private static void line(PoseStack pose, VertexConsumer vc, Vec3 a, Vec3 b) {
        Vec3 d = b.subtract(a).normalize();
        var m = pose.last();
        vc.vertex(m.pose(), (float) a.x, (float) a.y, (float) a.z).color(R, G, B, A).normal(m.normal(), (float) d.x, (float) d.y, (float) d.z).endVertex();
        vc.vertex(m.pose(), (float) b.x, (float) b.y, (float) b.z).color(R, G, B, A).normal(m.normal(), (float) d.x, (float) d.y, (float) d.z).endVertex();
    }
}
