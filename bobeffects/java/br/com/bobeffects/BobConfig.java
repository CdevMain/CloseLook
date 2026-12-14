package br.com.bobeffects;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

/** SERVER: regras. CLIENT: em que telas a vista embaçada aparece. */
public final class BobConfig {
    public static final ForgeConfigSpec SERVER_SPEC, CLIENT_SPEC;
    public static final ForgeConfigSpec.DoubleValue GLASSES_FALL, ADDICTION_SPEED, RECOVERY;
    public static final ForgeConfigSpec.BooleanValue ADDICTION;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> READING_SCREENS;

    static {
        var s = new ForgeConfigSpec.Builder();
        GLASSES_FALL = s.comment("Dano de uma vez só (em pontos; 2 = um coração) acima do qual os óculos caem do rosto. Com cordão nunca caem.")
                .defineInRange("glassesFallDamage", 14.0, 0, 10000);
        ADDICTION = s.comment("Existe dependência (folha, balinha, cristal, bebida, remédio) neste mundo.").define("addiction", true);
        ADDICTION_SPEED = s.comment("Quanto cada uso soma no costume (1 = normal, 2 = vicia duas vezes mais rápido).")
                .defineInRange("addictionSpeed", 1.0, 0, 100);
        RECOVERY = s.comment("Quantos pontos do costume (de 0 a 100; 50 já é dependência) somem por minuto sem usar.")
                .defineInRange("recoveryPerMinute", 1.0, 0, 100);
        SERVER_SPEC = s.build();
        var c = new ForgeConfigSpec.Builder();
        READING_SCREENS = c.comment("Telas de leitura, que também ficam embaçadas (começo do nome da classe). Inventários não entram aqui.")
                .defineListAllowEmpty(List.of("readingScreens"), () -> List.of("br.com.closelook.client.document.", "br.com.closelook.client.book.BookScreen",
                        "br.com.closelook.client.archive.FolderBookScreen", "br.com.closelook.client.board.", "net.minecraft.client.gui.screens.inventory.BookViewScreen",
                        "net.minecraft.client.gui.screens.inventory.BookEditScreen", "net.minecraft.client.gui.screens.inventory.LecternScreen"), x -> x instanceof String);
        CLIENT_SPEC = c.build();
    }

    private BobConfig() {
    }
}
