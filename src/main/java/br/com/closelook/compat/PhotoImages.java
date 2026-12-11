package br.com.closelook.compat;

import br.com.closelook.document.ImageStore;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** Converte a imagem de um mod de câmera para PNG dentro dos limites do armazenamento de imagens. */
public final class PhotoImages {
    private PhotoImages() {
    }

    @Nullable
    public static byte[] toPng(@Nullable BufferedImage src) throws IOException {
        if (src == null || src.getWidth() <= 0 || src.getHeight() <= 0) return null;
        int max = ImageStore.MAX_DIMENSION;
        for (int attempt = 0; attempt < 4; attempt++) {
            double k = Math.min(1.0, (double) max / Math.max(src.getWidth(), src.getHeight()));
            int w = Math.max(1, (int) Math.round(src.getWidth() * k)), h = Math.max(1, (int) Math.round(src.getHeight() * k));
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            var g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(src, 0, 0, w, h, null);
            g.dispose();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(out, "png", bytes);
            if (bytes.size() <= ImageStore.MAX_UPLOAD_BYTES) return bytes.toByteArray();
            max = max * 3 / 4;
        }
        return null;
    }
}
