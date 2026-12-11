package br.com.closelook.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Livro escrito e livro e pena do Minecraft (integração nativa). */
public final class VanillaBookAdapter implements BookAdapter {
    @Override
    public String id() {
        return "minecraft:book";
    }

    @Override
    public CompatLevel level() {
        return CompatLevel.NATIVE;
    }

    @Override
    public boolean matches(ItemStack stack) {
        return stack.is(Items.WRITTEN_BOOK) || stack.is(Items.WRITABLE_BOOK);
    }

    @Override
    public BookContent read(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains("pages", Tag.TAG_LIST)) return null;
        ListTag list = tag.getList("pages", Tag.TAG_STRING);
        boolean written = stack.is(Items.WRITTEN_BOOK);
        List<String> plain = new ArrayList<>(), raw = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            String page = list.getString(i);
            plain.add(written ? CompatText.flatten(page) : page);
            raw.add(written ? page : Component.Serializer.toJson(Component.literal(page)));
        }
        String title = tag.getString("title");
        if (title.isEmpty()) title = stack.getHoverName().getString();
        return new BookContent(title, tag.getString("author"), plain, raw);
    }
}
