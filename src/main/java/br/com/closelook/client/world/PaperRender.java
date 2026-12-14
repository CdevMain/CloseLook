package br.com.closelook.client.world;

import br.com.closelook.CloseLook;
import br.com.closelook.client.document.ClientImages;
import br.com.closelook.document.DocumentType;
import br.com.closelook.network.DocContext;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.List;
import java.util.UUID;

/**
 * Desenho de um papel no mundo, no plano XY e com a frente voltada para -Z. Tamanho por tipo, textura
 * por tipo e variação; fotografias mostram a imagem real quando ela já chegou do servidor.
 */
public final class PaperRender {
    private static final int INK = 0x2A2622;

    private PaperRender() {
    }

    public static DocumentType type(CompoundTag sheet) {
        DocumentType t = DocumentType.byName(sheet.getString("type"));
        return t == null ? DocumentType.CUSTOM : t;
    }

    /** Largura e altura em blocos. */
    public static float[] size(DocumentType t) {
        return switch (t) {
            case SMALL_NOTE -> new float[]{0.34f, 0.34f};
            case TORN_PAGE -> new float[]{0.44f, 0.56f};
            case PHOTO -> new float[]{0.42f, 0.49f};
            case BOOK -> new float[]{0.4f, 0.53f};
            default -> new float[]{0.48f, 0.64f};
        };
    }

    public static ResourceLocation texture(DocumentType t, int variant) {
        return TEXTURES[t.ordinal() * 2 + (variant & 1)];
    }

    private static final ResourceLocation[] TEXTURES = new ResourceLocation[DocumentType.values().length * 2];

    static {
        for (DocumentType t : DocumentType.values())
            for (int i = 0; i < 2; i++) TEXTURES[t.ordinal() * 2 + i] = CloseLook.id("textures/entity/paper/" + t.name().toLowerCase() + "_" + i + ".png");
    }

