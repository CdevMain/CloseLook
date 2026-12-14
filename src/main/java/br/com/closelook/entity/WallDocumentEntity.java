package br.com.closelook.entity;

import br.com.closelook.core.WorldDocuments;
import br.com.closelook.registry.ModEntities;
import br.com.closelook.world.PaperHolder;
import br.com.closelook.world.PaperSheet;
import br.com.closelook.world.WallLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Papéis presos numa parede (até {@value WallLayout#MAX}, espalhados como em {@link WallLayout}). Clicar com outro
 * documento na mão prende mais um ao lado. Olhando um papel, o contorno aparece exatamente nele e o clique abre
 * aquele papel. Se a parede some, os papéis caem como itens; dano de outras fontes não os destrói.
 */
public class WallDocumentEntity extends HangingEntity implements PaperHolder, IEntityAdditionalSpawnData {
    private static final EntityDataAccessor<CompoundTag> DATA_SHEET = SynchedEntityData.defineId(WallDocumentEntity.class,
            EntityDataSerializers.COMPOUND_TAG);
    private final List<PaperSheet> sheets = new ArrayList<>();

    public WallDocumentEntity(EntityType<? extends WallDocumentEntity> type, Level level) {
        super(type, level);
    }

    public static WallDocumentEntity create(Level level, BlockPos pos, Direction face, PaperSheet sheet) {
        WallDocumentEntity e = new WallDocumentEntity(ModEntities.WALL_DOCUMENT.get(), level);
        e.pos = pos;
        e.setDirection(face);
        e.sheets.add(sheet);
        e.sync();
        return e;
    }

    private void sync() {
        CompoundTag t = new CompoundTag();
        ListTag l = new ListTag();
        for (PaperSheet s : sheets) l.add(s.display());
        t.put("sheets", l);
        entityData.set(DATA_SHEET, t);
        recalculateBoundingBox();
    }

    /** Dados de exibição sincronizados de cada papel (lado cliente), na ordem de desenho. */
    public List<CompoundTag> displays() {
        CompoundTag t = entityData.get(DATA_SHEET);
        if (t != shownOf) {
            List<CompoundTag> out = new ArrayList<>();
            ListTag l = t.getList("sheets", Tag.TAG_COMPOUND);
            for (int i = 0; i < l.size(); i++) out.add(l.getCompound(i));
            shown = java.util.Collections.unmodifiableList(out);
            shownOf = t;
            places = null;
        }
        return shown;
    }

    private CompoundTag shownOf;
    private List<CompoundTag> shown;
    private org.joml.Matrix4f[] places;
    private float placesYaw;

    /** Posição de desenho de cada papel, calculada uma vez por mudança. */
    public org.joml.Matrix4f place(int i) {
        List<CompoundTag> d = displays();
        if (places == null || placesYaw != getYRot()) {
            placesYaw = getYRot();
            places = new org.joml.Matrix4f[Math.min(d.size(), WallLayout.MAX)];
            for (int k = 0; k < places.length; k++) places[k] = WallLayout.local(placesYaw, d, k);
        }
        return places[i];
    }

    /** Primeiro papel (compatibilidade com quem só conhece um papel por parede). */
    public CompoundTag display() {
        List<CompoundTag> d = displays();
        return d.isEmpty() ? new CompoundTag() : d.get(0);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(DATA_SHEET, new CompoundTag());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_SHEET.equals(key)) recalculateBoundingBox();
    }

    @Override
    public List<PaperSheet> sheets() {
        return new ArrayList<>(sheets);
    }

    public boolean isFull() {
        return sheets.size() >= WallLayout.MAX;
    }

    /** Prende mais um papel nesta parede. */
    public boolean add(PaperSheet s) {
        if (isFull() || sheet(s.document()) != null) return false;
        sheets.add(s);
        sync();
        return true;
    }

    @Override
    public void replace(PaperSheet s) {
        for (int i = 0; i < sheets.size(); i++) {
            if (sheets.get(i).document().equals(s.document())) {
                sheets.set(i, s);
                sync();
                return;
            }
        }
    }

    @Nullable
    @Override
    public PaperSheet remove(UUID document) {
        for (int i = 0; i < sheets.size(); i++) {
            if (sheets.get(i).document().equals(document)) {
                PaperSheet s = sheets.remove(i);
                if (sheets.isEmpty()) discard();
                else sync();
                return s;
            }
        }
        return null;
    }

    private int count() {
        return level().isClientSide ? displays().size() : sheets.size();
    }

    /** Hitbox do tamanho da área ocupada pelos papéis (o clique e o contorno escolhem o papel exato). */
    private int pixels(boolean width) {
        List<CompoundTag> d = displays();
        if (d.isEmpty()) return width ? 12 : 16;
        float[] span = WallLayout.span(d);
        int px = (int) Math.ceil((width ? span[0] : span[1]) * 2 * 16) + 1;
        // Larguras múltiplas de 32 fazem o Minecraft deslocar a hitbox meio bloco; evita.
        return px % 32 == 0 ? px + 1 : px;
    }

    @Override
    public int getWidth() {
        return pixels(true);
    }

    @Override
    public int getHeight() {
        return pixels(false);
    }

    /** Contornos que estes papéis teriam com mais um papel (ou os atuais, com {@code extra} nulo). */
    public List<Vec3[]> quadsWith(@Nullable CompoundTag extra) {
        List<CompoundTag> d = new ArrayList<>(displays());
        if (extra != null) d.add(extra);
        return WallLayout.quads(position(), getYRot(), d);
    }

    /** Algum contorno de {@code quads} encosta em papéis ou molduras de outro ponto da mesma parede? */
    public boolean collidesWithNeighbors(List<Vec3[]> quads) {
        net.minecraft.world.phys.AABB area = getBoundingBox().inflate(2.5);
        for (WallDocumentEntity o : level().getEntitiesOfClass(WallDocumentEntity.class, area, x -> x != this && !x.isRemoved()))
            if (o.getDirection() == getDirection())
                for (Vec3[] q : o.quadsWith(null))
                    for (Vec3[] mine : quads)
                        if (WallLayout.overlap(mine, q, getDirection())) return true;
        for (br.com.closelook.entity.PhotoFrameEntity f : level().getEntitiesOfClass(br.com.closelook.entity.PhotoFrameEntity.class, area,
                x -> x.isWall() && !x.isRemoved() && x.facing() == getDirection()))
            for (Vec3[] mine : quads)
                if (WallLayout.overlap(mine, f.quad(), getDirection())) return true;
        return false;
    }

    @Override
    public boolean survives() {
        // Basta a parede atrás do ponto onde foi preso (com vários papéis a área desenhada passa de um bloco).
        BlockPos behind = pos.relative(direction.getOpposite());
        return level().getBlockState(behind).isSolid();
    }

    @Override
    public void dropItem(@Nullable Entity breaker) {
        if (sheets.isEmpty()) return;
        playSound(SoundEvents.BOOK_PAGE_TURN, 1f, 1f);
        for (PaperSheet s : sheets) {
            ItemStack stack = s.stack().copy();
            if (breaker instanceof Player p && p.getInventory().add(stack)) continue;
            spawnAtLocation(stack);
        }
        sheets.clear();
    }

    @Override
    public void playPlacementSound() {
        playSound(SoundEvents.BOOK_PAGE_TURN, 1f, 1f);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // Só quem pode retirar o papel o tira da parede; outras fontes de dano não o destroem. Retira o da frente.
        if (level().isClientSide || isRemoved() || sheets.isEmpty()) return false;
        if (!(source.getEntity() instanceof ServerPlayer p)) return false;
        return WorldDocuments.take(p, getUUID(), sheets.get(sheets.size() - 1).document());
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!level().isClientSide && player instanceof ServerPlayer sp && !sheets.isEmpty()) {
            ItemStack held = sp.getItemInHand(hand);
            // Outro documento na mão: prende ao lado. Sem isso, abre o papel da frente (o cliente manda qual
            // papel está sob o contorno quando consegue identificar).
            if (br.com.closelook.item.DocumentItem.isDocument(held) || held.getItem() instanceof br.com.closelook.item.LetterItem)
                WorldDocuments.addToWall(sp, this, held);
            else WorldDocuments.open(sp, this, sheets.get(sheets.size() - 1).document());
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        // HangingEntity grava só a posição; a direção é de cada subclasse (como na moldura).
        tag.putByte("Facing", (byte) direction.get3DDataValue());
        ListTag l = new ListTag();
        for (PaperSheet s : sheets) l.add(s.save());
        tag.put("sheets", l);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        Direction facing = Direction.from3DDataValue(tag.getByte("Facing"));
        setDirection(facing.getAxis().isHorizontal() ? facing : Direction.NORTH);
        sheets.clear();
        if (tag.contains("sheet")) sheets.add(PaperSheet.load(tag.getCompound("sheet"))); // formato antigo: um papel
        ListTag l = tag.getList("sheets", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size() && sheets.size() < WallLayout.MAX; i++) sheets.add(PaperSheet.load(l.getCompound(i)));
        sync();
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && sheets.isEmpty() && !isRemoved()) discard();
    }

    @Override
    public ItemStack getPickResult() {
        return sheets.isEmpty() ? ItemStack.EMPTY : sheets.get(sheets.size() - 1).stack().copy();
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void writeSpawnData(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeEnum(direction);
    }

    @Override
    public void readSpawnData(FriendlyByteBuf buf) {
        pos = buf.readBlockPos();
        setDirection(buf.readEnum(Direction.class));
    }

    public Direction facing() {
        return direction;
    }
}
