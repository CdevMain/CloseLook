package br.com.closelook.client.money;

import br.com.closelook.CloseLook;
import br.com.closelook.client.world.WorldBatch;
import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.money.BundleItem;
import br.com.closelook.money.Cash;
import br.com.closelook.money.ChipItem;
import br.com.closelook.money.ExchangerBlock;
import br.com.closelook.money.ExchangerBlockEntity;
import br.com.closelook.money.Money;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/** Dinheiro desenhado: marcas sobre o ícone, montes no chão, a cor do maço e o visor da máquina. */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MoneyClient {
    private static final Map<Money.Mark, ResourceLocation> MARKS = new java.util.EnumMap<>(Money.Mark.class);

    static {
        for (Money.Mark m : Money.Mark.values()) MARKS.put(m, CloseLook.id("textures/entity/money/" + m.name().toLowerCase(java.util.Locale.ROOT) + ".png"));
    }

    private MoneyClient() {
    }

    /** As marcas sobre um ícone desenhado em (x, y). */
    public static void marks(GuiGraphics g, ItemStack s, int x, int y) {
        for (Money.Mark m : Money.Mark.values()) {
            if (!Money.has(s, m)) continue;
            g.pose().pushPose();
            g.pose().translate(0, 0, 160);
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.blit(MARKS.get(m), x, y, 0, 0, 16, 16, 16, 16);
            g.pose().popPose();
        }
    }

    @SubscribeEvent
    public static void onDecorations(RegisterItemDecorationsEvent e) {
        for (Money.Unit u : Money.UNITS) for (Item i : new Item[]{u.item(), u.stack()})
            if (i != null) e.register(i, (g, font, s, x, y) -> {
                marks(g, s, x, y);
                return false;
            });
    }

    private static final Map<Item, Integer> COLORS = new HashMap<>();

    /** Cor média do ícone da nota: o maço fica com a cara dela, seja qual for o desenho do outro mod. */
    private static int color(ItemStack bill) {
        if (bill.isEmpty()) return 0x8FB08A;
        return COLORS.computeIfAbsent(bill.getItem(), i -> {
            var c = Minecraft.getInstance().getItemRenderer().getModel(new ItemStack(i), null, null, 0).getParticleIcon(net.minecraftforge.client.model.data.ModelData.EMPTY).contents();
            long r = 0, g = 0, b = 0, n = 0;
            for (int y = 0; y < c.height(); y++) for (int x = 0; x < c.width(); x++) {
                int p = c.getOriginalImage().getPixelRGBA(x, y);
                if (p >>> 24 < 128) continue;
                r += p & 255;
                g += p >> 8 & 255;
                b += p >> 16 & 255;
                n++;
            }
            return n == 0 ? 0x8FB08A : (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
        });
    }

    @SubscribeEvent
    public static void onColors(RegisterColorHandlersEvent.Item e) {
        e.register((s, layer) -> layer == 0 ? color(BundleItem.bills(s)) | 0xFF000000 : -1, Cash.BUNDLE.get());
    }

    @SubscribeEvent
    public static void onRenderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerBlockEntityRenderer(Cash.EXCHANGER_BE.get(), c -> new Screen(c.getFont()));
    }

    // ------------------------------------------------------------------ no chão

    /** Fichas em colunas; moedas e notas espalhadas, umas por cima das outras. Sempre do mesmo jeito para o mesmo monte. */
    public static void pile(PlacedCassetteEntity e, PoseStack pose, MultiBufferSource buffers, int light) {
        ItemStack s = e.stack();
        var r = net.minecraft.util.RandomSource.create(e.blockPosition().asLong() * 31 + s.getCount());
        boolean chip = s.getItem() instanceof ChipItem, bundle = s.getItem() instanceof BundleItem;
        int n = chip ? Math.min(32, s.getCount()) : Math.min(20, s.getCount() <= 12 ? s.getCount() : 12 + s.getCount() / 8);
        // com shaders nada fica pronto na placa de vídeo: de longe, só o bastante para parecer um monte
        boolean near = br.com.closelook.client.world.Detail.within(e.position(), 12);
        if (!near && !bundle) n = Math.min(n, chip ? 16 : 7);
        float k = bundle ? 0.6f : chip ? 0.22f : 0.3f, thick = k / 16f;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-e.getYRot()));
        for (int i = 0; i < n; i++) {
            pose.pushPose();
            if (bundle) pose.translate(0, 0.001, 0);
            else if (n == 1) pose.translate(0, thick / 2 + 0.002, 0);
            else if (chip) {
                int col = i / 8, level = i % 8;
                pose.translate((col % 2 == 0 ? -0.09 : 0.09) + r.nextFloat() * 0.008, thick * (level + 0.5f) + 0.002, (col < 2 ? -0.09 : 0.09) + r.nextFloat() * 0.008);
            } else {
                double a = r.nextFloat() * Math.PI * 2, d = Math.sqrt(r.nextFloat()) * 0.14;
                pose.translate(Math.cos(a) * d, thick / 2 + 0.002 + i * 0.0045, Math.sin(a) * d);
            }
            pose.mulPose(Axis.YP.rotationDegrees(n == 1 ? 0 : r.nextFloat() * 360));
            if (!bundle) pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.scale(k, k, k);
            if (bundle) pose.translate(0, 0.5, 0);
            Minecraft.getInstance().getItemRenderer().renderStatic(s, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, e.level(), 0);
            if (!bundle && near) for (Money.Mark m : Money.Mark.values()) if (Money.has(s, m)) mark(m, pose, buffers, light);
            pose.popPose();
        }
        pose.popPose();
    }

    /** A marca um tiquinho acima da face de cima (a pose já está deitada: "para cima" é -z). */
    private static void mark(Money.Mark m, PoseStack pose, MultiBufferSource buffers, int light) {
        var vc = WorldBatch.buffer(WorldBatch.OVER, buffers, RenderType.entityTranslucent(MARKS.get(m)));
        var mat = pose.last().pose();
        var n = pose.last().normal();
        float z = -0.5f / 16 - 0.012f - m.ordinal() * 0.004f;
        float[][] v = {{-0.5f, 0.5f, 0, 0}, {0.5f, 0.5f, 1, 0}, {0.5f, -0.5f, 1, 1}, {-0.5f, -0.5f, 0, 1}};
        for (float[] p : v)
            vc.vertex(mat, p[0], p[1], z).color(255, 255, 255, 255).uv(p[2], p[3]).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
    }

    // ------------------------------------------------------------------ máquina

    /** O visor: quanto há lá dentro e para onde vai. */
    private record Screen(Font font) implements BlockEntityRenderer<ExchangerBlockEntity> {
        @Override
        public int getViewDistance() {
            return 12;
        }

        @Override
        public void render(ExchangerBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            String top = be.money() > 0 ? Money.text(be.money()) : be.chips() > 0 ? Money.text(be.chips()) : be.ready() ? "OK" : "0,00";
            pose.pushPose();
            pose.translate(0.5, 0, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(180 - be.getBlockState().getValue(ExchangerBlock.FACING).toYRot()));
            pose.translate(0, 9.35 / 16, -7.07 / 16);
            pose.mulPose(Axis.YP.rotationDegrees(180));
            float k = Math.min(0.0105f, 0.5f / Math.max(1, font.width(top)));
            pose.scale(k, -k, k);
            font.drawInBatch(top, -font.width(top) / 2f, -4, be.ready() ? 0xFF8CF08C : 0xFFF2C230, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, 0xF000F0);
            pose.popPose();
        }
    }
}
