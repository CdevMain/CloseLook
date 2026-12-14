package br.com.closelook.world;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.registries.ForgeRegistries;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/**
 * Identidade dos líquidos e o "código genético" do laboratório. Todo líquido compatível (qualquer item que se bebe,
 * poções por tipo, o café) tem um código fixo de cores; toda pessoa tem um código fixo de letras (A, C, G, T) tirado do
 * nome de exibição. O laudo mostra só os códigos: identificar é comparar com amostras de referência.
 */
public final class Liquids {
    public static final String COFFEE = "closelook:coffee";
    public static final int COLORS_PER_LIQUID = 6;
    public static final int DNA_LETTERS = 12;
    /** Paleta do código de cores (nomes em closelook.lab.color.<i>). */
    public static final int[] PALETTE = {0xD83A34, 0xE8862A, 0xEBCB3A, 0x4CAF50, 0x2EB8C4, 0x3A64D8, 0x8E4AC8, 0xE070A8};
    /** Cor de cada letra do DNA no visualizador. */
    public static final int[] LETTER_COLORS = {0xE04848, 0x4870E0, 0x48B060, 0xE8C040};
    public static final String LETTERS = "ACGT";

    private Liquids() {
    }

    /** Chave estável do líquido: poções pelo tipo de poção, café próprio, demais pelo id do item. */
    public static String key(boolean coffee, ItemStack drink) {
        if (coffee) return COFFEE;
        if (drink.isEmpty()) return "";
        String chemical = br.com.closelook.lab.Chemistry.key(drink);
        if (chemical != null) return chemical;
        var id = ForgeRegistries.ITEMS.getKey(drink.getItem());
        String base = id == null ? "unknown" : id.toString();
        if (drink.getItem() instanceof PotionItem) {
            var potion = ForgeRegistries.POTIONS.getKey(PotionUtils.getPotion(drink));
            return base + "/" + (potion == null ? "empty" : potion.toString());
        }
        return base;
    }

    private static byte[] digest(String s) {
        try {
            return MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Índices na {@link #PALETTE} que formam o código de cores do líquido. */
    public static int[] colorCode(String key) {
        byte[] h = digest("liquid:" + br.com.closelook.lab.Chemistry.identity(key));
        int[] out = new int[COLORS_PER_LIQUID];
        for (int i = 0; i < out.length; i++) out[i] = (h[i] & 0xFF) % PALETTE.length;
        return out;
    }

    /** Código de letras de uma pessoa, a partir do nome de exibição (sem diferenciar maiúsculas). */
    public static String dna(String name) {
        if (name == null || name.isBlank()) return "";
        byte[] h = digest("dna:" + name.trim().toLowerCase(Locale.ROOT));
        StringBuilder b = new StringBuilder(DNA_LETTERS);
        for (int i = 0; i < DNA_LETTERS; i++) b.append(LETTERS.charAt(((h[i / 4] & 0xFF) >> ((i % 4) * 2)) & 3));
        return b.toString();
    }

    /** DNA com hífen a cada 4 letras, para leitura. */
    public static String dnaPretty(String dna) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < dna.length(); i++) {
            if (i > 0 && i % 4 == 0) b.append('-');
            b.append(dna.charAt(i));
        }
        return b.toString();
    }
}
