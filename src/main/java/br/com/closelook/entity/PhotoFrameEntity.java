package br.com.closelook.entity;

import br.com.closelook.core.WorldDocuments;
import br.com.closelook.document.DocumentType;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.registry.ModItems;
import br.com.closelook.world.FrameLayout;
import br.com.closelook.world.PaperHolder;
import br.com.closelook.world.PaperSheet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Moldura de fotografias. Na parede: grade 2x2 para um grupo de fotos. Na mesa: porta-retrato com uma foto, em pé.
 * Clique com uma fotografia na mão: coloca na célula olhada (ou na primeira livre). Clique vazio: abre a foto olhada.
 * Agachado e vazio: retira a foto olhada (mesmas regras de quem pode retirar papéis); moldura vazia volta como item.
 */
public class PhotoFrameEntity extends Entity implements PaperHolder {
    private static final EntityDataAccessor<Byte> DATA_KIND = SynchedEntityData.defineId(PhotoFrameEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<CompoundTag> DATA_SLOTS = SynchedEntityData.defineId(PhotoFrameEntity.class,
            EntityDataSerializers.COMPOUND_TAG);

    private final PaperSheet[] slots = new PaperSheet[FrameLayout.WALL_SLOTS];
    /** Recorte escolhido para cada célula (u0, v0, u1, v1 em 0..1 da imagem); null = centralizado. */
    private final float[][] crops = new float[FrameLayout.WALL_SLOTS][];
    private UUID placer = new UUID(0, 0);

    public PhotoFrameEntity(EntityType<? extends PhotoFrameEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static PhotoFrameEntity wall(Level level, BlockPos support, Direction face, UUID placer) {
        PhotoFrameEntity e = new PhotoFrameEntity(br.com.closelook.registry.ModEntities.PHOTO_FRAME.get(), level);
        Vec3 c = Vec3.atCenterOf(support).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        e.entityData.set(DATA_KIND, (byte) (1 | (face.get2DDataValue() << 1)));
        e.moveTo(c.x, c.y, c.z, face.toYRot(), 0);
        e.placer = placer;
        e.setBoundingBox(e.makeBoundingBox());
        return e;
    }

    public static PhotoFrameEntity desk(Level level, double x, double y, double z, float yRot, UUID placer) {
        PhotoFrameEntity e = new PhotoFrameEntity(br.com.closelook.registry.ModEntities.PHOTO_FRAME.get(), level);
        e.moveTo(x, y, z, yRot, 0);
        e.placer = placer;
        return e;
    }

    public boolean isWall() {
        return (entityData.get(DATA_KIND) & 1) != 0;
    }

    public Direction facing() {
        return Direction.from2DDataValue((entityData.get(DATA_KIND) >> 1) & 3);
    }

    public int capacity() {
        return isWall() ? FrameLayout.WALL_SLOTS : 1;
    }

    /** Fotos para o desenho, por célula (tag vazia = célula livre). */
    public CompoundTag[] displays() {
        CompoundTag t0 = entityData.get(DATA_SLOTS);
        if (t0 == shownOf && shown.length == capacity()) return shown;
        ListTag l = t0.getList("s", Tag.TAG_COMPOUND);
        CompoundTag[] out = new CompoundTag[capacity()];
        for (int i = 0; i < l.size(); i++) {
            CompoundTag t = l.getCompound(i);
            int slot = t.getByte("slot");
            if (slot >= 0 && slot < out.length) out[slot] = t;
        }
        shown = out;
        shownOf = t0;
        return out;
    }

    private CompoundTag shownOf;
    private CompoundTag[] shown;

    @Nullable
    public PaperSheet slot(int i) {
        return i >= 0 && i < capacity() ? slots[i] : null;
    }

    private void sync() {
        ListTag l = new ListTag();
        for (int i = 0; i < capacity(); i++)
            if (slots[i] != null) {
                CompoundTag t = slots[i].display();
                t.putByte("slot", (byte) i);
                // Na moldura a foto preenche a janela (recortada), sem as faixas do papel.
                t.putBoolean("fill", true);
                if (crops[i] != null) t.put("crop", cropTag(crops[i]));
                l.add(t);
            }
        CompoundTag t = new CompoundTag();
        t.put("s", l);
        entityData.set(DATA_SLOTS, t);
    }

    @Override
    protected AABB makeBoundingBox() {
        Vec3 p = position();
        if (isWall()) {
            Direction f = facing();
            double hw = FrameLayout.wallOuterW() / 2, hh = FrameLayout.wallOuterH() / 2, d = FrameLayout.WALL_DEPTH;
            double ax = f.getAxis() == Direction.Axis.X ? 0 : hw, az = f.getAxis() == Direction.Axis.Z ? 0 : hw;
            AABB box = new AABB(p.x - ax, p.y - hh, p.z - az, p.x + ax, p.y + hh, p.z + az);
            return box.expandTowards(f.getStepX() * d, 0, f.getStepZ() * d);
        }
        double r = FrameLayout.deskOuterW() / 2 + 0.02;
        return new AABB(p.x - r, p.y, p.z - r, p.x + r, p.y + FrameLayout.deskOuterH() + 0.02, p.z + r);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_KIND.equals(key)) setBoundingBox(makeBoundingBox());
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(DATA_KIND, (byte) 0);
        entityData.define(DATA_SLOTS, new CompoundTag());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(DATA_KIND, tag.getByte("Kind"));
        if (tag.hasUUID("Placer")) placer = tag.getUUID("Placer");
        java.util.Arrays.fill(slots, null);
        ListTag l = tag.getList("Photos", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag t = l.getCompound(i);
            int s = t.getByte("slot");
            if (s >= 0 && s < capacity()) {
                slots[s] = PaperSheet.load(t);
                crops[s] = t.contains("crop") ? readCrop(t.getList("crop", Tag.TAG_FLOAT)) : null;
            }
        }
        setBoundingBox(makeBoundingBox());
        sync();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putByte("Kind", entityData.get(DATA_KIND));
        tag.putUUID("Placer", placer);
        ListTag l = new ListTag();
        for (int i = 0; i < capacity(); i++)
            if (slots[i] != null) {
                CompoundTag t = slots[i].save();
                t.putByte("slot", (byte) i);
                if (crops[i] != null) t.put("crop", cropTag(crops[i]));
                l.add(t);
            }
        tag.put("Photos", l);
    }

    // ------------------------------------------------------------------ PaperHolder

    @Override
    public List<PaperSheet> sheets() {
        List<PaperSheet> out = new ArrayList<>();
        for (int i = 0; i < capacity(); i++) if (slots[i] != null) out.add(slots[i]);
        return out;
    }

    @Override
    public void replace(PaperSheet sheet) {
        for (int i = 0; i < capacity(); i++)
            if (slots[i] != null && slots[i].document().equals(sheet.document())) slots[i] = sheet;
        sync();
    }

    /** Retira a foto; a moldura continua no lugar, vazia. */
    @Override
    @Nullable
    public PaperSheet remove(UUID document) {
        for (int i = 0; i < capacity(); i++)
            if (slots[i] != null && slots[i].document().equals(document)) {
                PaperSheet s = slots[i];
                slots[i] = null;
                crops[i] = null;
                sync();
                return s;
            }
        return null;
    }

    /** Coloca a foto na célula pedida (se livre) ou na primeira livre. */
    public boolean put(int preferred, PaperSheet sheet) {
        int at = slot(preferred) == null && preferred >= 0 && preferred < capacity() ? preferred : -1;
        for (int i = 0; at < 0 && i < capacity(); i++) if (slots[i] == null) at = i;
        if (at < 0) return false;
        slots[at] = sheet;
        crops[at] = null;
        sync();
        return true;
    }

    /** Célula onde está a foto (-1 se não está). */
    public int slotOf(UUID document) {
        for (int i = 0; i < capacity(); i++) if (slots[i] != null && slots[i].document().equals(document)) return i;
        return -1;
    }

    @Nullable
    public float[] crop(int slot) {
        return slot >= 0 && slot < capacity() ? crops[slot] : null;
    }

    /** Define o recorte da célula (valores já limitados a 0..1 e com tamanho mínimo); null volta ao centralizado. */
    public void setCrop(int slot, @Nullable float[] c) {
        if (slot < 0 || slot >= capacity() || slots[slot] == null) return;
        crops[slot] = c == null ? null : sanitize(c);
        sync();
    }

    @Nullable
    public static float[] sanitize(float[] c) {
        if (c == null || c.length != 4) return null;
        for (float f : c) if (!Float.isFinite(f)) return null;
        float u0 = Math.max(0, Math.min(1, Math.min(c[0], c[2]))), u1 = Math.max(0, Math.min(1, Math.max(c[0], c[2])));
        float v0 = Math.max(0, Math.min(1, Math.min(c[1], c[3]))), v1 = Math.max(0, Math.min(1, Math.max(c[1], c[3])));
        if (u1 - u0 < 0.02f || v1 - v0 < 0.02f) return null;
        return new float[]{u0, v0, u1, v1};
    }

    private static net.minecraft.nbt.ListTag cropTag(float[] c) {
        net.minecraft.nbt.ListTag l = new net.minecraft.nbt.ListTag();
        for (float f : c) l.add(net.minecraft.nbt.FloatTag.valueOf(f));
        return l;
    }

    @Nullable
    private static float[] readCrop(net.minecraft.nbt.ListTag l) {
        if (l.size() != 4) return null;
        return sanitize(new float[]{l.getFloat(0), l.getFloat(1), l.getFloat(2), l.getFloat(3)});
    }

    /** Quem colocou a moldura (ou a administração) pode recortar as fotos dela. */
    public boolean canCrop(ServerPlayer p) {
        return canManageFrame(p);
    }

    public boolean isEmpty() {
        for (int i = 0; i < capacity(); i++) if (slots[i] != null) return false;
        return true;
    }

    /** Célula para onde o jogador está olhando (porta-retrato: sempre 0). */
    public int lookedSlot(Player player) {
        if (!isWall()) return 0;
        float[] p = FrameLayout.look(position(), getYRot(), true, player.getEyePosition(), player.getViewVector(1f));
        return p == null ? -1 : FrameLayout.wallSlotAt(p[0], p[1]);
    }

    private ItemStack frameItem() {
        return new ItemStack(isWall() ? ModItems.PHOTO_FRAME_WALL.get() : ModItems.PHOTO_FRAME_DESK.get());
    }

    /** A parede atrás ou o apoio embaixo continuam lá (e nenhum bloco inteiro tomou o lugar). */
    public boolean survives() {
        if (isWall()) {
            Direction f = facing();
            BlockPos support = BlockPos.containing(position().subtract(f.getStepX() * 0.1, 0, f.getStepZ() * 0.1));
            return level().getBlockState(support).isFaceSturdy(level(), support, f)
                    && !DocumentPileEntity.fullBlockAt(level(), BlockPos.containing(position().add(f.getStepX() * 0.1, 0, f.getStepZ() * 0.1)));
        }
        BlockPos below = BlockPos.containing(getX(), getY() - 0.01, getZ());
        return !Double.isNaN(DocumentPileEntity.supportTop(level(), below))
                && !DocumentPileEntity.fullBlockAt(level(), BlockPos.containing(getX(), getY() + 0.02, getZ()));
    }

    private void dropAll() {
        for (int i = 0; i < capacity(); i++)
            if (slots[i] != null) {
                spawnAtLocation(slots[i].stack().copy());
                slots[i] = null;
            }
        spawnAtLocation(frameItem());
        discard();
    }

    @Override
    public void tick() {
        if (level().isClientSide || (tickCount + getId()) % 20 != 0) return;
        if (!survives()) dropAll();
    }

    private boolean canManageFrame(ServerPlayer p) {
        return p.getUUID().equals(placer) || p.getAbilities().instabuild
                || br.com.closelook.core.SharingManager.Actor.of(br.com.closelook.core.InvestigationStorage.get(p.server), p).serverAdmin();
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.CONSUME;
        ItemStack held = player.getItemInHand(hand);
        int looked = lookedSlot(player);
        if (DocumentItem.documentId(held) != null) {
            WorldDocuments.addToFrame(sp, this, held, looked);
            return InteractionResult.CONSUME;
        }
        if (br.com.closelook.compat.CompatRegistry.photo(held) != null) {
            WorldDocuments.addModPhotoToFrame(sp, this, held, looked);
            return InteractionResult.CONSUME;
        }
        PaperSheet target = slot(looked);
        if (target == null && !isWall()) target = slot(0);
        if (player.isShiftKeyDown()) {
            if (target != null) WorldDocuments.take(sp, getUUID(), target.document());
            else if (isEmpty() && canManageFrame(sp)) {
                ItemStack out = frameItem();
                if (!player.getInventory().add(out)) player.drop(out, false);
                playSound(SoundEvents.PAINTING_BREAK, 0.8f, 1.2f);
                discard();
            }
        } else if (target != null) {
            if (canManageFrame(sp)) WorldDocuments.openFrameCrop(sp, this, target.document());
            else WorldDocuments.open(sp, this, target.document());
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved()) return false;
        if (!(source.getEntity() instanceof ServerPlayer sp)) return false;
        if (!isEmpty()) {
            sp.displayClientMessage(Component.translatable("closelook.frame.not_empty"), true);
            return false;
        }
        if (!canManageFrame(sp)) return false;
        playSound(SoundEvents.PAINTING_BREAK, 0.8f, 1.2f);
        if (!sp.getAbilities().instabuild) spawnAtLocation(frameItem());
        discard();
        return true;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved() && br.com.closelook.world.InteractionMode.allows(this, isWall());
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public ItemStack getPickResult() {
        return frameItem();
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    /** Contorno da moldura de parede no mundo (para não sobrepor papéis presos ao lado). */
    public Vec3[] quad() {
        org.joml.Matrix4f m = FrameLayout.frame(getYRot(), true);
        float hw = FrameLayout.wallOuterW() / 2, hh = FrameLayout.wallOuterH() / 2;
        float[][] c = {{-hw, -hh}, {-hw, hh}, {hw, hh}, {hw, -hh}};
        Vec3[] out = new Vec3[4];
        for (int i = 0; i < 4; i++) {
            org.joml.Vector4f v = m.transform(new org.joml.Vector4f(c[i][0], c[i][1], 0, 1));
            out[i] = position().add(v.x, v.y, v.z);
        }
        return out;
    }

    /** Só fotografias entram na moldura. */
    public static boolean accepts(br.com.closelook.document.Document d) {
        return d.type() == DocumentType.PHOTO;
    }
}
