package br.com.closelook.lab;

import br.com.closelook.item.LiquidVesselItem;
import br.com.closelook.world.Drink;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Bico de gás com suporte: prende um tubo de ensaio e ferve o que está nele. No ponto ({@link #READY}), sobra só o
 * extrato e toca um sininho; sem gás no botijão encaixado, não acende; esquecido no fogo até {@link #BURNT}, vira resíduo.
 */
public class BurnerBlockEntity extends SyncedBlockEntity {
    public static final int READY = 20 * 10, WARN = 20 * 20, BURNT = 20 * 28;
    private ItemStack tube = ItemStack.EMPTY;
    private int heat;
    /** Botijão encaixado do lado. */
    private ItemStack gas = ItemStack.EMPTY;

    public BurnerBlockEntity(BlockPos pos, BlockState state) {
        super(Lab.BURNER_BE.get(), pos, state);
    }

    public ItemStack tube() {
        return tube;
    }

    public ItemStack gas() {
        return gas;
    }

    public int heat() {
        return heat;
    }

    public boolean lit() {
        return getBlockState().getValue(BurnerBlock.LIT);
    }

    private void light(boolean on) {
        if (lit() == on) return;
        level.setBlock(worldPosition, getBlockState().setValue(BurnerBlock.LIT, on), 3);
        level.playSound(null, worldPosition, on ? SoundEvents.FLINTANDSTEEL_USE : SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5f, on ? 1.3f : 1.8f);
    }

    public void interact(Player p, InteractionHand hand) {
        ItemStack held = p.getItemInHand(hand);
        // Botijão na mão: encaixa, ou troca pelo que está ali.
        if (held.getItem() instanceof GasCanisterItem) {
            ItemStack old = gas;
            gas = held.split(1);
            if (!old.isEmpty()) {
                if (p.getItemInHand(hand).isEmpty()) p.setItemInHand(hand, old);
                else give(p, old);
            }
            level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.4f, 1.8f);
            p.displayClientMessage(Component.translatable("closelook.gas.attached", GasCanisterItem.percent(gas)).withStyle(ChatFormatting.AQUA), true);
            changed();
            return;
        }
        if (held.isEmpty() && p.isShiftKeyDown() && tube.isEmpty() && !gas.isEmpty()) {
            light(false);
            p.setItemInHand(hand, gas);
            gas = ItemStack.EMPTY;
            level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.4f, 1.8f);
            changed();
            return;
        }
        if (held.getItem() instanceof LiquidVesselItem v && !v.vial && tube.isEmpty()) {
            if (!Drink.filled(held)) {
                p.displayClientMessage(Component.translatable("closelook.burner.empty_tube").withStyle(ChatFormatting.GRAY), true);
                return;
            }
            tube = held.split(1);
            heat = 0;
            level.playSound(null, worldPosition, SoundEvents.GLASS_PLACE, SoundSource.BLOCKS, 0.5f, 1.8f);
            changed();
            return;
        }
        // Agachado, ou no ponto: apaga o fogo e entrega o tubo.
        if (!tube.isEmpty() && (p.isShiftKeyDown() || heat >= READY)) {
            light(false);
            ItemStack out = tube;
            tube = ItemStack.EMPTY;
            heat = 0;
            if (p.getItemInHand(hand).isEmpty()) p.setItemInHand(hand, out);
            else give(p, out);
            level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.5f, 1.5f);
            changed();
            return;
        }
        if (lit() && !tube.isEmpty()) {
            p.displayClientMessage(Component.translatable("closelook.burner.heating", heat * 100 / READY).withStyle(ChatFormatting.GOLD), true);
            return;
        }
        if (!lit() && GasCanisterItem.left(gas) <= 0) {
            p.displayClientMessage(Component.translatable(gas.isEmpty() ? "closelook.gas.none" : "closelook.gas.empty").withStyle(ChatFormatting.YELLOW), true);
            level.playSound(null, worldPosition, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 0.4f, 1.7f);
            return;
        }
        light(!lit());
        if (tube.isEmpty()) p.displayClientMessage(Component.translatable("closelook.burner.hint").withStyle(ChatFormatting.GRAY), true);
    }

    private int burning;

    public void tick() {
        if (!lit()) return;
        if (!level.isClientSide && ++burning % 20 == 0) {
            GasCanisterItem.set(gas, GasCanisterItem.left(gas) - 1);
            setChanged();
            if (GasCanisterItem.left(gas) <= 0) {
                light(false);
                changed();
                return;
            }
        }
        if (tube.isEmpty()) return;
        if (level.isClientSide) {
            heat++;
            particles();
            return;
        }
        heat++;
        if (heat % 20 == 0) {
            setChanged();
            level.playSound(null, worldPosition, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundSource.BLOCKS, 0.25f, 1.6f);
        }
        if (heat == READY) ready();
        if (heat == WARN) level.playSound(null, worldPosition, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.25f, 1.6f);
        if (heat == BURNT) burn();
    }

    /** Chegou ao ponto (também usado nos testes). */
    public void ready() {
        heat = Math.max(heat, READY);
        ItemStack out = Chemistry.distill(tube);
        if (out.isEmpty()) {
            Drink.empty(tube);
            light(false);
        } else {
            CompoundTag t = tube.getTagElement(Drink.TAG);
            if (t != null) t.remove("Add");
            Drink.fill(tube, out);
        }
        level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 0.8f, 1.5f);
        changed();
    }

    public void burn() {
        Drink.fill(tube, Chemistry.waste());
        light(false);
        changed();
    }

    /** Bolhas fervendo, vapor e, perto de queimar, fumaça escura. */
    private void particles() {
        double x = worldPosition.getX() + 0.5, y = worldPosition.getY() + 0.82, z = worldPosition.getZ() + 0.5;
        if (heat % 4 == 0) level.addParticle(ParticleTypes.BUBBLE_POP, x + (level.random.nextDouble() - 0.5) * 0.06, y - 0.12, z + (level.random.nextDouble() - 0.5) * 0.06, 0, 0.02, 0);
        if (heat > READY / 2 && heat % 10 == 0) level.addParticle(heat > WARN ? ParticleTypes.SMOKE : ParticleTypes.POOF, x, y, z, 0, 0.03, 0);
        if (heat > WARN && heat % 3 == 0) level.addParticle(ParticleTypes.SMOKE, x, y, z, 0, 0.04, 0);
    }

    public void dropContents() {
        drop(tube);
        drop(gas);
        tube = ItemStack.EMPTY;
        gas = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        t.put("tube", tube.save(new CompoundTag()));
        t.putInt("heat", heat);
        t.put("gas", gas.save(new CompoundTag()));
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        tube = ItemStack.of(t.getCompound("tube"));
        heat = t.getInt("heat");
        gas = ItemStack.of(t.getCompound("gas"));
    }
}
