package br.com.closelook.core;

import br.com.closelook.CloseLook;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * O guia da administração: um assunto por linha, com o texto nos arquivos de idioma ({@code closelook.guide.<assunto>}) e
 * a lista dos itens de que ele fala. Um teste confere que nenhum item do mod ficou sem assunto.
 */
public final class AdminGuide {
    public static final String BOB = "bobeffects";

    /** {@code items}: nomes exatos, ou com "*" numa ponta para uma família ("*_archive", "chip_*"). */
    public record Topic(String id, String mod, List<String> items) {
        public Component title() {
            return Component.translatable("closelook.guide." + id);
        }

        public Component sub() {
            return Component.translatable("closelook.guide." + id + ".sub");
        }

        public Component text() {
            return Component.translatable("closelook.guide." + id + ".text");
        }

        public boolean covers(ResourceLocation item) {
            if (!item.getNamespace().equals(mod)) return false;
            for (String i : items) if (i.startsWith("*") ? item.getPath().endsWith(i.substring(1)) : i.endsWith("*") ? item.getPath().startsWith(i.substring(0, i.length() - 1)) : item.getPath().equals(i)) return true;
            return false;
        }

        /** Os itens do assunto, na ordem do registro. */
        public List<Item> found() {
            List<Item> out = new ArrayList<>();
            for (Item i : ForgeRegistries.ITEMS) if (covers(ForgeRegistries.ITEMS.getKey(i))) out.add(i);
            return out;
        }
    }

    private static Topic topic(String id, String... items) {
        return new Topic(id, CloseLook.MODID, List.of(items));
    }

    private static final List<Topic> TOPICS = List.of(
            topic("start"),
            topic("interaction"),
            topic("player_tags"),
            new Topic("symptoms", BOB, List.of()),
            new Topic("drunk", BOB, List.of()),
            new Topic("glasses", BOB, List.of("glasses")),
            new Topic("mist", BOB, List.of("mistleaf", "dried_mistleaf", "rolling_paper", "cigarette", "cigarette_butt", "mist_brownie", "mist_crepe", "candy", "crystal")),
            new Topic("dependence", BOB, List.of()),
            new Topic("diseases", BOB, List.of()),
            topic("blood"),
            topic("item_tags"),
            topic("commands"),
            topic("config"),
            topic("lore"),
            topic("papers", "document", "character_sheet", "archive_folder", "magnifier"),
            topic("writing", "pencil", "pen", "highlighter", "bookmark", "typewriter"),
            topic("letters", "letter", "wax_seal", "stamp", "signature_stamp", "ink_pad"),
            topic("books", "real_book", "*_book_shelf"),
            topic("boards", "investigation_board", "investigation_board_1x2", "investigation_board_2x4", "*investigation_desk"),
            topic("archives", "*archive"),
            topic("photos", "photo_frame_wall", "photo_frame_desk"),
            topic("recorder", "portable_recorder", "recorder_remote", "cassette", "cassette_extended", "cassette_large", "tape_deck"),
            topic("samples", "sample_collector", "sample", "glass_slide", "lab_report", "lab_analyzer"),
            topic("microscope", "microscope", "test_strip"),
            topic("chemistry", "test_tube", "test_tube_rack", "burner", "gas_canister", "centrifuge"),
            topic("chem_mix", "dropper", "stirrer"),
            topic("chem_recipes"),
            topic("medicine", "pill", "pill_press", "syringe", "seasoning_vial", "medical_guide"),
            topic("pharmacy", "pill_bottle", "medicine_box", "syrup_bottle"),
            topic("waste", "lab_bin"),
            topic("drinks", "drinking_glass", "mug", "wine_glass", "espresso_cup", "whisky_glass", "juice_jug", "red_wine", "white_wine",
                    "whisky", "vodka", "rum", "gin", "cachaca", "tequila", "beer"),
            topic("table", "plate", "bowl", "cutlery", "napkin", "glass_vase", "ceramic_vase", "wood_coaster", "quartz_coaster",
                    "stone_coaster", "pencil_cup"),
            topic("cases", "gray_crate", "blue_crate", "red_crate", "orange_crate", "beige_crate", "duffel_bag", "briefcase", "secure_case"),
            topic("metal_shelf", "metal_shelf"),
            topic("money", "money_bundle"),
            topic("chips", "chip_*"),
            topic("paper_icon", "paper_icon"),
            topic("paper_blood"),
            topic("markers"),
            topic("cigars", "ashtray", "cigar_box", "cigar", "cigar_butt"),
            topic("furniture", "vintage_lamp", "*_swivel_chair"));

    private AdminGuide() {
    }

    /** Os assuntos dos mods que estão neste servidor. */
    public static List<Topic> topics() {
        return TOPICS.stream().filter(t -> ModList.get().isLoaded(t.mod())).toList();
    }

    private static Map<String, String> words;

    /** Nome técnico ou nome em português ou inglês de um item (os de outros mods, só o técnico e o que o servidor sabe). */
    public static boolean matchesItem(String id, String query) {
        if (query.isEmpty() || id.contains(query)) return true;
        if (words == null) words = load();
        ResourceLocation key = ResourceLocation.tryParse(id);
        Item i = key == null ? null : ForgeRegistries.ITEMS.getValue(key);
        return i != null && (words.getOrDefault(i.getDescriptionId(), "").contains(query) || i.getDescription().getString().toLowerCase(Locale.ROOT).contains(query));
    }

    /** O que a busca do guia procura: o servidor não sabe o idioma de quem pergunta, então vale português e inglês. */
    public static boolean matches(Topic t, String query) {
        if (query.isEmpty() || t.id().contains(query)) return true;
        if (words == null) words = load();
        String base = "closelook.guide." + t.id();
        for (String k : List.of(base, base + ".sub", base + ".text")) if (words.getOrDefault(k, "").contains(query)) return true;
        for (Item i : t.found()) {
            if (ForgeRegistries.ITEMS.getKey(i).toString().contains(query)) return true;
            if (words.getOrDefault(i.getDescriptionId(), "").contains(query)) return true;
        }
        return false;
    }

    private static Map<String, String> load() {
        Map<String, String> out = new TreeMap<>();
        for (String mod : List.of(CloseLook.MODID, BOB))
            for (String lang : List.of("pt_br", "en_us"))
                try (InputStream in = AdminGuide.class.getResourceAsStream("/assets/" + mod + "/lang/" + lang + ".json")) {
                    if (in == null) continue;
                    for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().entrySet())
                        out.merge(e.getKey(), e.getValue().getAsString().toLowerCase(Locale.ROOT), (a, b) -> a + "\n" + b);
                } catch (Exception e) {
                    CloseLook.LOGGER.warn("Close Look: idioma {} não lido para a busca do guia", lang, e);
                }
        return out;
    }
}
