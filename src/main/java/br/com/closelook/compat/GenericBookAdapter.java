package br.com.closelook.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Leitura genérica: muitos mods guardam livros no mesmo formato do Minecraft (lista de texto
 * "pages", com "title" e "author" opcionais). Páginas em JSON são convertidas para texto.
 */
public final class GenericBookAdapter implements BookAdapter {
    @Override
    public String id() {
        return "closelook:generic_book";
    }

    @Override
    public CompatLevel level() {
        return CompatLevel.GENERIC;
    }

    @Override
    public boolean matches(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains("pages", Tag.TAG_LIST) && !tag.getList("pages", Tag.TAG_STRING).isEmpty();
    }

    @Override
    public BookContent read(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null) return null;
        ListTag list = tag.getList("pages", Tag.TAG_STRING);
        if (list.isEmpty()) return null;
        List<String> plain = new ArrayList<>(), raw = new ArrayList<>();
        boolean allJson = true;
        for (int i = 0; i < list.size(); i++) {
            String page = list.getString(i);
            plain.add(CompatText.flatten(page));
            raw.add(page);
            allJson &= CompatText.isJson(page);
        }
        String title = tag.getString("title");
        if (title.isEmpty()) title = stack.getHoverName().getString();
        return new BookContent(title, tag.getString("author"), plain, allJson ? raw : List.of());
    }
}
