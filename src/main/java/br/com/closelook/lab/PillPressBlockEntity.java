package br.com.closelook.lab;

import br.com.closelook.item.LiquidVesselItem;
import br.com.closelook.world.Drink;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Prensa de comprimidos: um tubo de produto e um açúcar rendem {@link #BATCH} comprimidos (à mão, só um). Um corante
 * pinta a próxima leva, e aí a cor deles não entrega mais o que há dentro.
 */
public class PillPressBlockEntity extends PharmacyBlock.Device {
    public static final int BATCH = 4, TICKS = 20 * 3;
    private ItemStack product = ItemStack.EMPTY, output = ItemStack.EMPTY;
    private boolean sugar;
    private int dye = -1, progress = -1;
    private String maker = "";

    public PillPressBlockEntity(BlockPos pos, BlockState state) {
        super(Lab.PILL_PRESS_BE.get(), pos, state);
    }

    public ItemStack product() {
        return product;
    }

    public ItemStack output() {
        return output;
    }

    public int dye() {
        return dye;
    }

    /** Ticks desde que começou a prensar; -1 parada. */
    public int progress() {
        return progress;
    }

    private void say(Player p, String key, ChatFormatting color, Object... args) {
        p.displayClientMessage(Component.translatable("closelook.press." + key, args).withStyle(color), true);
    }

    @Override
    public void interact(Player p, InteractionHand hand) {
        ItemStack held = p.getItemInHand(hand);
        if (!output.isEmpty()) {
            give(p, output);
            output = ItemStack.EMPTY;
            level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6f, 1.3f);
            changed();
            return;
        }
        if (progress >= 0) {
            say(p, "busy", ChatFormatting.AQUA);
            return;
        }
        boolean free = p.getAbilities().instabuild;
        ItemStack in = Drink.contents(held);
        if (held.getItem() instanceof LiquidVesselItem && Drink.filled(held)) {
            Chemistry.Kind k = Chemistry.kind(in);
            if (!product.isEmpty()) say(p, "has_product", ChatFormatting.YELLOW);
            else if (k == null || k == Chemistry.Kind.BLOOD || k == Chemistry.Kind.SOFTENER) say(p, "bad_product", ChatFormatting.YELLOW);
            else {
                product = in.copy();
                maker = p.getName().getString();
                if (!free) Drink.empty(held);
                put(p, SoundEvents.BOTTLE_EMPTY);
            }
            return;
        }
        if (held.is(Items.SUGAR) && !sugar) {
            sugar = true;
            if (!free) held.shrink(1);
            put(p, SoundEvents.SAND_PLACE);
            return;
        }
        if (held.getItem() instanceof DyeItem d) {
            float[] c = d.getDyeColor().getTextureDiffuseColors();
            dye = (int) (c[0] * 255) << 16 | (int) (c[1] * 255) << 8 | (int) (c[2] * 255);
            if (!free) held.shrink(1);
            put(p, SoundEvents.DYE_USE);
            return;
        }
        if (product.isEmpty() || !sugar) {
            say(p, product.isEmpty() ? sugar ? "needs_product" : "needs_both" : "needs_sugar", ChatFormatting.GRAY);
            return;
        }
        progress = 0;
        changed();
    }

    private void put(Player p, net.minecraft.sounds.SoundEvent sound) {
        level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, 0.7f, 1.4f);
        say(p, product.isEmpty() ? sugar ? "needs_product" : "needs_both" : sugar ? "ready" : "needs_sugar", ChatFormatting.GREEN);
        changed();
    }

    @Override
    public void tick() {
        if (progress < 0) return;
        progress++;
        if (level.isClientSide) return;
        if (progress % 15 == 8) level.playSound(null, worldPosition, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.25f, 1.7f);
        if (progress >= TICKS) finish();
    }

    /** Termina já (também usado nos testes). */
    public void finish() {
        output = new ItemStack(Lab.PILL.get(), BATCH);
        Drink.fill(output, product);
        Drink.setFiller(output, maker);
        if (dye >= 0) PillItem.setDye(output, dye);
        product = ItemStack.EMPTY;
        sugar = false;
        dye = -1;
        progress = -1;
        level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.6f, 1.5f);
        changed();
    }

    @Override
    public void dropContents() {
        drop(output);
        if (sugar) drop(new ItemStack(Items.SUGAR));
        output = ItemStack.EMPTY;
        sugar = false;
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        t.put("product", product.save(new CompoundTag()));
        t.put("output", output.save(new CompoundTag()));
        t.putBoolean("sugar", sugar);
        t.putInt("dye", dye);
        t.putInt("progress", progress);
        t.putString("maker", maker);
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        product = ItemStack.of(t.getCompound("product"));
        output = ItemStack.of(t.getCompound("output"));
        sugar = t.getBoolean("sugar");
        dye = t.contains("dye") ? t.getInt("dye") : -1;
        progress = t.contains("progress") ? t.getInt("progress") : -1;
        maker = t.getString("maker");
    }
}
