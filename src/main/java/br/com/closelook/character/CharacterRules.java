package br.com.closelook.character;

import br.com.closelook.board.BoardRules;
import br.com.closelook.document.DocumentRules;
import net.minecraft.nbt.CompoundTag;

/** Limites e saneamento dos campos de uma ficha (o servidor nunca confia no que o cliente manda). */
public final class CharacterRules {
    public static final int MAX_NAME = 48, MAX_AGE = 16, MAX_GENDER = 32, MAX_DESCRIPTION = 512, MAX_OCCUPATION = 64,
            MAX_CUSTOM_ID = 32, MAX_NICKNAMES = 128, MAX_LOCATION = 128, MAX_NOTES = 2000, MAX_LABEL = 48;
    public static final int MAX_RELATIONS = 16, MAX_DOCUMENTS = 24;

    private CharacterRules() {
    }

    public static String line(String s, int max) {
        return BoardRules.clean(s == null ? "" : s, max, false);
    }

    /** Texto com quebras de linha (descrição, observações). */
    public static String text(String s, int max) {
        return BoardRules.clean(s == null ? "" : s, max, true);
    }

    /**
     * Copia os campos editáveis de {@code raw} para a ficha, saneados. A foto só é aceita se o
     * chamador já validou o hash ({@code photoAllowed}).
     */
    public static void apply(CharacterSheet c, CompoundTag raw, boolean photoAllowed) {
        String name = line(raw.getString("name"), MAX_NAME);
        if (!name.isBlank()) c.name = name;
        c.kind = CharacterKind.byName(raw.getString("kind"));
        c.status = CharacterStatus.byName(raw.getString("status"));
        c.age = line(raw.getString("age"), MAX_AGE);
        c.gender = line(raw.getString("gender"), MAX_GENDER);
        c.description = text(raw.getString("description"), MAX_DESCRIPTION);
        c.occupation = line(raw.getString("occupation"), MAX_OCCUPATION);
        c.customId = line(raw.getString("customId"), MAX_CUSTOM_ID);
        c.nicknames = line(raw.getString("nicknames"), MAX_NICKNAMES);
        c.lastLocation = line(raw.getString("lastLocation"), MAX_LOCATION);
        c.notes = text(raw.getString("notes"), MAX_NOTES);
        if (raw.contains("photo")) {
            String photo = raw.getString("photo");
            if (photo.isEmpty()) c.photo = "";
            else if (photoAllowed && DocumentRules.validHash(photo)) c.photo = photo;
        }
    }
}
