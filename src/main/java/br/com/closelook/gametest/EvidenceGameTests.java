package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.carry.Carry;
import br.com.closelook.carry.CaseBlockEntity;
import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.document.DocAccess;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentSprite;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.document.PaperIcon;
import br.com.closelook.item.PaperIconItem;
import br.com.closelook.lab.Chemistry;
import br.com.closelook.lab.LabWork;
import br.com.closelook.registry.ModItems;
import br.com.closelook.world.Drink;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Papelzinho de ícones e sangue nos papéis. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class EvidenceGameTests {
    private static final String EMPTY = "empty";
    private static final BlockPos AT = new BlockPos(1, 2, 1);

    private EvidenceGameTests() {
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    private static ServerPlayer player(GameTestHelper h, String name) {
        return FakePlayerFactory.get(h.getLevel(), new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name));
    }

    /** Cada item numa aba só (repetido derruba o jogo ao abrir o criativo), e nenhum esquecido. */
    @GameTest(template = EMPTY)
    public static void everyItemIsInOneCreativeTab(GameTestHelper h) {
        var params = new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(h.getLevel().enabledFeatures(), true, h.getLevel().registryAccess());
        java.util.Map<net.minecraft.world.item.Item, String> where = new java.util.HashMap<>();
        for (var t : br.com.closelook.registry.ModCreativeTabs.TABS.getEntries()) {
            t.get().buildContents(params);
            for (ItemStack s : t.get().getDisplayItems()) {
                String old = where.put(s.getItem(), t.getId().getPath());
                check(h, old == null || old.equals(t.getId().getPath()), s + " em duas abas");
            }
            check(h, !t.get().getIconItem().isEmpty(), t.getId() + " sem ícone");
        }
        // estes só fazem sentido feitos ou colhidos durante o jogo
        var made = java.util.Set.of("sample", "lab_report", "pill", "money_bundle");
        List<String> lost = new java.util.ArrayList<>();
        for (var i : net.minecraftforge.registries.ForgeRegistries.ITEMS) {
            var id = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(i);
            if (id.getNamespace().equals(CloseLook.MODID) && !where.containsKey(i) && !made.contains(id.getPath())) lost.add(id.getPath());
        }
        check(h, lost.isEmpty(), "fora do criativo: " + lost);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void iconGoesOnPapersAndSecureCase(GameTestHelper h) {
        ServerPlayer p = player(h, "Desenhista"), other = player(h, "OutroDesenhista");
        ItemStack s = new ItemStack(ModItems.PAPER_ICON.get());
        byte[] px = new byte[PaperIcon.LENGTH];
        check(h, !PaperIconItem.draw(p, s, px) && !PaperIconItem.draw(p, s, new byte[3]), "vazio ou do tamanho errado não vale");
        px[17] = 5;
        px[18] = 11;
        p.addTag(PaperIconItem.DENIED);
        check(h, !PaperIconItem.draw(p, s, px), "bloqueado pela administração");
        p.removeTag(PaperIconItem.DENIED);
        check(h, PaperIconItem.draw(p, s, px) && !PaperIconItem.image(s).isEmpty(), "desenha e guarda a imagem");

        DocumentStorage docs = DocumentStorage.get(h.getLevel().getServer());
        Actor a = new Actor(other.getUUID(), "OutroDesenhista", false, false);
        Document d = new Document(UUID.randomUUID(), DocumentType.CUSTOM, "Ícone", a.id(), a.name(), 1);
        d.pages().add(DocumentPage.blank());
        docs.put(d);
        DocAccess acc = new DocAccess(d, true, true);
        DocumentPage page = DocumentPage.blank();
        page.layers.add(DocumentLayer.image(PaperIconItem.image(s), 5, 5, 32, 32));
        check(h, !DocumentManager.savePage(docs, acc, a, 0, d.revision(), page.save(), id -> null, hash -> PaperIconItem.holds(other, hash)).ok(), "sem o papelzinho, não usa o desenho de outro");
        other.setItemInHand(InteractionHand.MAIN_HAND, s.copy());
        check(h, DocumentManager.savePage(docs, acc, a, 0, d.revision(), page.save(), id -> null, hash -> PaperIconItem.holds(other, hash)).ok(), "com ele na mão, usa");
        other.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        h.setBlock(AT, Carry.CASES.get("secure_case").get());
        Player q = h.makeMockPlayer();
        q.setItemInHand(InteractionHand.MAIN_HAND, s);
        BlockPos at = h.absolutePos(AT);
        s.onItemUseFirst(new UseOnContext(q, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
        check(h, java.util.Arrays.equals(((CaseBlockEntity) h.getBlockEntity(AT)).icon(), px), "o ícone vai para a tampa");
        check(h, !h.getBlockState(AT).getValue(br.com.closelook.carry.CaseBlock.OPEN), "e a maleta não abre");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void bloodNameIsProofOnlyFromAdmins(GameTestHelper h) {
        DocumentStorage docs = DocumentStorage.get(h.getLevel().getServer());
        for (Actor a : List.of(new Actor(new UUID(7, 1), "AdmSangue", true, false), new Actor(new UUID(7, 2), "JogSangue", false, false))) {
            Document d = new Document(UUID.randomUUID(), DocumentType.CUSTOM, "Sangue", a.id(), a.name(), 1);
            d.pages().add(DocumentPage.blank());
            docs.put(d);
            DocumentPage page = DocumentPage.blank();
            DocumentLayer l = DocumentLayer.sprite(DocumentSprite.BLOOD_FRESH, 10, 10), coffee = DocumentLayer.sprite(DocumentSprite.COFFEE, 10, 10);
            l.printName = coffee.printName = "Vítima";
            page.layers.add(l);
            page.layers.add(coffee);
            check(h, DocumentManager.savePage(docs, new DocAccess(d, true, true), a, 0, d.revision(), page.save()).ok(), "salva");
            var got = d.pages().get(0).layers;
            check(h, got.get(0).printReal == a.serverAdmin() && got.get(0).printName.equals("Vítima"), "só a administração cria prova");
            check(h, got.get(1).printName.isEmpty(), "café não tem dono");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void softenerComesFromBaseAndSlime(GameTestHelper h) {
        Player p = h.makeMockPlayer();
        ItemStack tube = new ItemStack(ModItems.TEST_TUBE.get()), slime = new ItemStack(Items.SLIME_BALL, 2);
        Drink.fill(tube, Chemistry.base());
        check(h, LabWork.press(p, tube, slime) && Chemistry.kind(Drink.contents(tube)) == Chemistry.Kind.SOFTENER && slime.getCount() == 1, "base e slime: solução");
        check(h, !LabWork.presses(tube, slime) && !LabWork.presses(tube, new ItemStack(Items.SUGAR)), "a solução não vira mais nada");
        check(h, Chemistry.mix(Chemistry.softener(), Chemistry.base()).outcome() == Chemistry.Outcome.NOTHING, "nem se mistura");
        h.succeed();
    }

    /** Qualquer PNG da pasta vira marcador: o grande encolhe, o quebrado é ignorado, e quem edita pode usar. */
    @GameTest(template = EMPTY)
    public static void folderPngsBecomeMarkers(GameTestHelper h) {
        var server = h.getLevel().getServer();
        java.nio.file.Path dir = br.com.closelook.core.Markers.folder(), big = dir.resolve("teste_marca_grande.png"), bad = dir.resolve("teste_quebrado.png");
        try {
            var img = new java.awt.image.BufferedImage(1400, 700, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for (int x = 200; x < 900; x++) for (int y = 100; y < 400; y++) img.setRGB(x, y, 0xFF3060A0);
            java.nio.file.Files.createDirectories(dir);
            javax.imageio.ImageIO.write(img, "png", big.toFile());
            java.nio.file.Files.writeString(bad, "não sou uma imagem");
            var all = br.com.closelook.core.Markers.scan(server);
            var m = all.stream().filter(x -> x.name().equals("teste marca grande")).findFirst().orElse(null);
            check(h, m != null && m.width() == 512 && m.height() == 256, "encolhe para caber: " + m);
            check(h, all.stream().noneMatch(x -> x.name().contains("quebrado")), "arquivo quebrado não entra");
            check(h, br.com.closelook.core.Markers.has(m.hash()) && !br.com.closelook.core.Markers.has("nada"), "o servidor reconhece o marcador");
            DocumentStorage docs = DocumentStorage.get(server);
            Actor a = new Actor(new UUID(7, 9), "Marcador", false, false);
            Document d = new Document(UUID.randomUUID(), DocumentType.CUSTOM, "Marcas", a.id(), a.name(), 1);
            d.pages().add(DocumentPage.blank());
            docs.put(d);
            DocumentPage page = DocumentPage.blank();
            page.layers.add(DocumentLayer.image(m.hash(), 5, 5, 64, 32));
            check(h, DocumentManager.savePage(docs, new DocAccess(d, true, true), a, 0, d.revision(), page.save(), id -> null, br.com.closelook.core.Markers::has).ok(), "qualquer um que edita pode usar");
        } catch (java.io.IOException e) {
            h.fail("pasta de marcadores: " + e);
        } finally {
            try {
                java.nio.file.Files.deleteIfExists(big);
                java.nio.file.Files.deleteIfExists(bad);
            } catch (java.io.IOException ignored) {
            }
        }
        check(h, br.com.closelook.core.Markers.scan(server).stream().noneMatch(x -> x.name().startsWith("teste ")), "tirado da pasta, sai da lista");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void readyMedicinesCure(GameTestHelper h) {
        List<ItemStack> all = new java.util.ArrayList<>();
        br.com.closelook.lab.Lab.creativeItems(all::add);
        int n = 0;
        for (ItemStack s : all) {
            var cures = Chemistry.cures(Drink.contents(s));
            if (cures.isEmpty()) continue;
            Player p = h.makeMockPlayer();
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(cures.get(0), 600));
            s.getItem().finishUsingItem(s, h.getLevel(), p);
            check(h, !p.hasEffect(cures.get(0)), s + " não curou " + cures);
            n++;
        }
        check(h, n == 12, "seis injeções e seis comprimidos: " + n);
        h.succeed();
    }
}
