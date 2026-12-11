package br.com.closelook.item;

import br.com.closelook.archive.ArchiveFolder;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Inventory;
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
 * Pasta de arquivo. Em branco, serve para criar uma pasta (nome escolhido pelo jogador); com
 * identidade, guarda só o UUID e o nome (cache). É o único item aceito pelo Bloco de Arquivo.
 */
public class ArchiveFolderItem extends Item {
    public static final String TAG = "closelook_folder";
    private static final String ID = "id", NAME = "name", COUNT = "count", OWNER = "owner";

    public ArchiveFolderItem(Properties props) {
        super(props);
    }

    private static CompoundTag tag(ItemStack stack) {
        CompoundTag t = stack.getTag();
        return t != null && t.contains(TAG) ? t.getCompound(TAG) : null;
    }

    public static boolean isFolder(ItemStack stack) {
        return stack.getItem() instanceof ArchiveFolderItem;
    }

    @Nullable
    public static UUID folderId(ItemStack stack) {
        if (!isFolder(stack)) return null;
        CompoundTag t = tag(stack);
        return t != null && t.hasUUID(ID) ? t.getUUID(ID) : null;
    }

    public static boolean isBlank(ItemStack stack) {
        return isFolder(stack) && folderId(stack) == null;
    }

    public static void bind(ItemStack stack, ArchiveFolder f) {
        CompoundTag t = new CompoundTag();
        t.putUUID(ID, f.id);
        t.putString(NAME, f.name);
        t.putInt(COUNT, f.entries.size());
        t.putString(OWNER, f.ownerName == null ? "" : f.ownerName);
        stack.getOrCreateTag().put(TAG, t);
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return isBlank(stack) ? 16 : 1;
    }

    @Override
    public Component getName(ItemStack stack) {
        CompoundTag t = tag(stack);
        if (t != null && t.hasUUID(ID) && !t.getString(NAME).isEmpty())
            return Component.translatable("item.closelook.archive_folder.named", t.getString(NAME));
        return super.getName(stack);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            int slot = hand == InteractionHand.OFF_HAND ? Inventory.SLOT_OFFHAND : player.getInventory().selected;
            boolean blank = isBlank(stack);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.ClientPacketHandler.useFolderItem(slot, blank));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        CompoundTag t = tag(stack);
        if (t == null || !t.hasUUID(ID)) {
            lines.add(Component.translatable("item.closelook.archive_folder.blank_hint").withStyle(ChatFormatting.GRAY));
            return;
        }
        lines.add(Component.translatable("item.closelook.archive_folder.count", t.getInt(COUNT)).withStyle(ChatFormatting.GRAY));
        if (!t.getString(OWNER).isEmpty())
            lines.add(Component.translatable("closelook.document.owner", t.getString(OWNER)).withStyle(ChatFormatting.DARK_GRAY));
        if (flag.isAdvanced()) lines.add(Component.literal(t.getUUID(ID).toString()).withStyle(ChatFormatting.DARK_GRAY));
    }
}
