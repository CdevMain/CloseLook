package br.com.closelook.document;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Iterator;

/**
 * Validação e arquivos das imagens usadas em fotografias e documentos. Só aceita PNG dentro dos
 * limites; a imagem é decodificada e regravada (descarta metadados e dados estranhos) e salva como
 * &lt;sha1&gt;.png. Imagens nunca viajam junto com o quadro: o cliente pede pelo hash quando precisa.
 */
public final class ImageStore {
    public static final int MAX_UPLOAD_BYTES = 512 * 1024;
    public static final int MAX_DIMENSION = 512;
    public static final int MAX_IMAGES_PER_PLAYER = 64;

    public enum Problem {TOO_LARGE, BAD_FORMAT, TOO_BIG_DIMENSIONS}

    public record Prepared(String hash, byte[] png, int width, int height) {
    }

    public static final class ImageException extends Exception {
        public final Problem problem;

        ImageException(Problem problem) {
            super(problem.name());
            this.problem = problem;
        }
    }

    private ImageStore() {
    }

    /** Valida o PNG enviado e devolve a versão regravada com seu hash. */
    public static Prepared prepare(byte[] data) throws ImageException {
        if (data == null || data.length == 0 || data.length > MAX_UPLOAD_BYTES) throw new ImageException(Problem.TOO_LARGE);
        if (data.length < 8 || (data[0] & 0xFF) != 0x89 || data[1] != 'P' || data[2] != 'N' || data[3] != 'G')
            throw new ImageException(Problem.BAD_FORMAT);
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new ImageException(Problem.BAD_FORMAT);
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                // Confere as dimensões antes de decodificar, evitando imagens "bomba".
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || w > MAX_DIMENSION || h > MAX_DIMENSION)
                    throw new ImageException(Problem.TOO_BIG_DIMENSIONS);
                BufferedImage img = reader.read(0);
                BufferedImage argb = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                argb.getGraphics().drawImage(img, 0, 0, null);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                if (!ImageIO.write(argb, "png", out)) throw new ImageException(Problem.BAD_FORMAT);
                byte[] png = out.toByteArray();
                return new Prepared(sha1(png), png, w, h);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            throw new ImageException(Problem.BAD_FORMAT);
        }
    }

    public static String sha1(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void write(Path dir, Prepared img) throws IOException {
        Files.createDirectories(dir);
        Path target = dir.resolve(img.hash() + ".png");
        if (Files.exists(target)) return;
        Path tmp = dir.resolve(img.hash() + ".tmp");
        Files.write(tmp, img.png());
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    public static byte[] read(Path dir, String hash) throws IOException {
        if (!DocumentRules.validHash(hash)) throw new IOException("hash inválido");
        return Files.readAllBytes(dir.resolve(hash + ".png"));
    }
}
