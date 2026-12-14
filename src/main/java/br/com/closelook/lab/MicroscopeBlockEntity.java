package br.com.closelook.lab;

import br.com.closelook.item.SampleItem;
import br.com.closelook.world.Liquids;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;
import java.util.TreeSet;

/** Microscópio: guarda uma lâmina (ou uma pilha). Clique com a lâmina põe; clique olha; agachado tira. */
public class MicroscopeBlockEntity extends SyncedBlockEntity {
    private ItemStack slide = ItemStack.EMPTY;

    public MicroscopeBlockEntity(BlockPos pos, BlockState state) {
        super(Lab.MICROSCOPE_BE.get(), pos, state);
    }

    public ItemStack slide() {
        return slide;
    }

    /** O clique abre a visão (em vez de pôr, pingar ou tirar). */
    public boolean opens(Player p) {
        ItemStack held = p.getMainHandItem();
        return !slide.isEmpty() && !p.isShiftKeyDown() && !(held.getItem() instanceof SlideItem) && !(held.getItem() instanceof SampleItem)
                && SlideItem.liquidOf(held) == null;
    }

    public void interact(Player p, InteractionHand hand) {
        ItemStack held = p.getItemInHand(hand);
        if (p.isShiftKeyDown()) {
            if (slide.isEmpty()) return;
            give(p, slide);
            slide = ItemStack.EMPTY;
            level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.5f, 1.5f);
            changed();
            return;
        }
        if (held.getItem() instanceof SlideItem) {
            if (slide.isEmpty()) slide = held.split(1);
            else if (SlideItem.pileUp(slide, held, level.getGameTime())) held.shrink(1);
            else {
                p.displayClientMessage(Component.translatable("closelook.slide.pile_full"), true);
                return;
            }
            level.playSound(null, worldPosition, SoundEvents.GLASS_PLACE, SoundSource.BLOCKS, 0.5f, 1.8f);
            changed();
            return;
        }
        if (slide.isEmpty()) p.displayClientMessage(Component.translatable("closelook.microscope.empty").withStyle(ChatFormatting.GRAY), true);
        else if (!held.isEmpty() && SlideItem.load(slide, held, p)) changed();
    }

    /** Cores que a química da lâmina oferece para montar um vírus. */
    public static Set<Integer> palette(ItemStack slide) {
        Set<Integer> out = new TreeSet<>();
        SampleItem.Data d = SlideItem.sample(slide);
        if (d != null) for (SampleItem.Liquid l : d.liquids()) for (int c : Liquids.colorCode(l.key())) out.add(c);
        for (SlideItem.Drop r : SlideItem.drops(slide)) for (int c : Liquids.colorCode(r.key())) out.add(c);
        return out;
    }

    /** Monta (ou refaz) o vírus da lâmina. A assinatura fica a de quem deu o DNA; sem DNA na lâmina, a de quem montou. */
    public boolean build(Player p, Virus wanted) {
        Set<Integer> colors = palette(slide);
        if (slide.isEmpty() || !colors.contains(wanted.body()) || !colors.contains(wanted.spots()) || !colors.contains(wanted.spikes())) return false;
        Virus old = SlideItem.virus(slide);
        SampleItem.Data d = SlideItem.sample(slide);
        String donor = old != null ? old.donor() : d != null && !d.dnaName().isEmpty() ? d.dnaName() : p.getName().getString();
        SlideItem.setVirus(slide, new Virus(wanted.name(), wanted.shape(), wanted.body(), wanted.spots(), wanted.spikes(), wanted.count(),
                wanted.length(), donor));
        level.playSound(null, worldPosition, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.5f, 1.7f);
        changed();
        return true;
    }

    /** Os efeitos que a química da lâmina (amostra e gotas) causa: são os sintomas do vírus montado nela. */
    public static java.util.List<net.minecraft.world.effect.MobEffect> symptoms(ItemStack slide) {
        Set<net.minecraft.world.effect.MobEffect> out = new java.util.LinkedHashSet<>();
        java.util.List<String> keys = new java.util.ArrayList<>();
        SampleItem.Data d = SlideItem.sample(slide);
        if (d != null) for (SampleItem.Liquid l : d.liquids()) keys.add(l.key());
        for (SlideItem.Drop r : SlideItem.drops(slide)) keys.add(r.key());
        for (String k : keys) for (var e : Chemistry.effects(StripTest.fromKey(k))) if (!e.getEffect().isInstantenous()) out.add(e.getEffect());
        return new java.util.ArrayList<>(out);
    }

    /** Colhe o vírus da lâmina num tubo de ensaio vazio do inventário de quem está olhando. */
    public boolean collect(Player p) {
        Virus v = SlideItem.virus(slide);
        if (v == null) return false;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(br.com.closelook.registry.ModItems.TEST_TUBE.get()) || br.com.closelook.world.Drink.filled(s)) continue;
            ItemStack tube = new ItemStack(s.getItem());
            if (!p.getAbilities().instabuild) s.shrink(1);
            br.com.closelook.world.Drink.fill(tube, Chemistry.culture(v, symptoms(slide)));
            give(p, tube);
            level.playSound(null, worldPosition, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.7f, 1.6f);
            return true;
        }
        p.displayClientMessage(Component.translatable("closelook.virus.need_tube").withStyle(ChatFormatting.YELLOW), true);
        return false;
    }

    /** O exame de sangue: conta para quem sabe de doenças quem examinou, de quem é e o que há nele. */
    public boolean exam(net.minecraft.server.level.ServerPlayer p, ItemStack which) {
        SampleItem.Data d = SlideItem.sample(which);
        if (d == null || !d.blood() || d.dnaName().isEmpty()) return false;
        java.util.List<net.minecraft.world.effect.MobEffect> found = symptoms(which);
        for (var x : br.com.closelook.api.LabExtras.EXAMS) x.examined(p, d.dnaName(), found);
        return true;
    }

    public boolean undo() {
        if (SlideItem.virus(slide) == null) return false;
        SlideItem.setVirus(slide, null);
        changed();
        return true;
    }

    public void dropContents() {
        drop(slide);
        slide = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        t.put("slide", slide.save(new CompoundTag()));
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        slide = ItemStack.of(t.getCompound("slide"));
    }
}
