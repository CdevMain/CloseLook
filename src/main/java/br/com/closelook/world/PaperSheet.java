package br.com.closelook.world;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Um papel físico exposto no mundo (na parede ou numa pilha). Guarda o item inteiro (identidade,
 * conteúdo e referências continuam no registro do documento) e um cache para desenhar e para o
 * tooltip: tipo, título, imagem da fotografia, quem colocou, dono e a semente da variação visual.
 */
public record PaperSheet(UUID document, ItemStack stack, @Nullable UUID placer, @Nullable UUID owner, String type,
                         String title, String image, int seed, int notes) {

    public PaperSheet(UUID document, ItemStack stack, @Nullable UUID placer, @Nullable UUID owner, String type, String title,
                      String image, int seed) {
        this(document, stack, placer, owner, type, title, image, seed, 0);
    }

    public PaperSheet withCache(UUID newOwner, String newType, String newTitle, String newImage, ItemStack newStack, int newNotes) {
        return new PaperSheet(document, newStack, placer, newOwner, newType, newTitle, newImage, seed, newNotes);
    }

    public CompoundTag save() {
        CompoundTag t = display();
        t.put("item", stack.save(new CompoundTag()));
        return t;
    }

    /** Só o que o cliente precisa para desenhar, ler o título e saber quem pode retirar. */
    public CompoundTag display() {
        CompoundTag t = new CompoundTag();
        t.putUUID("doc", document);
        if (placer != null) t.putUUID("placer", placer);
        if (owner != null) t.putUUID("owner", owner);
        t.putString("type", type);
        t.putString("title", title);
        t.putString("image", image == null ? "" : image);
        t.putInt("seed", seed);
        // Grupo de notas: quantas notas desenhar no mundo.
        if (notes > 1) t.putByte("notes", (byte) notes);
        // Carta: cor, coração/foguinho, lacre, carimbo e se está aberta.
        if (stack.getItem() instanceof br.com.closelook.item.LetterItem) t.put("letter", br.com.closelook.item.LetterItem.look(stack));
        return t;
    }

    public static PaperSheet load(CompoundTag t) {
        ItemStack stack = t.contains("item") ? ItemStack.of(t.getCompound("item")) : ItemStack.EMPTY;
        return new PaperSheet(t.getUUID("doc"), stack, t.hasUUID("placer") ? t.getUUID("placer") : null,
                t.hasUUID("owner") ? t.getUUID("owner") : null, t.getString("type"), t.getString("title"), t.getString("image"),
                t.getInt("seed"), t.getByte("notes"));
    }
}