    /** Títulos já quebrados em linhas (quebrar o texto a cada quadro custava mais que desenhá-lo). */
    private static final java.util.Map<String, List<FormattedCharSequence>> LINES = new java.util.LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<String, List<FormattedCharSequence>> e) {
            return size() > 256;
        }
    };

    private static void quad(PoseStack pose, VertexConsumer vc, float x0, float y0, float x1, float y1, float z, int light,
                             float u0, float v0, float u1, float v1) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        // Vista de -Z: o x negativo fica à direita de quem olha, por isso u é invertido.
        vc.vertex(m, x0, y0, z).color(255, 255, 255, 255).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
        vc.vertex(m, x0, y1, z).color(255, 255, 255, 255).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
        vc.vertex(m, x1, y1, z).color(255, 255, 255, 255).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
        vc.vertex(m, x1, y0, z).color(255, 255, 255, 255).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
    }

    /**
     * Desenha o papel centrado na origem. {@code holder} é a entidade (parede ou pilha) usada como
     * contexto para pedir a imagem de uma fotografia; {@code withTitle} escreve o título no papel.
     */
    public static void draw(PoseStack pose, MultiBufferSource buffers, int light, CompoundTag sheet, UUID holder, float scale,
                            boolean withTitle) {
        String rawType = sheet.getString("type");
        if (rawType.startsWith("LETTER")) {
            drawLetter(pose, buffers, light, sheet, scale);
            return;
        }
        DocumentType t = type(sheet);
        int notes = sheet.getByte("notes");
        if (t == DocumentType.SMALL_NOTE && notes > 1) {
            drawNoteGroup(pose, buffers, light, sheet, notes, scale);
            return;
        }
        float[] s = size(t);
        float w = s[0] * scale / 2, h = s[1] * scale / 2;
        int seed = sheet.getInt("seed");
        // Variações de textura (seed) mantêm a pilha com aparência de papéis diferentes
        VertexConsumer vc = WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entityCutoutNoCull(texture(t, seed >>> 3)));
        quad(pose, vc, -w, -h, w, h, 0, light, 0, 0, 1, 1);

        String image = sheet.getString("image");
        if (t == DocumentType.PHOTO && !image.isEmpty() && sheet.hasUUID("doc")) {
            ClientImages.Entry e = ClientImages.get(image, DocContext.world(holder, sheet.getUUID("doc")));
            if (e.state == ClientImages.State.READY && e.texture != null) {
                float iw = w * 2 * (14f / 18f), ih = h * 2 * (14f / 21f);
                float aspect = e.height == 0 ? 1 : (float) e.width / e.height;
                if (sheet.getBoolean("fill")) {
                    // Moldura: a foto preenche a janela inteira, no recorte escolhido (ou centralizado).
                    float[] c = sheet.contains("crop") ? readCrop(sheet) : null;
                    if (c == null) c = centeredCrop(aspect, iw / ih);
                    float cy = h - h * 2 * (2f / 21f) - ih / 2;
                    VertexConsumer img = WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entityCutoutNoCull(e.texture));
                    quad(pose, img, -iw / 2, cy - ih / 2, iw / 2, cy + ih / 2, -0.002f, light, c[0], c[1], c[2], c[3]);
                    return;
                }
                // Mantém a proporção da imagem dentro da área da foto
                float fw = iw, fh = iw / aspect;
                if (fh > ih) {
                    fh = ih;
                    fw = ih * aspect;
                }
                float cy = h - h * 2 * (2f / 21f) - ih / 2;
                VertexConsumer img = WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entityCutoutNoCull(e.texture));
                quad(pose, img, -fw / 2, cy - fh / 2, fw / 2, cy + fh / 2, -0.002f, light, 0, 0, 1, 1);
            }
        }
        // Laudo: o título vem logo abaixo da faixa timbrada, sem cobri-la.
        if (withTitle && t != DocumentType.PHOTO && t != DocumentType.BOOK)
            drawTitle(pose, buffers, light, sheet.getString("title"), w, h, t == DocumentType.LAB_REPORT ? h * 2 * 7.5f / 32f : 0);
    }

    /** Grupo de notas: as notas lado a lado (2 em linha; 3 ou 4 em grade 2x2), cada uma levemente torta. */
    private static void drawNoteGroup(PoseStack pose, MultiBufferSource buffers, int light, CompoundTag sheet, int notes, float scale) {
        float[] one = size(DocumentType.SMALL_NOTE);
        float w = one[0] * scale / 2 * 0.9f, h = one[1] * scale / 2 * 0.9f;
        int seed = sheet.getInt("seed");
        int rows = notes > 2 ? 2 : 1;
        float gap = 0.28f * scale / 2 * 1.1f + w * 0.1f;
        for (int i = 0; i < Math.min(4, notes); i++) {
            int col = i % 2, row = i / 2;
            float cx = (col == 0 ? 1 : -1) * gap;
            float cy = rows == 1 ? 0 : (row == 0 ? gap : -gap);
            pose.pushPose();
            pose.translate(cx, cy, -0.001f * i);
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees((((seed >>> (i * 4)) & 0xF) / 15f - 0.5f) * 8f));
            VertexConsumer vc = WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entityCutoutNoCull(texture(DocumentType.SMALL_NOTE, (seed >>> 3) + i)));
            quad(pose, vc, -w, -h, w, h, 0, light, 0, 0, 1, 1);
            pose.popPose();
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v, int light,
                               float nx, float ny, float nz) {
        vc.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }

    /**
     * Livro com volume: capa (a textura do livro) em z = 0, contracapa em z = espessura e as quatro laterais
     * com a faixa da borda da textura. Com a rotação usada no chão, z positivo aponta para baixo.
     */
    public static void drawBook(PoseStack pose, MultiBufferSource buffers, int light, CompoundTag sheet, UUID holder, float scale,
                                float thickness) {
        draw(pose, buffers, light, sheet, holder, scale, false);
        DocumentType t = type(sheet);
        float[] s = size(t);
        float w = s[0] * scale / 2, h = s[1] * scale / 2, d = thickness;
        VertexConsumer vc = WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entityCutoutNoCull(texture(t, sheet.getInt("seed") >>> 3)));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        // contracapa
        quad(pose, vc, -w, -h, w, h, d, light, 0, 0, 1, 1);
        float e = 1f / 32f; // faixa da borda da textura usada nas laterais
        // laterais: x = ±w e y = ±h, de z = 0 a z = d
        vertex(vc, m, n, w, -h, 0, 0, 1, light, 1, 0, 0);
        vertex(vc, m, n, w, h, 0, 0, 0, light, 1, 0, 0);
        vertex(vc, m, n, w, h, d, e, 0, light, 1, 0, 0);
        vertex(vc, m, n, w, -h, d, e, 1, light, 1, 0, 0);
        vertex(vc, m, n, -w, -h, d, 1 - e, 1, light, -1, 0, 0);
        vertex(vc, m, n, -w, h, d, 1 - e, 0, light, -1, 0, 0);
        vertex(vc, m, n, -w, h, 0, 1, 0, light, -1, 0, 0);
        vertex(vc, m, n, -w, -h, 0, 1, 1, light, -1, 0, 0);
        vertex(vc, m, n, -w, h, 0, 1, 0, light, 0, 1, 0);
        vertex(vc, m, n, -w, h, d, 1, e, light, 0, 1, 0);
        vertex(vc, m, n, w, h, d, 0, e, light, 0, 1, 0);
        vertex(vc, m, n, w, h, 0, 0, 0, light, 0, 1, 0);
        vertex(vc, m, n, w, -h, 0, 0, 1, light, 0, -1, 0);
        vertex(vc, m, n, w, -h, d, 0, 1 - e, light, 0, -1, 0);
        vertex(vc, m, n, -w, -h, d, 1, 1 - e, light, 0, -1, 0);
        vertex(vc, m, n, -w, -h, 0, 1, 1, light, 0, -1, 0);
    }

    private static final ResourceLocation L_CLOSED = CloseLook.id("textures/entity/letter/closed.png"),
            L_HEART = CloseLook.id("textures/entity/letter/heart.png"), L_FIRE = CloseLook.id("textures/entity/letter/fire.png"),
            L_SEAL = CloseLook.id("textures/entity/letter/seal.png"), L_BROKEN = CloseLook.id("textures/entity/letter/seal_broken.png"),
            L_STAMP = CloseLook.id("textures/entity/letter/stamp.png"), L_OPEN = CloseLook.id("textures/gui/letter_open.png"),
            L_OPEN_HEART = CloseLook.id("textures/gui/letter_open_heart.png"), L_OPEN_FIRE = CloseLook.id("textures/gui/letter_open_fire.png"),
            L_OPEN_BROKEN = CloseLook.id("textures/gui/letter_open_seal_broken.png");

    private static void tinted(PoseStack pose, MultiBufferSource buffers, ResourceLocation tex, float w, float h, float z, int light, int rgb) {
        VertexConsumer vc = WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entityCutoutNoCull(tex));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        vc.vertex(m, -w, -h, z).color(r, g, b, 255).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
        vc.vertex(m, -w, h, z).color(r, g, b, 255).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
        vc.vertex(m, w, h, z).color(r, g, b, 255).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
        vc.vertex(m, w, -h, z).color(r, g, b, 255).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, -1).endVertex();
    }

    /** Carta no mundo: fechada (envelope com lacre e carimbo) ou aberta (aba levantada), na cor dela. */
    private static void drawLetter(PoseStack pose, MultiBufferSource buffers, int light, CompoundTag sheet, float scale) {
        String type = sheet.getString("type");
        boolean open = "LETTER_OPEN".equals(type);
        CompoundTag look = sheet.getCompound("letter");
        float[] s = br.com.closelook.world.WallLayout.size(type, 0);
        float w = s[0] * scale / 2, h = s[1] * scale / 2;
        int color = look.contains("color") ? look.getInt("color") : 0xFFFFFF;
        int style = look.getByte("style"), seal = look.getByte("seal");
        tinted(pose, buffers, open ? L_OPEN : L_CLOSED, w, h, 0, light, color);
        if (style == 1) tinted(pose, buffers, open ? L_OPEN_HEART : L_HEART, w, h, -0.001f, light, 0xFFFFFF);
        if (style == 2) tinted(pose, buffers, open ? L_OPEN_FIRE : L_FIRE, w, h, -0.001f, light, 0xFFFFFF);
        if (open) {
            if (seal != 0) tinted(pose, buffers, L_OPEN_BROKEN, w, h, -0.002f, light, 0xFFFFFF);
            return;
        }
        if (seal == 1) tinted(pose, buffers, L_SEAL, w, h, -0.002f, light, 0xFFFFFF);
        if (seal == 2) tinted(pose, buffers, L_BROKEN, w, h, -0.002f, light, 0xFFFFFF);
        if (look.contains("stamp")) tinted(pose, buffers, L_STAMP, w, h, -0.002f, light, look.getCompound("stamp").getInt("color"));
    }

    /** Carta no chão: o envelope por cima e as laterais com 1 pixel de altura, na cor dela (um pouco mais escura). */
    public static void drawLetterBox(PoseStack pose, MultiBufferSource buffers, int light, CompoundTag sheet, float scale, float d) {
        drawLetter(pose, buffers, light, sheet, scale);
        CompoundTag look = sheet.getCompound("letter");
        int c = look.contains("color") ? look.getInt("color") : 0xFFFFFF;
        int r = (int) (((c >> 16) & 255) * 0.82f), g = (int) (((c >> 8) & 255) * 0.82f), b = (int) ((c & 255) * 0.82f);
        float[] s = br.com.closelook.world.WallLayout.size(sheet.getString("type"), 0);
        float w = s[0] * scale / 2, h = s[1] * scale / 2;
        VertexConsumer vc = WorldBatch.buffer(WorldBatch.OPAQUE, buffers, RenderType.entityCutoutNoCull(L_CLOSED));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float u = 0.3f, v = 0.85f; // um ponto do papel do envelope
        float[][] sides = {{w, -h, w, h, 1, 0}, {-w, h, -w, -h, -1, 0}, {-w, h, w, h, 0, 1}, {w, -h, -w, -h, 0, -1}};
        for (float[] e : sides) {
            vc.vertex(m, e[0], e[1], 0).color(r, g, b, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, e[4], e[5], 0).endVertex();
            vc.vertex(m, e[2], e[3], 0).color(r, g, b, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, e[4], e[5], 0).endVertex();
            vc.vertex(m, e[2], e[3], d).color(r, g, b, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, e[4], e[5], 0).endVertex();
            vc.vertex(m, e[0], e[1], d).color(r, g, b, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, e[4], e[5], 0).endVertex();
        }
    }

    /** Proporção (largura / altura) da janela da fotografia — a mesma do recorte na moldura. */
    public static float photoAspect() {
        float[] s = size(DocumentType.PHOTO);
        return (s[0] * 14f / 18f) / (s[1] * 14f / 21f);
    }

    /** Maior recorte centralizado da imagem (proporção {@code aspect}) com a proporção {@code window}. */
    public static float[] centeredCrop(float aspect, float window) {
        if (aspect > window) {
            float span = window / aspect;
            return new float[]{(1 - span) / 2, 0, (1 + span) / 2, 1};
        }
        float span = aspect / window;
        return new float[]{0, (1 - span) / 2, 1, (1 + span) / 2};
    }

    private static float[] readCrop(CompoundTag sheet) {
        var l = sheet.getList("crop", net.minecraft.nbt.Tag.TAG_FLOAT);
        return l.size() == 4 ? new float[]{l.getFloat(0), l.getFloat(1), l.getFloat(2), l.getFloat(3)} : null;
    }

    private static void drawTitle(PoseStack pose, MultiBufferSource buffers, int light, String title, float w, float h, float top) {
        if (title.isEmpty()) return;
        buffers = WorldBatch.layer(WorldBatch.TEXT, buffers);
        Font font = Minecraft.getInstance().font;
        if (top > 0) {
            drawBandTitle(pose, buffers, light, font, title, w, h);
            return;
        }
        float textScale = 0.0045f;
        float margin = 0.04f;
        int maxPx = (int) ((w * 2 - margin * 2) / textScale);
        List<FormattedCharSequence> lines = LINES.computeIfAbsent(maxPx + "|" + title, k -> font.split(Component.literal(title), Math.max(10, maxPx)));
        pose.pushPose();
        // A fonte desenha virada para +Z; o papel olha para -Z.
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180));
        pose.translate(-w + margin, h - margin, 0.003f);
        pose.scale(textScale, -textScale, textScale);
        for (int i = 0; i < Math.min(3, lines.size()); i++)
            font.drawInBatch(lines.get(i), 0, i * 10, INK, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        pose.popPose();
    }

    /** Laudo: o nome e o código dentro da faixa azul do papel timbrado, à direita do ícone, em letra clara. */
    private static void drawBandTitle(PoseStack pose, MultiBufferSource buffers, int light, Font font, String title, float w, float h) {
        int cut = title.lastIndexOf(' ');
        String name = cut > 0 ? title.substring(0, cut) : title, code = cut > 0 ? title.substring(cut + 1) : "";
        float textScale = 0.0034f;
        float left = w * 2 * (4.6f / 24f), right = 0.03f;
        int maxPx = (int) ((w * 2 - left - right) / textScale);
        pose.pushPose();
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180));
        // faixa azul: linhas 1 a 4 da textura de 32 (ícone até a coluna 4 de 24)
        pose.translate(-w + left, h - h * 2 * (1.25f / 32f), 0.003f);
        pose.scale(textScale, -textScale, textScale);
        font.drawInBatch(CloseLookText.line(font, name, maxPx), 0, 0, 0xFFEAF6F4, false,
                pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        if (!code.isEmpty())
            font.drawInBatch(CloseLookText.line(font, code, maxPx), 0, 10, 0xFFBFE3DF, false,
                    pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        pose.popPose();
    }

    /** Corta o texto com reticências para caber. */
    private static final class CloseLookText {
        static FormattedCharSequence line(Font font, String s, int maxPx) {
            return LINES.computeIfAbsent(maxPx + "~" + s, k -> List.of(Component.literal(fit(font, s, maxPx)).getVisualOrderText())).get(0);
        }

        static String fit(Font font, String s, int maxPx) {
            return br.com.closelook.client.screen.CloseLookUi.ellipsize(font, s, Math.max(10, maxPx));
        }
    }
}
