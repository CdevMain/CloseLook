package br.com.closelook.entity;

import br.com.closelook.core.WorldDocuments;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.world.PaperHolder;
import br.com.closelook.world.PaperSheet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Pilha de documentos sobre uma superfície. Cada papel mantém o item inteiro (identidade, conteúdo e
 * referências) e uma semente que dá pequenas variações de rotação, posição e textura ao desenho.
 * Clique com documento na mão: empilha. Clique vazio: lista os papéis. Agachado e vazio: pega o de cima.
 */
public class DocumentPileEntity extends Entity implements PaperHolder {
    private static final EntityDataAccessor<CompoundTag> DATA_SHEETS = SynchedEntityData.defineId(DocumentPileEntity.class,
            EntityDataSerializers.COMPOUND_TAG);
    private final List<PaperSheet> sheets = new ArrayList<>();

    public DocumentPileEntity(EntityType<? extends DocumentPileEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    private void sync() {
        CompoundTag t = new CompoundTag();
        ListTag l = new ListTag();
        sheets.forEach(s -> l.add(s.display()));
        t.put("s", l);
        entityData.set(DATA_SHEETS, t);
        refreshDimensions();
    }

    /** Área clicável do tamanho da pilha desenhada (papéis girados e livros com espessura). */
    @Override
    public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
        return net.minecraft.world.entity.EntityDimensions.scalable(br.com.closelook.world.PileLayout.hitWidth(display()),
                br.com.closelook.world.PileLayout.hitHeight(display()));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_SHEETS.equals(key)) refreshDimensions();
    }

    /** Papéis como o cliente os vê (de baixo para cima). */
    public List<CompoundTag> display() {
        CompoundTag t = entityData.get(DATA_SHEETS);
        if (t != shownOf) {
            ListTag l = t.getList("s", Tag.TAG_COMPOUND);
            List<CompoundTag> out = new ArrayList<>();
            for (int i = 0; i < l.size(); i++) out.add(l.getCompound(i));
            shown = java.util.Collections.unmodifiableList(out);
            shownOf = t;
            places = null;
        }
        return shown;
    }

    private CompoundTag shownOf;
    private List<CompoundTag> shown;
    private float[][] places;

    /** Lugar de cada folha na pilha (ver {@link br.com.closelook.world.PileLayout#place}), calculado uma vez por mudança. */
    public float[] place(int i) {
        List<CompoundTag> d = display();
        if (places == null) {
            float[] bases = br.com.closelook.world.PileLayout.bases(d);
            places = new float[d.size()][];
            for (int k = 0; k < places.length; k++) places[k] = br.com.closelook.world.PileLayout.place(d, bases, k);
        }
        return places[i];
    }

    public boolean isFull() {
        return sheets.size() >= WorldDocuments.MAX_PILE;
    }

    public void add(PaperSheet s) {
        if (isFull() || sheet(s.document()) != null) return;
        sheets.add(s);
        sync();
    }

    @Override
    public List<PaperSheet> sheets() {
        return Collections.unmodifiableList(sheets);
    }

    @Override
    public void replace(PaperSheet s) {
        for (int i = 0; i < sheets.size(); i++)
            if (sheets.get(i).document().equals(s.document())) {
                sheets.set(i, s);
                sync();
                return;
            }
    }

    @Nullable
    @Override
    public PaperSheet remove(UUID document) {
        for (int i = 0; i < sheets.size(); i++)
            if (sheets.get(i).document().equals(document)) {
                PaperSheet s = sheets.remove(i);
                sync();
                if (sheets.isEmpty()) discard();
                return s;
            }
        return null;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(DATA_SHEETS, new CompoundTag());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        sheets.clear();
        ListTag l = tag.getList("sheets", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size() && i < WorldDocuments.MAX_PILE; i++) sheets.add(PaperSheet.load(l.getCompound(i)));
        sync();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        ListTag l = new ListTag();
        sheets.forEach(s -> l.add(s.save()));
        tag.put("sheets", l);
    }

    /** Altura do topo da superfície logo abaixo; NaN se não houver apoio. */
    public static double supportTop(Level level, BlockPos below) {
        VoxelShape shape = level.getBlockState(below).getCollisionShape(level, below);
        return shape.isEmpty() ? Double.NaN : below.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
    }

    /**
     * Um bloco de colisão inteira ocupou o lugar da pilha (como acontece com a moldura): os papéis saltam como
     * itens. Blocos que não fecham o espaço (caldeirão, que só tem os pés embaixo; lajes; escadas) não derrubam.
     */
    private boolean buried() {
        return fullBlockAt(level(), BlockPos.containing(getX(), getY() + 0.02, getZ()));
    }

    /** Bloco de colisão inteira na posição (caldeirão, laje, escada não contam). */
    public static boolean fullBlockAt(Level level, BlockPos at) {
        var state = level.getBlockState(at);
        if (state.isAir()) return false;
        return net.minecraft.world.level.block.Block.isShapeFullBlock(state.getCollisionShape(level, at));
    }

    @Override
    public void tick() {
        // não é criatura: sem fogo, água e portal a cada tick; e cada pilha confere o apoio no seu próprio instante
        if (level().isClientSide || (tickCount + getId()) % 20 != 0) return;
        if (sheets.isEmpty()) {
            discard();
            return;
        }
        BlockPos below = BlockPos.containing(getX(), getY() - 0.01, getZ());
        if (Double.isNaN(supportTop(level(), below)) || buried()) {
            // Sem apoio: os papéis caem como itens, sem perder nada.
            for (PaperSheet s : sheets) spawnAtLocation(s.stack().copy());
            sheets.clear();
            discard();
        }
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        boolean document = (DocumentItem.isDocument(held) && DocumentItem.documentId(held) != null)
                || held.getItem() instanceof br.com.closelook.item.LetterItem;
        if (level().isClientSide) {
            if (!document && !player.isShiftKeyDown())
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.world.PileScreen.open(this));
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer sp) {
            if (document) WorldDocuments.addToPile(sp, this, held);
            else if (player.isShiftKeyDown() && !sheets.isEmpty()) WorldDocuments.take(sp, getUUID(), sheets.get(sheets.size() - 1).document());
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public ItemStack getPickResult() {
        return sheets.isEmpty() ? ItemStack.EMPTY : sheets.get(sheets.size() - 1).stack().copy();
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
