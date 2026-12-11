package br.com.closelook.item;

import br.com.closelook.character.CharacterKind;
import br.com.closelook.character.CharacterSheet;
import br.com.closelook.character.CharacterStatus;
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
 * Ficha de personagem física. Em branco, empilha e serve para criar uma ficha; preenchida, guarda
 * só o UUID e um cache de nome/tipo/status. Pode ser anexada ao quadro e guardada nas pastas do Arquivo.
 */
public class CharacterSheetItem extends Item {
    public static final String TAG = "closelook_character";
    private static final String ID = "id", NAME = "name", KIND = "kind", STATUS = "status";

    public CharacterSheetItem(Properties props) {
        super(props);
    }

    private static CompoundTag tag(ItemStack stack) {
        CompoundTag t = stack.getTag();
        return t != null && t.contains(TAG) ? t.getCompound(TAG) : null;
    }

    public static boolean isSheet(ItemStack stack) {
        return stack.getItem() instanceof CharacterSheetItem;
    }

    @Nullable
    public static UUID sheetId(ItemStack stack) {
        if (!isSheet(stack)) return null;
        CompoundTag t = tag(stack);
        return t != null && t.hasUUID(ID) ? t.getUUID(ID) : null;
    }

    public static boolean isBlank(ItemStack stack) {
        return isSheet(stack) && sheetId(stack) == null;
    }

    public static void bind(ItemStack stack, CharacterSheet c) {
        CompoundTag t = new CompoundTag();
        t.putUUID(ID, c.id);
        t.putString(NAME, c.name);
        t.putString(KIND, c.kind.name());
        t.putString(STATUS, c.status.name());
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
            return Component.translatable("item.closelook.character_sheet.named", t.getString(NAME));
        return super.getName(stack);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            int slot = hand == InteractionHand.OFF_HAND ? Inventory.SLOT_OFFHAND : player.getInventory().selected;
            boolean blank = isBlank(stack);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                    br.com.closelook.client.ClientPacketHandler.useCharacterItem(slot, blank));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        CompoundTag t = tag(stack);
        if (t == null || !t.hasUUID(ID)) {
            lines.add(Component.translatable("item.closelook.character_sheet.blank_hint").withStyle(ChatFormatting.GRAY));
            return;
        }
        lines.add(Component.translatable(CharacterKind.byName(t.getString(KIND)).translationKey()).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(CharacterStatus.byName(t.getString(STATUS)).translationKey()).withStyle(ChatFormatting.DARK_AQUA));
        if (flag.isAdvanced()) lines.add(Component.literal(t.getUUID(ID).toString()).withStyle(ChatFormatting.DARK_GRAY));
    }
}
