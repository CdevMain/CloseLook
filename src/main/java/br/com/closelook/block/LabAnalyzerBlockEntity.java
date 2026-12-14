package br.com.closelook.block;

import br.com.closelook.item.LabReportItem;
import br.com.closelook.item.SampleItem;
import br.com.closelook.registry.ModBlockEntities;
import br.com.closelook.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Análise demorada de uma amostra; ao fim, o laudo genético fica pronto para retirar. */
public class LabAnalyzerBlockEntity extends BlockEntity {
    /** Quinze minutos de jogo, em todos os tipos de leitura. */
    public static final int ANALYSIS_TICKS = 20 * 60 * 15;
    private ItemStack sample = ItemStack.EMPTY;
    private ItemStack report = ItemStack.EMPTY;
    private int progress;
    /** Quem colocou a amostra: dono do papel do laudo e idioma do texto. */
    private java.util.UUID owner;
    private String ownerName = "";
    private boolean portuguese = true;

    public LabAnalyzerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LAB_ANALYZER.get(), pos, state);
    }

    public static boolean admin(Player p) {
        if (p.getAbilities().instabuild && p.hasPermissions(2)) return true;
        if (p instanceof ServerPlayer sp) return br.com.closelook.admin.AdminPermissions.isAdmin(sp);
        return p.hasPermissions(2);
    }

    public ItemStack sample() {
        return sample;
    }

    public ItemStack report() {
        return report;
    }

    public int progress() {
        return progress;
    }

    public void interact(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!report.isEmpty()) {
            ItemStack out = report;
            report = ItemStack.EMPTY;
            if (!player.getInventory().add(out)) player.drop(out, false);
            level.playSound(null, worldPosition, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.BLOCKS, 0.8f, 1.2f);
            changed();
            return;
        }
        if (!sample.isEmpty()) {
            int pct = progress * 100 / ANALYSIS_TICKS;
            int left = (ANALYSIS_TICKS - progress) / 20;
            player.displayClientMessage(Component.translatable("closelook.lab.working", SampleItem.read(sample) == null ? "?"
                    : SampleItem.read(sample).code(), pct, left / 60, String.format("%02d", left % 60)).withStyle(ChatFormatting.AQUA), true);
            return;
        }
        if (held.getItem() instanceof SampleItem && SampleItem.spoiled(held, level.getGameTime())) {
            player.displayClientMessage(Component.translatable("closelook.sample.spoiled").withStyle(ChatFormatting.RED), true);
            return;
        }
        if (held.getItem() instanceof SampleItem && SampleItem.read(held) != null) {
            sample = held.split(1);
            progress = 0;
            owner = player.getUUID();
            ownerName = player.getName().getString();
            portuguese = !(player instanceof ServerPlayer sp) || br.com.closelook.core.LabService.portuguese(sp);
            level.playSound(null, worldPosition, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.7f, 1.4f);
            player.displayClientMessage(Component.translatable("closelook.lab.started", SampleItem.read(sample).code(),
                    ANALYSIS_TICKS / 1200).withStyle(ChatFormatting.AQUA), true);
            changed();
            return;
        }
        player.displayClientMessage(Component.translatable("closelook.lab.idle").withStyle(ChatFormatting.GRAY), true);
    }

    public void serverTick() {
        if (sample.isEmpty()) return;
        progress++;
        if (level instanceof ServerLevel sl && progress % 40 == 0) {
            sl.sendParticles(ParticleTypes.BUBBLE_POP, worldPosition.getX() + 0.5, worldPosition.getY() + 0.9, worldPosition.getZ() + 0.5,
                    3, 0.15, 0.05, 0.15, 0.01);
            if (progress % 200 == 0)
                level.playSound(null, worldPosition, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 0.25f, 1.8f);
        }
        if (progress < ANALYSIS_TICKS) {
            if (progress % 100 == 0) setChanged();
            // A porcentagem da tela acompanha a análise.
            if (progress % 20 == 0) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
            return;
        }
        finish();
    }

    /** Termina a análise já (também usado nos testes). */
    public void finish() {
        SampleItem.Data d = SampleItem.read(sample);
        ItemStack analyzed = sample;
        sample = ItemStack.EMPTY;
        progress = 0;
        if (d != null && level.getServer() != null) {
            // O laudo sai como papel do Close Look, só de leitura.
            report = br.com.closelook.core.LabService.reportPaper(level.getServer(), owner == null ? new java.util.UUID(0, 0) : owner,
                    ownerName.isEmpty() ? "Laboratório" : ownerName, portuguese, LabReportItem.fromSample(d, System.currentTimeMillis()));
            // A amostra analisada vai presa ao laudo.
            var docs = br.com.closelook.document.DocumentStorage.get(level.getServer());
            java.util.UUID id = br.com.closelook.item.DocumentItem.documentId(report);
            var paper = id == null ? null : docs.get(id);
            if (paper != null) {
                paper.attachments().add(analyzed.save(new CompoundTag()));
                docs.put(paper);
            }
        }
        level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 1f, 1.6f);
        changed();
    }

    private void changed() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        BlockState s = getBlockState();
        boolean working = !sample.isEmpty();
        if (s.hasProperty(LabAnalyzerBlock.WORKING) && s.getValue(LabAnalyzerBlock.WORKING) != working)
            level.setBlock(worldPosition, s.setValue(LabAnalyzerBlock.WORKING, working), 3);
    }

    public void dropContents() {
        if (level == null) return;
        if (!sample.isEmpty()) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), sample);
        if (!report.isEmpty()) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), report);
        sample = ItemStack.EMPTY;
        report = ItemStack.EMPTY;
    }

    /** Porcentagem da análise (0 a 100); -1 sem amostra; 100 com o laudo pronto. */
    public int percent() {
        if (!report.isEmpty()) return 100;
        return sample.isEmpty() ? -1 : Math.min(99, progress * 100 / ANALYSIS_TICKS);
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        if (!sample.isEmpty()) t.put("sample", sample.save(new CompoundTag()));
        if (!report.isEmpty()) t.put("report", report.save(new CompoundTag()));
        t.putInt("progress", progress);
        if (owner != null) t.putUUID("owner", owner);
        t.putString("ownerName", ownerName);
        t.putBoolean("pt", portuguese);
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        sample = t.contains("sample") ? ItemStack.of(t.getCompound("sample")) : ItemStack.EMPTY;
        report = t.contains("report") ? ItemStack.of(t.getCompound("report")) : ItemStack.EMPTY;
        progress = t.getInt("progress");
        owner = t.hasUUID("owner") ? t.getUUID("owner") : null;
        ownerName = t.getString("ownerName");
        portuguese = !t.contains("pt") || t.getBoolean("pt");
    }
}
