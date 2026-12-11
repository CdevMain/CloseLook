package br.com.closelook.item;

import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentState;
import br.com.closelook.document.DocumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Documento físico do Close Look. Sem identidade é um papel em branco (empilhável); ao ser usado,
 * escolhe-se o tipo e o servidor cria o documento. Com identidade, guarda só o UUID do documento e
 * um cache de título/tipo/estado para o tooltip; o conteúdo fica no servidor.
 * Uma cópia recém-fabricada carrega {@code pendingCopy} até o servidor criar sua identidade.
 */
public class DocumentItem extends Item {
    public static final String TAG = "closelook_document";
    private static final String ID = "id", TYPE = "type", TITLE = "title", STATE = "state", PARENT = "parent",
            PENDING = "pendingCopy";

    public DocumentItem(Properties props) {
        super(props);
    }

    // ------------------------------------------------------------------ tags

    private static CompoundTag tag(ItemStack stack) {
        // Só o item Documento carrega um documento: outro item com a etiqueta perdida não vira papel.
        if (!(stack.getItem() instanceof DocumentItem)) return null;
        CompoundTag t = stack.getTag();
        return t != null && t.contains(TAG) ? t.getCompound(TAG) : null;
    }

    @Nullable
    public static UUID documentId(ItemStack stack) {
        CompoundTag t = tag(stack);
        return t != null && t.hasUUID(ID) ? t.getUUID(ID) : null;
    }

    @Nullable
    public static UUID pendingCopyOf(ItemStack stack) {
        CompoundTag t = tag(stack);
        return t != null && t.hasUUID(PENDING) ? t.getUUID(PENDING) : null;
    }

    public static boolean isDocument(ItemStack stack) {
        return stack.getItem() instanceof DocumentItem;
    }

    public static boolean isBlank(ItemStack stack) {
        return isDocument(stack) && documentId(stack) == null && pendingCopyOf(stack) == null;
    }

    @Nullable
    public static DocumentType cachedType(ItemStack stack) {
        CompoundTag t = tag(stack);
        return t != null && t.contains(TYPE) ? DocumentType.byName(t.getString(TYPE)) : null;
    }

    public static String cachedTitle(ItemStack stack) {
        CompoundTag t = tag(stack);
        return t == null ? "" : t.getString(TITLE);
    }

    /** Liga a pilha ao documento e atualiza o cache exibido no tooltip. */
    public static void bind(ItemStack stack, Document d) {
        // Nunca escreve num item vazio (o ItemStack.EMPTY é compartilhado) nem em outro tipo de item.
        if (stack.isEmpty() || !isDocument(stack)) return;
        CompoundTag t = new CompoundTag();
        t.putUUID(ID, d.id());
        t.putString(TYPE, d.type().name());
        t.putString(TITLE, d.title());
        t.putString(STATE, d.state().name());
        if (d.lineage() != null) t.putString(PARENT, d.lineage().parentTitle());
        stack.getOrCreateTag().put(TAG, t);
    }

    /** Pilha só para exibição (ícone do tipo), sem identidade de documento. */
    public static ItemStack iconStack(DocumentType type) {
        ItemStack stack = new ItemStack(br.com.closelook.registry.ModItems.DOCUMENT.get());
        CompoundTag t = new CompoundTag();
        t.putString(TYPE, type.name());
        stack.getOrCreateTag().put(TAG, t);
        return stack;
    }

    /** Resultado da receita de cópia: aponta para o documento de origem até ser materializado. */
    public static void markPendingCopy(ItemStack stack, ItemStack source) {
        CompoundTag src = tag(source);
        CompoundTag t = new CompoundTag();
        t.putUUID(PENDING, documentId(source));
        if (src != null) {
            t.putString(TYPE, src.getString(TYPE));
            t.putString(TITLE, src.getString(TITLE));
            t.putString(PARENT, src.getString(TITLE));
        }
        stack.getOrCreateTag().put(TAG, t);
    }

    /** Volta a ser papel em branco (ex.: cópia cuja origem não existe mais). */
    public static void clear(ItemStack stack) {
        if (stack.getTag() != null) {
            stack.getTag().remove(TAG);
            if (stack.getTag().isEmpty()) stack.setTag(null);
        }
    }

    // ------------------------------------------------------------------ comportamento

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return isBlank(stack) ? 16 : 1;
    }

    @Override
    public Component getName(ItemStack stack) {
        String title = cachedTitle(stack);
        if (pendingCopyOf(stack) != null) return Component.translatable("item.closelook.document.copy_of", title);
        if (documentId(stack) != null && !title.isEmpty()) return Component.literal(title);
        return super.getName(stack);
    }

    @Override
    public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext ctx) {
        // Agachado com um documento: prende na parede (face lateral) ou empilha sobre a superfície (face de cima).
        Player player = ctx.getPlayer();
        ItemStack stack = ctx.getItemInHand();
        if (player == null || !player.isShiftKeyDown() || documentId(stack) == null) return net.minecraft.world.InteractionResult.PASS;
        net.minecraft.core.Direction face = ctx.getClickedFace();
        if (face == net.minecraft.core.Direction.DOWN) return net.minecraft.world.InteractionResult.PASS;
        if (ctx.getLevel().isClientSide) return net.minecraft.world.InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer sp)
            br.com.closelook.core.WorldDocuments.place(sp, stack, ctx.getClickedPos(), face, ctx.getClickLocation());
        return net.minecraft.world.InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            int slot = hand == InteractionHand.OFF_HAND ? net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND
                    : player.getInventory().selected;
            boolean blank = isBlank(stack);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                    br.com.closelook.client.ClientPacketHandler.useDocumentItem(slot, blank));
        } else if (player instanceof ServerPlayer sp && pendingCopyOf(stack) != null) {
            br.com.closelook.core.DocumentService.materialize(sp, stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void onCraftedBy(ItemStack stack, Level level, Player player) {
        if (!level.isClientSide && player instanceof ServerPlayer sp && pendingCopyOf(stack) != null)
            br.com.closelook.core.DocumentService.materialize(sp, stack);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        // Garante identidade própria para cópias que chegaram ao inventário sem passar pela mesa de trabalho.
        if (!level.isClientSide && entity instanceof ServerPlayer sp && pendingCopyOf(stack) != null)
            br.com.closelook.core.DocumentService.materialize(sp, stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        CompoundTag t = tag(stack);
        if (t == null) {
            lines.add(Component.translatable("item.closelook.document.blank_hint").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (t.contains(TYPE))
            lines.add(Component.translatable(DocumentType.byName(t.getString(TYPE)).translationKey()).withStyle(ChatFormatting.GRAY));
        if (t.hasUUID(PENDING)) {
            lines.add(Component.translatable("item.closelook.document.pending").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        if (t.contains(STATE)) {
            DocumentState state;
            try {
                state = DocumentState.valueOf(t.getString(STATE));
            } catch (IllegalArgumentException e) {
                state = DocumentState.ORIGINAL;
            }
            lines.add(Component.translatable(state.translationKey()).withStyle(ChatFormatting.DARK_AQUA));
        }
        if (t.contains(PARENT))
            lines.add(Component.translatable("item.closelook.document.copied_from", t.getString(PARENT)).withStyle(ChatFormatting.DARK_GRAY));
        if (t.hasUUID(ID)) lines.add(Component.translatable("item.closelook.document.place_hint").withStyle(ChatFormatting.DARK_GRAY));
        if (flag.isAdvanced() && t.hasUUID(ID))
            lines.add(Component.literal(t.getUUID(ID).toString()).withStyle(ChatFormatting.DARK_GRAY));
    }
}
