package br.com.closelook.client.book;

import br.com.closelook.CloseLook;
import br.com.closelook.block.BookShelfBlock;
import br.com.closelook.block.BookShelfBlockEntity;
import br.com.closelook.block.ShelfLayout;
import br.com.closelook.client.world.Detail;
import br.com.closelook.client.world.StaticMeshes;
import br.com.closelook.item.RealBookItem;
import br.com.closelook.world.ShelfBooks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** A estante no cliente: os livros em pé, o da mira puxado para a frente com contorno, e o nome dele na tela. */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BookShelfView implements BlockEntityRenderer<BookShelfBlockEntity> {
    private static final float PULL = 1.1f;

    /** Leva a pose (no meio do bloco, frente para o norte) até o centro do livro, já inclinado. */
    private static void move(PoseStack pose, ShelfLayout.Place p, int slot, float pulled) {
        pose.translate((15 - p.x()) / 16f - 0.5f, (BookShelfBlock.FLOOR[slot / BookShelfBlock.COLUMNS] + p.y()) / 16f,
                (BookShelfBlock.FRONT + 0.6f - pulled + p.depth() / 2) / 16f - 0.5f);
        if (p.angle() != 0) pose.mulPose(Axis.ZP.rotationDegrees(-p.angle()));
    }

    private static boolean putting() {
        var p = Minecraft.getInstance().player;
        return p != null && ShelfBooks.accepts(p.getMainHandItem());
    }

    private record Aim(BookShelfBlockEntity shelf, BlockState state, int slot) {
        ItemStack book() {
            return shelf.book(slot);
        }
    }

    private static Aim aim() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        if (!(mc.level.getBlockEntity(hit.getBlockPos()) instanceof BookShelfBlockEntity shelf)) return null;
        BlockState s = shelf.getBlockState();
        int slot = shelf.aimed(s, hit, putting());
        return slot < 0 ? null : new Aim(shelf, s, slot);
    }

    @Override
    public int getViewDistance() {
        return 48;
    }

    /**
     * Todos os livros de uma textura por vez (trocar de textura a cada livro é o que pesa). De longe, sem letras nem
     * miolo; a capa, só quando o lugar ao lado está vazio; e por trás da estante não se desenha nada.
     */
    @Override
    public void render(BookShelfBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Direction f = be.getBlockState().getValue(BookShelfBlock.FACING);
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(Vec3.atCenterOf(be.getBlockPos()));
        if (eye.x * f.getStepX() + eye.z * f.getStepZ() < -0.05) return;
        boolean near = Detail.within(be.getBlockPos(), 10), mid = near || Detail.within(be.getBlockPos(), 20);
        int aimed = near ? aimedSlot(be) : -1, books = f.ordinal();
        boolean still = aimed < 0 || be.book(aimed).isEmpty();
        for (int i = 0; i < BookShelfBlock.SLOTS; i++) {
            books = books * 31 + System.identityHashCode(be.book(i));
            still &= be.pulled[i] == 0;
        }
        // parada, a estante inteira já está pronta; com um livro sendo puxado, desenha do jeito comum
        if (!still) StaticMeshes.moving(be);
        else if (StaticMeshes.submit(pose, be, light, be, null, books, (p, b, l) -> draw(be, f, p, b, l, overlay, true, true, -1))) return;
        draw(be, f, pose, buffers, light, overlay, near, mid, aimed);
    }

    private static void draw(BookShelfBlockEntity be, Direction f, PoseStack pose, MultiBufferSource buffers, int light, int overlay, boolean near, boolean mid, int aimed) {
        long now = net.minecraft.Util.getMillis();
        float step = Math.min(1, (now - be.pulledAt) / 90f);
        be.pulledAt = now;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - f.toYRot()));
        for (int i = 0; i < BookShelfBlock.SLOTS; i++) {
            float want = i == aimed && !be.book(i).isEmpty() ? PULL : 0;
            be.pulled[i] += (want - be.pulled[i]) * step;
            if (Math.abs(want - be.pulled[i]) < 0.01f) be.pulled[i] = want;
        }
        for (int pass = 0; pass < (near ? 4 : mid ? 3 : 1); pass++)
            for (int i = 0; i < BookShelfBlock.SLOTS; i++) {
                ItemStack s = be.book(i);
                if (s.isEmpty() || pass == 2 && !faceShown(be, i)) continue;
                pose.pushPose();
                ShelfLayout.Place p = be.layout()[i];
                move(pose, p, i, be.pulled[i]);
                pose.mulPose(Axis.YP.rotationDegrees(-90));
                float scale = p.height() / 16f / BookModel.HEIGHT;
                pose.scale(scale, scale, p.thickness() / 16f / BookModel.thickness(s));
                switch (pass) {
                    case 0 -> {
                        if (near && be.pulled[i] > 0) BookModel.body(s, pose, buffers, light, overlay);
                        else if (near) BookModel.shelvedBody(s, pose, buffers, light, overlay);
                        else BookModel.block(s, pose, buffers, light, overlay);
                    }
                    case 1 -> {
                        if (be.pulled[i] > 0) BookModel.pages(s, pose, buffers, light, overlay);
                        else if (near) BookModel.shelvedPages(s, pose, buffers, light, overlay);
                    }
                    case 2 -> BookModel.front(s, pose, buffers, light, overlay);
                    default -> BookModel.spine(s, pose, buffers, light);
                }
                pose.popPose();
            }
        pose.popPose();
    }

    /** A capa está à vista: o vizinho do lado dela não existe, ou o livro foi puxado para fora da fila. */
    private static boolean faceShown(BookShelfBlockEntity be, int i) {
        boolean last = i % BookShelfBlock.COLUMNS == BookShelfBlock.COLUMNS - 1;
        ShelfLayout.Place me = be.layout()[i], next = last ? null : be.layout()[i + 1];
        return next == null || next.angle() != me.angle() || next.height() + 0.2f < me.height() || be.pulled[i] > 0.05f;
    }

    private static int aimedSlot(BookShelfBlockEntity be) {
        if (!(Minecraft.getInstance().hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !hit.getBlockPos().equals(be.getBlockPos())) return -1;
        return putting() ? -1 : be.aimed(be.getBlockState(), hit, false);
    }

    /** No lugar do contorno do bloco, o do livro que vai sair (ou do lugar onde o da mão vai entrar). */
    @SubscribeEvent
    public static void onHighlight(RenderHighlightEvent.Block event) {
        Aim a = aim();
        Minecraft mc = Minecraft.getInstance();
        if (a == null || mc.player == null) return;
        ItemStack s = a.book(), held = mc.player.getMainHandItem();
        ShelfLayout.Place p = s.isEmpty() ? a.shelf.preview(a.slot, held) : a.shelf.layout()[a.slot];
        if (p == null) return;
        Vec3 cam = event.getCamera().getPosition();
        var pos = a.shelf.getBlockPos();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(pos.getX() + 0.5 - cam.x, pos.getY() - cam.y, pos.getZ() + 0.5 - cam.z);
        pose.mulPose(Axis.YP.rotationDegrees(180 - a.state.getValue(BookShelfBlock.FACING).toYRot()));
        move(pose, p, a.slot, s.isEmpty() ? 0 : a.shelf.pulled[a.slot]);
        double x = p.thickness() / 32 + 0.006, y = p.height() / 32 + 0.006, z = p.depth() / 32 + 0.006;
        LevelRenderer.renderLineBox(pose, event.getMultiBufferSource().getBuffer(RenderType.lines()), new AABB(-x, -y, -z, x, y, z), 1f, 1f, 1f, s.isEmpty() ? 0.45f : 0.95f);
        pose.popPose();
        event.setCanceled(true);
    }

    /** Nome, autor e o que o clique faz. */
    public static final class Overlay implements IGuiOverlay {
        @Override
        public void render(ForgeGui gui, GuiGraphics g, float pt, int width, int height) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.options.hideGui || mc.screen != null || mc.player == null) return;
            Aim a = aim();
            if (a == null) return;
            ItemStack s = a.book();
            boolean putting = putting();
            List<FormattedCharSequence> lines = new ArrayList<>();
            if (!s.isEmpty()) {
                lines.addAll(mc.font.split(s.getHoverName(), 190));
                String by = RealBookItem.author(s);
                if (!by.isEmpty()) lines.addAll(mc.font.split(Component.literal(by).withStyle(ChatFormatting.GRAY), 190));
            }
            lines.add(Component.translatable(putting ? "closelook.shelf.put" : "closelook.shelf.take").withStyle(st -> st.withColor(0xC9A86A)).getVisualOrderText());
            int w = 0;
            for (var l : lines) w = Math.max(w, mc.font.width(l));
            int x = width / 2 - w / 2, y = height - 68 - lines.size() * 10;
            g.fill(x - 5, y - 4, x + w + 5, y + lines.size() * 10 + 2, 0xB014100C);
            g.fill(x - 5, y - 4, x - 3, y + lines.size() * 10 + 2, 0xFF000000 | (s.isEmpty() ? 0x8A6A3E : BookLook.color(s)));
            for (var l : lines) {
                g.drawString(mc.font, l, width / 2 - mc.font.width(l) / 2, y, 0xFFFFF3D6, false);
                y += 10;
            }
        }
    }
}
