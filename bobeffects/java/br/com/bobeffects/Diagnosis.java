package br.com.bobeffects;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.fml.ModList;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;

/**
 * Quem está doente não sabe de quê. O nome e o desenho só aparecem depois de duas coisas: alguém achar a doença no sangue
 * da pessoa, no microscópio, e ela receber um papel com o nome exato. Quem examinou passa a reconhecer aquela doença em
 * frascos e laudos, mas o efeito de cada um só abre com o próprio diagnóstico.
 */
public final class Diagnosis {
    /** O que mostra o nome enquanto ninguém sabe. */
    public static final String UNKNOWN = "bobeffects.disease.unknown";
    private static final String KEY = "bobeffects_known", STUDIED = "studied", TOLD = "told";
    /** O que o jogador deste cliente sabe, um bit por doença. */
    private static volatile int studiedHere, toldHere;
    /** Lê o texto de um papel do Close Look, quando ele está instalado. */
    static BiFunction<MinecraftServer, ItemStack, String> papers = (server, s) -> "";

    private Diagnosis() {
    }

    // ------------------------------------------------------------------ no cliente

    static void receive(int studied, int told) {
        studiedHere = studied;
        toldHere = told;
    }

    /** Quem está olhando este jogo já teve o diagnóstico desta doença? */
    public static boolean shown(int slot) {
        return (toldHere >> slot & 1) != 0;
    }

    /** Sabe reconhecer a doença (porque a estudou ou teve o diagnóstico). */
    public static boolean recognized(int slot) {
        return ((toldHere | studiedHere) >> slot & 1) != 0;
    }

    // ------------------------------------------------------------------ no servidor

    private static CompoundTag known(Player p, String what) {
        CompoundTag data = p.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG)) data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        data = data.getCompound(Player.PERSISTED_NBT_TAG);
        if (!data.contains(KEY)) data.put(KEY, new CompoundTag());
        data = data.getCompound(KEY);
        if (!data.contains(what)) data.put(what, new CompoundTag());
        return data.getCompound(what);
    }

    /** Guarda o nome: se a administração trocar a doença deste lugar por outra, o que se sabia não vale para ela. */
    private static int mask(CompoundTag t) {
        int out = 0;
        for (int i = 0; i < Disease.SLOTS; i++) {
            Disease d = Diseases.get(i);
            if (d != null && d.name().equals(t.getString("d" + i))) out |= 1 << i;
        }
        return out;
    }

    private static boolean knows(Player p, String what, int slot) {
        return (mask(known(p, what)) >> slot & 1) != 0;
    }

    /** O doente já teve o diagnóstico? */
    public static boolean told(Player p, int slot) {
        return knows(p, TOLD, slot);
    }

    public static boolean studied(Player p, int slot) {
        return knows(p, STUDIED, slot);
    }

    static void sync(ServerPlayer p) {
        if (p.connection != null) Network.known(p, mask(known(p, STUDIED)), mask(known(p, TOLD)));
    }

    private static CompoundTag found(MinecraftServer server, String patient) {
        return Diseases.found(server).getCompound(patient.trim().toLowerCase(Locale.ROOT));
    }

    /** Alguém já achou esta doença no sangue desta pessoa? */
    public static boolean found(MinecraftServer server, String patient, int slot) {
        return (mask(found(server, patient)) >> slot & 1) != 0;
    }

    /** O exame terminou: a doença foi achada. Quem examinou aprende o nome; o paciente precisa do papel. */
    static void examined(ServerPlayer doctor, String patient, List<MobEffect> effects) {
        boolean any = false;
        for (MobEffect e : effects) {
            Disease d = e instanceof DiseaseEffect x ? Diseases.get(x.slot) : null;
            if (d == null) continue;
            int slot = ((DiseaseEffect) e).slot;
            CompoundTag t = found(doctor.server, patient);
            t.putString("d" + slot, d.name());
            Diseases.setFound(doctor.server, patient.trim().toLowerCase(Locale.ROOT), t);
            known(doctor, STUDIED).putString("d" + slot, d.name());
            any = true;
            if (doctor.getGameProfile().getName().equalsIgnoreCase(patient.trim()) && doctor.hasEffect(e)) tell(doctor, slot);
        }
        if (any) sync(doctor);
    }

    /** O paciente fica sabendo o que tem. */
    public static void tell(Player p, int slot) {
        Disease d = Diseases.get(slot);
        if (d == null || told(p, slot)) return;
        known(p, TOLD).putString("d" + slot, d.name());
        p.displayClientMessage(Component.translatable("bobeffects.disease.told", Component.literal(d.name()).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GOLD), false);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, 0.8f);
        if (p instanceof ServerPlayer sp) sync(sp);
    }

    /** Sarou: da próxima vez, precisa de outro exame. */
    static void forget(Player p, int slot) {
        known(p, TOLD).remove("d" + slot);
        if (p.getServer() != null) {
            String who = p.getGameProfile().getName().toLowerCase(Locale.ROOT);
            CompoundTag t = found(p.getServer(), who);
            if (t.contains("d" + slot)) {
                t.remove("d" + slot);
                Diseases.setFound(p.getServer(), who, t);
            }
        }
        if (p instanceof ServerPlayer sp) sync(sp);
    }

    /** Uma vez por segundo em quem está doente: chegou um papel com o nome? */
    static void read(Player p, int slot) {
        Disease d = Diseases.get(slot);
        MinecraftServer server = p.getServer();
        if (d == null || server == null || told(p, slot)) return;
        // sem o Close Look não há microscópio: aí basta o papel
        if (ModList.get().isLoaded("closelook") && !found(server, p.getGameProfile().getName(), slot)) return;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (!says(text(server, p.getInventory().getItem(i)), d.name())) continue;
            tell(p, slot);
            return;
        }
    }

    /** O que está escrito num papel: livro, papel com nome ou documento do Close Look. */
    private static String text(MinecraftServer server, ItemStack s) {
        if (s.isEmpty()) return "";
        if (s.is(Items.WRITTEN_BOOK) || s.is(Items.WRITABLE_BOOK)) {
            StringBuilder out = new StringBuilder(s.hasTag() ? s.getTag().getString("title") : "");
            ListTag pages = s.hasTag() ? s.getTag().getList("pages", Tag.TAG_STRING) : new ListTag();
            for (int i = 0; i < pages.size(); i++) {
                String page = pages.getString(i);
                if (s.is(Items.WRITTEN_BOOK)) try {
                    Component c = Component.Serializer.fromJson(page);
                    if (c != null) page = c.getString();
                } catch (RuntimeException bad) {
                    // página que não é json: vale o texto como está
                }
                out.append('\n').append(page);
            }
            return out.toString();
        }
        if (s.is(Items.PAPER)) return s.hasCustomHoverName() ? s.getHoverName().getString() : "";
        return papers.apply(server, s);
    }

    private static String plain(String s) {
        return " " + Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim() + " ";
    }

    /** O nome inteiro aparece no texto? Maiúsculas, acentos e quebras de linha não atrapalham. */
    static boolean says(String text, String name) {
        if (text.isEmpty()) return false;
        String n = plain(name);
        return n.isBlank() ? text.contains(name) : plain(text).contains(n);
    }
}
