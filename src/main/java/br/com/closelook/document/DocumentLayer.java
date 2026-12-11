package br.com.closelook.document;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/**
 * Camada de uma página: texto, imagem (referência por hash ao {@link ImageStore}) ou sprite.
 * Posição, escala, rotação e opacidade são independentes do conteúdo; a ordem na lista é a
 * ordem de desenho (o último fica na frente). Em páginas de notas, {@code slot} indica a nota.
 */
public final class DocumentLayer {
    public enum Kind {TEXT, IMAGE, SPRITE, STAMP}

    public UUID id;
    public Kind kind;
    public int slot;
    public float x, y;
    public float rotation;
    public float scale = 1f;
    public float opacity = 1f;
    // TEXT
    public String text = "";
    public int color = 0x2A2622;
    public int width = 120;
    public boolean bold, italic, underline;
    /** 0 = esquerda, 1 = centro, 2 = direita. */
    public int align;
    public boolean handwriting;
    // IMAGE
    public String image = "";
    public float imageWidth = 96, imageHeight = 96;
    /** Marca d'água: a imagem ocupa a página inteira, bem clara, atrás de tudo. */
    public boolean watermark;
    // SPRITE FINGERPRINT: nome vinculado à digital. Só vale como prova ({@code printReal}) quando a administração
    // gravou o nome; o que um jogador escreve é ilustrativo. O servidor decide.
    public String printName = "";
    public boolean printReal;
    // SPRITE
    public DocumentSprite sprite;
    // STAMP (impressão de um carimbo; o desenho e a identidade vêm sempre do item, validados no servidor)
    public UUID stampId;
    public byte[] stampPixels = new byte[0];
    public long stampSeed;

    public DocumentLayer(UUID id, Kind kind) {
        this.id = id;
        this.kind = kind;
    }

    public static DocumentLayer text(String text, float x, float y, int width, boolean handwriting) {
        DocumentLayer l = new DocumentLayer(UUID.randomUUID(), Kind.TEXT);
        l.text = text;
        l.x = x;
        l.y = y;
        l.width = width;
        l.handwriting = handwriting;
        if (handwriting) l.color = 0x1F3A7A;
        return l;
    }

    public static DocumentLayer image(String hash, float x, float y, float w, float h) {
        DocumentLayer l = new DocumentLayer(UUID.randomUUID(), Kind.IMAGE);
        l.image = hash;
        l.x = x;
        l.y = y;
        l.imageWidth = w;
        l.imageHeight = h;
        return l;
    }

    public static DocumentLayer sprite(DocumentSprite sprite, float x, float y) {
        DocumentLayer l = new DocumentLayer(UUID.randomUUID(), Kind.SPRITE);
        l.sprite = sprite;
        l.x = x;
        l.y = y;
        l.color = 0xFFFFFF;
        if (sprite == DocumentSprite.STAMP || sprite == DocumentSprite.SEAL) l.color = 0xB0322A;
        if (sprite == DocumentSprite.INK || sprite == DocumentSprite.SIGNATURE || sprite == DocumentSprite.SCRIBBLE)
            l.color = 0x1F2A55;
        if (sprite == DocumentSprite.STRIKE || sprite == DocumentSprite.FINGERPRINT) l.color = 0x2A2622;
        return l;
    }

    public static DocumentLayer stamp(StampDesign d, float x, float y) {
        DocumentLayer l = new DocumentLayer(UUID.randomUUID(), Kind.STAMP);
        l.x = x;
        l.y = y;
        l.applyStamp(d);
        return l;
    }

    public void applyStamp(StampDesign d) {
        stampId = d.id();
        stampPixels = d.pixels().clone();
        stampSeed = d.seed();
        color = d.color();
    }

    public StampDesign stampDesign() {
        return new StampDesign(stampId == null ? new UUID(0, 0) : stampId, stampPixels, color, stampSeed);
    }

    /** Largura não escalada da camada. Texto usa a largura de quebra; a altura do texto depende da fonte. */
    public float baseWidth() {
        return switch (kind) {
            case TEXT -> width;
            case IMAGE -> imageWidth;
            case SPRITE -> sprite == null ? 32 : sprite.width();
            case STAMP -> StampDesign.widthOf(stampPixels) * StampDesign.UNIT;
        };
    }

    public DocumentLayer copy() {
        return load(save());
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putString("kind", kind.name());
        if (slot != 0) t.putByte("slot", (byte) slot);
        t.putFloat("x", x);
        t.putFloat("y", y);
        if (rotation != 0) t.putFloat("rot", rotation);
        if (scale != 1f) t.putFloat("scale", scale);
        if (opacity != 1f) t.putFloat("op", opacity);
        t.putInt("color", color);
        switch (kind) {
            case TEXT -> {
                t.putString("text", text);
                t.putShort("w", (short) width);
                byte flags = (byte) ((bold ? 1 : 0) | (italic ? 2 : 0) | (underline ? 4 : 0) | (handwriting ? 8 : 0));
                if (flags != 0) t.putByte("f", flags);
                if (align != 0) t.putByte("align", (byte) align);
            }
            case IMAGE -> {
                t.putString("img", image);
                t.putFloat("iw", imageWidth);
                t.putFloat("ih", imageHeight);
                if (watermark) t.putBoolean("wm", true);
            }
            case SPRITE -> {
                t.putString("sprite", sprite == null ? "" : sprite.name());
                if (!printName.isEmpty()) t.putString("pn", printName);
                if (printReal) t.putBoolean("pr", true);
            }
            case STAMP -> {
                if (stampId != null) t.putUUID("stamp", stampId);
                t.putByteArray("px", stampPixels);
                t.putLong("seed", stampSeed);
            }
        }
        return t;
    }

    public static DocumentLayer load(CompoundTag t) {
        Kind kind;
        try {
            kind = Kind.valueOf(t.getString("kind"));
        } catch (IllegalArgumentException e) {
            kind = Kind.TEXT;
        }
        DocumentLayer l = new DocumentLayer(t.hasUUID("id") ? t.getUUID("id") : UUID.randomUUID(), kind);
        l.slot = t.getByte("slot");
        l.x = t.getFloat("x");
        l.y = t.getFloat("y");
        l.rotation = t.getFloat("rot");
        l.scale = t.contains("scale") ? t.getFloat("scale") : 1f;
        l.opacity = t.contains("op") ? t.getFloat("op") : 1f;
        l.color = t.getInt("color");
        switch (kind) {
            case TEXT -> {
                l.text = t.getString("text");
                l.width = t.getShort("w");
                byte f = t.getByte("f");
                l.bold = (f & 1) != 0;
                l.italic = (f & 2) != 0;
                l.underline = (f & 4) != 0;
                l.handwriting = (f & 8) != 0;
                l.align = t.getByte("align");
            }
            case IMAGE -> {
                l.image = t.getString("img");
                l.imageWidth = t.getFloat("iw");
                l.imageHeight = t.getFloat("ih");
                l.watermark = t.getBoolean("wm");
            }
            case SPRITE -> {
                l.sprite = DocumentSprite.byName(t.getString("sprite"));
                l.printName = t.getString("pn");
                l.printReal = t.getBoolean("pr");
            }
            case STAMP -> {
                l.stampId = t.hasUUID("stamp") ? t.getUUID("stamp") : null;
                l.stampPixels = t.getByteArray("px");
                l.stampSeed = t.getLong("seed");
            }
        }
        return l;
    }
}
