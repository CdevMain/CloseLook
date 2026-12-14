package br.com.closelook.document;

/**
 * Sprites de modificação visual aplicados como camadas independentes. Nunca alteram o conteúdo
 * original: ficam por cima e podem ser movidos, alterados ou removidos.
 * Texturas: textures/document/sprite/&lt;nome&gt;.png.
 */
public enum DocumentSprite {
    BURN(96, 96, false),
    COFFEE(72, 72, false),
    DIRT(64, 64, false),
    DUST(96, 96, false),
    FINGERPRINT(32, 40, true),
    MUD(80, 56, false),
    TEAR(64, 48, false),
    CUT(96, 16, false),
    FOLD(192, 24, false),
    SCRIBBLE(80, 48, true),
    STRIKE(96, 16, true),
    INK(48, 48, true),
    SEAL(48, 48, true),
    STAMP(80, 48, true),
    SIGNATURE(80, 32, true),
    CENSOR(96, 14, false),
    // Sangue, do mais novo ao mais velho: esconde tudo; meio transparente; seco que esconde; seco que deixa ler.
    BLOOD_VERY_FRESH(96, 72, false),
    BLOOD_FRESH(96, 72, false),
    BLOOD_DRY_DARK(96, 72, false),
    BLOOD_DRY_LIGHT(96, 72, false);

    private final int width, height;
    private final boolean tintable;

    DocumentSprite(int width, int height, boolean tintable) {
        this.width = width;
        this.height = height;
        this.tintable = tintable;
    }

    public boolean blood() {
        return ordinal() >= BLOOD_VERY_FRESH.ordinal();
    }

    /** Sangue seco só solta amostra amolecido pela solução da química. */
    public boolean dry() {
        return this == BLOOD_DRY_DARK || this == BLOOD_DRY_LIGHT;
    }

    /** Digital ou sangue: pode ter o nome de alguém vinculado. */
    public boolean evidence() {
        return this == FINGERPRINT || blood();
    }

    public int width() { return width; }
    public int height() { return height; }
    /** Sprites de tinta aceitam cor; os demais usam a cor da textura. */
    public boolean tintable() { return tintable; }

    public String key() {
        return name().toLowerCase();
    }

    public String translationKey() {
        return "closelook.document.sprite." + key();
    }

    public static DocumentSprite byName(String name) {
        try {
            return valueOf(name);
        } catch (IllegalArgumentException | NullPointerException e) {
            return null;
        }
    }
}
