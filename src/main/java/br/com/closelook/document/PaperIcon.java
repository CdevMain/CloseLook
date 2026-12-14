package br.com.closelook.document;

/** Desenho colorido pequeno (16×16), feito no papelzinho de ícones. Cada byte é uma cor de {@link #COLORS}; 0 é transparente. */
public final class PaperIcon {
    public static final int SIZE = 16, LENGTH = SIZE * SIZE;
    /** A primeira é o transparente. */
    public static final int[] COLORS = {0, 0x1E1B1A, 0x6B6660, 0xB8B2A8, 0xFAF7F0, 0xB0322A, 0xE8702A, 0xF2C230, 0x4C9A3C, 0x1F5C3A, 0x3CB4C8, 0x2A5CB8, 0x1F2A55,
            0x7A3CA8, 0xE070A8, 0x7A4A2A, 0xE8B088};

    private PaperIcon() {
    }

    public static boolean valid(byte[] p) {
        if (p == null || p.length != LENGTH) return false;
        boolean any = false;
        for (byte b : p) {
            if (b < 0 || b >= COLORS.length) return false;
            any |= b != 0;
        }
        return any;
    }
}
