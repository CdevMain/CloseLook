package br.com.closelook.character;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/**
 * Vínculo da ficha com outro personagem ({@code label} descreve a relação, ex.: "irmão") ou com um
 * documento/fotografia. {@code title} é só cache para exibição; a referência é o UUID.
 */
public record CharacterLink(UUID target, String title, String label) {
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", target);
        t.putString("title", title);
        t.putString("label", label);
        return t;
    }

    public static CharacterLink load(CompoundTag t) {
        return new CharacterLink(t.getUUID("id"), t.getString("title"), t.getString("label"));
    }

    public CharacterLink withTitle(String newTitle) {
        return new CharacterLink(target, newTitle, label);
    }
}
