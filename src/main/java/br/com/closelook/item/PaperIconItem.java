package br.com.closelook.item;

import br.com.closelook.config.CloseLookConfig;
import br.com.closelook.admin.AdminPermissions;
import br.com.closelook.core.DeskTools;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.ImageStore;
import br.com.closelook.document.PaperIcon;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import javax.annotation.Nullable;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;

/** Papelzinho de ícones: 16×16, colorido. Vai para documentos (também como marca d'água) e para a maleta segura. */
public class PaperIconItem extends Item {
    /** Etiquetas (/tag) que valem mais que a regra do servidor. */
    public static final String ALLOWED = "closelook_icons", DENIED = "closelook_no_icons";
    private static final String PIXELS = "Icon", IMAGE = "IconImage";
    /** Tamanho da imagem guardada: pixels grandes e nítidos. */
    private static final int SCALE = 8;

    public PaperIconItem(Properties props) {
        super(props);
    }

    public static byte[] pixels(ItemStack s) {
        byte[] p = s.getItem() instanceof PaperIconItem && s.getTag() != null ? s.getTag().getByteArray(PIXELS) : new byte[0];
        return PaperIcon.valid(p) ? p : new byte[0];
    }

    /** A imagem do desenho na loja de imagens do servidor; "" se está em branco. */
    public static String image(ItemStack s) {
        return pixels(s).length == 0 ? "" : s.getTag().getString(IMAGE);
    }

    public static boolean mayDraw(ServerPlayer p) {
        if (AdminPermissions.isAdmin(p)) return true;
        if (p.getTags().contains(DENIED)) return false;
        return p.getTags().contains(ALLOWED) || CloseLookConfig.SERVER.playerIcons.get();
    }

    /** O jogador está com um papelzinho com este desenho? */
    public static boolean holds(ServerPlayer p, String hash) {
        return !hash.isEmpty() && DeskTools.all(p, s -> s.getItem() instanceof PaperIconItem).stream().anyMatch(s -> hash.equals(image(s)));
    }

    /** Grava o desenho na pilha toda. */
    public static boolean draw(ServerPlayer p, ItemStack s, byte[] px) {
        if (!(s.getItem() instanceof PaperIconItem) || !PaperIcon.valid(px)) return false;
        if (!mayDraw(p)) {
            p.displayClientMessage(Component.translatable("closelook.icon.blocked"), true);
            return false;
        }
        int size = PaperIcon.SIZE * SCALE;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
            int c = px[y / SCALE * PaperIcon.SIZE + x / SCALE];
            if (c != 0) img.setRGB(x, y, 0xFF000000 | PaperIcon.COLORS[c]);
        }
        try {
            var out = new ByteArrayOutputStream();
            javax.imageio.ImageIO.write(img, "png", out);
            var info = DocumentStorage.get(p.server).storeImage(ImageStore.prepare(out.toByteArray()), p.getUUID(), System.currentTimeMillis());
            s.getOrCreateTag().putString(IMAGE, info.hash());
        } catch (Exception e) {
            br.com.closelook.CloseLook.LOGGER.error("Não foi possível guardar o desenho do papelzinho", e);
            return false;
        }
        s.getOrCreateTag().putByteArray(PIXELS, px.clone());
        p.level().playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.8f, 1.3f);
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        if (level.isClientSide) DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.document.PaperIconScreen.open(hand, pixels(s)));
        return InteractionResultHolder.sidedSuccess(s, level.isClientSide);
    }

    /** Na maleta segura, antes de ela abrir: cola o desenho na tampa (em branco, tira o que havia). */
    @Override
    public InteractionResult onItemUseFirst(ItemStack s, UseOnContext ctx) {
        Player p = ctx.getPlayer();
        var at = ctx.getClickedPos();
        if (p == null || !(ctx.getLevel().getBlockEntity(at) instanceof br.com.closelook.carry.CaseBlockEntity be)
                || !ctx.getLevel().getBlockState(at).is(br.com.closelook.carry.Carry.CASES.get("secure_case").get()) || !ctx.getLevel().mayInteract(p, at))
            return InteractionResult.PASS;
        if (ctx.getLevel().isClientSide) return InteractionResult.SUCCESS;
        byte[] px = pixels(s);
        be.setIcon(px);
        if (px.length > 0 && !p.getAbilities().instabuild) s.shrink(1);
        ctx.getLevel().playSound(null, at, SoundEvents.BOOK_PUT, SoundSource.BLOCKS, 0.8f, 1.2f);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> out, TooltipFlag flag) {
        out.add(Component.translatable(pixels(s).length == 0 ? "closelook.icon.blank" : "closelook.icon.drawn").withStyle(ChatFormatting.GRAY));
    }
}
