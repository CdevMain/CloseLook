package br.com.closelook.carry;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Cópias de segurança: cada caixa ou maleta guarda os últimos {@link #KEEP} conteúdos, tirados quando alguém fecha ou a
 * leva. A administração devolve qualquer um deles com {@code /closelook case restore}.
 */
public final class CaseVault extends SavedData {
    public static final int KEEP = 3, MAX = 400;
    private final LinkedHashMap<UUID, List<CompoundTag>> copies = new LinkedHashMap<>();

    public record Entry(UUID id, int copies, long time, String who, String block, String name, int stacks) {
    }

    public static CaseVault get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(CaseVault::read, CaseVault::new, "closelook_cases");
    }

    private static CaseVault read(CompoundTag t) {
        CaseVault v = new CaseVault();
        for (Tag x : t.getList("cases", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            List<CompoundTag> list = new ArrayList<>();
            for (Tag y : c.getList("copies", Tag.TAG_COMPOUND)) list.add((CompoundTag) y);
            if (!list.isEmpty()) v.copies.put(c.getUUID("id"), list);
        }
        return v;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        ListTag all = new ListTag();
        copies.forEach((id, list) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", id);
            ListTag l = new ListTag();
            l.addAll(list);
            c.put("copies", l);
            all.add(c);
        });
        t.put("cases", all);
        return t;
    }

    static void save(CaseBlockEntity be, Player by) {
        if (by.getServer() == null) return;
        CaseVault v = get(by.getServer());
        UUID id = be.vault();
        ItemStack s = be.toItem();
        CompoundTag item = s.save(new CompoundTag());
        List<CompoundTag> list = v.copies.remove(id);
        if (list == null) list = new ArrayList<>();
        v.copies.put(id, list); // a mexida por último fica no fim
        if (!list.isEmpty() && NbtUtils.compareNbt(list.get(list.size() - 1).getCompound("item"), item, true)) return;
        CompoundTag c = new CompoundTag();
        c.put("item", item);
        c.putLong("time", System.currentTimeMillis());
        c.putString("who", by.getName().getString());
        list.add(c);
        while (list.size() > KEEP) list.remove(0);
        while (v.copies.size() > MAX) v.copies.remove(v.copies.keySet().iterator().next());
        v.setDirty();
    }

    /** As mexidas por último primeiro; {@code text} filtra por quem mexeu, nome ou tipo. */
    public List<Entry> list(String text) {
        String q = text.toLowerCase(java.util.Locale.ROOT);
        List<Entry> out = new ArrayList<>();
        for (Map.Entry<UUID, List<CompoundTag>> e : copies.entrySet()) {
            CompoundTag c = e.getValue().get(e.getValue().size() - 1);
            ItemStack s = ItemStack.of(c.getCompound("item"));
            CompoundTag data = net.minecraft.world.item.BlockItem.getBlockEntityData(s);
            Entry x = new Entry(e.getKey(), e.getValue().size(), c.getLong("time"), c.getString("who"), String.valueOf(ForgeRegistries.ITEMS.getKey(s.getItem())),
                    s.getHoverName().getString(), data == null ? 0 : data.getList("Items", Tag.TAG_COMPOUND).size());
            if (q.isEmpty() || (x.who + " " + x.name + " " + x.block + " " + x.id).toLowerCase(java.util.Locale.ROOT).contains(q)) out.add(0, x);
        }
        return out;
    }

    /** A cópia número {@code n} (1 é a mais nova), como item; nulo se não existe. O identificador pode vir só com o começo. */
    @Nullable
    public ItemStack copy(String id, int n) {
        for (Map.Entry<UUID, List<CompoundTag>> e : copies.entrySet()) {
            if (!e.getKey().toString().startsWith(id)) continue;
            int i = e.getValue().size() - n;
            if (n < 1 || i < 0) return null;
            ItemStack s = ItemStack.of(e.getValue().get(i).getCompound("item"));
            CompoundTag data = net.minecraft.world.item.BlockItem.getBlockEntityData(s);
            if (data != null) data.remove("Vault"); // a devolvida é outra maleta
            return s;
        }
        return null;
    }
}
