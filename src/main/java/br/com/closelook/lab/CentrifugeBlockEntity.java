package br.com.closelook.lab;

import br.com.closelook.item.SampleItem;
import br.com.closelook.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Centrífuga: recebe uma amostra (ou uma lâmina), gira e separa em duas amostras — só o DNA e só a química —, que servem
 * para o analisador ou para outras lâminas. Um tubo com extrato de vários compostos sai em tubos puros. Da lâmina com vírus sai a assinatura inteira de quem o originou.
 */
public class CentrifugeBlockEntity extends SyncedBlockEntity {
    public static final int SPIN_TICKS = 20 * 12;
    private ItemStack input = ItemStack.EMPTY;
    private final List<ItemStack> output = new ArrayList<>();
    private int progress;
    /** Giro do rotor, só no cliente. */
    public float angle, lastAngle, speed;
    /** Tampa, só no cliente: 0 aberta, 1 fechada. */
    public float lid, lastLid;

    public CentrifugeBlockEntity(BlockPos pos, BlockState state) {
        super(Lab.CENTRIFUGE_BE.get(), pos, state);
    }

    public boolean spinning() {
        return !input.isEmpty();
    }

    /** Quanto já girou, de 0 a 99; 100 com as amostras prontas para tirar; -1 parada. */
    public int percent() {
        return !output.isEmpty() ? 100 : input.isEmpty() ? -1 : Math.min(99, progress * 100 / SPIN_TICKS);
    }

    public List<ItemStack> output() {
        return output;
    }

    /** O que sai desta amostra: primeiro o DNA, depois a química (só as partes que existem). */
    public static List<ItemStack> separate(ItemStack in) {
        List<ItemStack> out = Chemistry.split(in);
        if (!out.isEmpty()) return out;
        SampleItem.Data d = in.getItem() instanceof SlideItem ? SlideItem.sample(in) : SampleItem.read(in);
        Virus v = in.getItem() instanceof SlideItem ? SlideItem.virus(in) : null;
        if (d == null) return out;
        String dna = v != null ? v.donor() : d.dnaName(), code = d.code().replaceAll("-[DQ]$", "");
        List<SampleItem.Liquid> liquids = new ArrayList<>(d.liquids());
        if (in.getItem() instanceof SlideItem) for (SlideItem.Drop r : SlideItem.drops(in)) liquids.add(new SampleItem.Liquid(r.key(), r.name()));
        if (!dna.isEmpty()) out.add(sample(new SampleItem.Data(code + "-D", d.source(), List.of(), dna)));
        if (!liquids.isEmpty()) out.add(sample(new SampleItem.Data(code + "-Q", d.source(), liquids, "")));
        return out;
    }

    private static ItemStack sample(SampleItem.Data d) {
        ItemStack s = new ItemStack(ModItems.SAMPLE.get());
        SampleItem.write(s, d);
        return s;
    }

    public void interact(Player p, InteractionHand hand) {
        if (!output.isEmpty()) {
            for (ItemStack s : output) give(p, s);
            output.clear();
            level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6f, 1.2f);
            changed();
            return;
        }
        if (spinning()) {
            p.displayClientMessage(Component.translatable("closelook.centrifuge.spinning", progress * 100 / SPIN_TICKS).withStyle(ChatFormatting.AQUA), true);
            return;
        }
        ItemStack held = p.getItemInHand(hand);
        if (separate(held).isEmpty() || !SlideItem.stacked(held).isEmpty()) {
            p.displayClientMessage(Component.translatable("closelook.centrifuge.idle").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        if (held.getItem() instanceof SampleItem && SampleItem.spoiled(held, level.getGameTime())) {
            p.displayClientMessage(Component.translatable("closelook.sample.spoiled").withStyle(ChatFormatting.RED), true);
            return;
        }
        input = held.split(1);
        progress = 0;
        level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.5f, 1.6f);
        changed();
    }

    public void tick() {
        if (level.isClientSide) {
            // a tampa fecha antes de o rotor andar e só abre depois que ele para
            lastLid = lid;
            lid = Math.max(0, Math.min(1, lid + (spinning() || speed > 0 ? 0.125f : -0.1f)));
            speed += spinning() && lid >= 1 ? 1.5f : -2f;
            speed = Math.max(0, Math.min(48, speed));
            lastAngle = angle;
            angle += speed;
            return;
        }
        if (input.isEmpty()) return;
        progress++;
        if (progress % 10 == 0) level.playSound(null, worldPosition, SoundEvents.MINECART_RIDING, SoundSource.BLOCKS, 0.12f, 1.9f);
        // o número da tela anda de segundo em segundo
        if (progress % 20 == 0) changed();
        if (progress >= SPIN_TICKS) finish();
    }

    /** Termina já (também usado nos testes). */
    public void finish() {
        output.addAll(separate(input));
        // A lâmina volta: com o vírus como estava, ou vazia se era só uma amostra.
        if (input.getItem() instanceof SlideItem) {
            ItemStack s = input.copy();
            if (SlideItem.virus(s) == null) SlideItem.clean(s);
            output.add(s);
        }
        input = ItemStack.EMPTY;
        progress = 0;
        level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.8f, 1.3f);
        changed();
    }

    /** A tampa aberta passa do topo do bloco. */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return new net.minecraft.world.phys.AABB(worldPosition).expandTowards(0, 0.3, 0);
    }

    public void dropContents() {
        drop(input);
        output.forEach(this::drop);
        input = ItemStack.EMPTY;
        output.clear();
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        t.put("input", input.save(new CompoundTag()));
        ListTag l = new ListTag();
        for (ItemStack s : output) l.add(s.save(new CompoundTag()));
        t.put("output", l);
        t.putInt("progress", progress);
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        input = ItemStack.of(t.getCompound("input"));
        output.clear();
        ListTag l = t.getList("output", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) output.add(ItemStack.of(l.getCompound(i)));
        progress = t.getInt("progress");
    }
}
