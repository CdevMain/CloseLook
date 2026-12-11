package br.com.closelook.compat;

import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/** Reconhece e lê livros. Implementações de outros mods são registradas em {@link CompatRegistry}. */
public interface BookAdapter {
    /** Identificador estável (gravado no documento para saber de onde veio). */
    String id();

    CompatLevel level();

    boolean matches(ItemStack stack);

    /** Conteúdo do livro, ou null se o item não tiver conteúdo legível. Roda nos dois lados. */
    @Nullable
    BookContent read(ItemStack stack);
}
