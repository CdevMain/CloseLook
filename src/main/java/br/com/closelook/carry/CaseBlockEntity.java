package br.com.closelook.carry;

import br.com.closelook.lab.SyncedBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/**
 * O que há na caixa, bolsa ou maleta. A senha nunca vai para os outros computadores (só se há uma), nem o que está dentro
 * de uma maleta fechada. Funis não alcançam: só gente.
 */
public class CaseBlockEntity extends SyncedBlockEntity {
    public static final int MAX_NAME = 48;
    public final Carry.Kind kind;
    private final NonNullList<ItemStack> items;
    private String code = "", name = "";
    private int color = -1;
    private byte[] icon = new byte[0];
    private UUID vault;
    private boolean lockedView;
    private int viewers;
    /** Muda a cada atualização: é o que o desenho guardado compara. */
    public int version;
    /** Quanto a tampa está aberta (0 a 1), só no cliente. */
    public float lid = -1;
    public long lidAt;
    boolean taken;
    private int tries;
    private long triedAt;

    public CaseBlockEntity(BlockPos pos, BlockState state) {
        super(Carry.CASE_BE.get(), pos, state);
        kind = ((CaseBlock) state.getBlock()).kind;
        items = NonNullList.withSize(kind.slots, ItemStack.EMPTY);
    }

    public NonNullList<ItemStack> items() {
        return items;
    }

    public String name() {
        return name;
    }

    /** Nome novo ("" volta ao de fábrica). Uma barra separa as linhas do balão. */
    public void rename(String to) {
        String clean = br.com.closelook.board.BoardRules.clean(to, MAX_NAME, false);
        if (clean.equals(name)) return;
        name = clean;
        changed();
    }

    /** Cor do couro; -1 no que não se tinge. */
    public int color() {
        return !kind.dyes ? -1 : color != -1 ? color : kind == Carry.Kind.BAG ? 0x3C4A3A : Carry.LEATHER;
    }

    /** O desenho da maleta segura ({@link br.com.closelook.document.PaperIcon}); vazio se não há. */
    public byte[] icon() {
        return icon;
    }

    public void setIcon(byte[] i) {
        icon = i;
        changed();
    }

    public boolean open() {
        return getBlockState().getValue(CaseBlock.OPEN);
    }

    public boolean locked() {
        return level != null && level.isClientSide ? lockedView : !code.isEmpty();
    }

    private boolean empty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    boolean plain() {
        return empty() && code.isEmpty() && name.isEmpty() && icon.length == 0;
    }

    private void play(SoundEvent s, float pitch) {
        if (level != null) level.playSound(null, worldPosition, s, SoundSource.BLOCKS, 0.6f, pitch);
    }

    void setOpen(boolean on) {
        if (level == null || open() == on) return;
        level.setBlock(worldPosition, getBlockState().setValue(CaseBlock.OPEN, on), 3);
        switch (kind) {
            case BAG -> play(br.com.closelook.registry.ModSounds.ZIPPER.get(), on ? 1 : 0.88f);
            case BOX -> play(on ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE, 1.2f);
            default -> play(on ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, 1.7f);
        }
        changed();
    }

    // ------------------------------------------------------------------ senha

    public static boolean validCode(String c) {
        return c.matches("[0-9]{4}");
    }

    /** Tenta a senha: acertou, o fecho abre. Quem chuta muito rápido espera. */
    public boolean tryCode(Player p, String c) {
        if (level == null || !kind.locks || open() || getBlockState().getValue(CaseBlock.STANDING)) return false;
        long now = level.getGameTime();
        if (now - triedAt > 100) tries = 0;
        if (tries >= 10) return false;
        tries++;
        triedAt = now;
        if (!code.isEmpty() && !code.equals(c)) {
            play(SoundEvents.CHAIN_HIT, 0.7f);
            return false;
        }
        tries = 0;
        setOpen(true);
        return true;
    }

    /** Troca a senha ("" tira): só com a maleta aberta. */
    public boolean setCode(String c) {
        if (!kind.locks || !open() || !c.isEmpty() && !validCode(c)) return false;
        code = c;
        play(SoundEvents.LEVER_CLICK, 1.6f);
        changed();
        return true;
    }

    // ------------------------------------------------------------------ chão e mão

    void pickUp(Player p, InteractionHand hand) {
        if (level == null || !level.mayInteract(p, worldPosition) || !p.getAbilities().mayBuild || viewers > 0) return;
        if (kind == Carry.Kind.BOX && !CaseItem.handsFree(p, new ItemStack(getBlockState().getBlock()))) return;
        if (!empty()) CaseVault.save(this, p); // antes do item: é aqui que ela ganha o número
        ItemStack s = toItem();
        taken = true;
        level.removeBlock(worldPosition, false);
        p.setItemInHand(hand, s);
        play(kind == Carry.Kind.BAG ? SoundEvents.ARMOR_EQUIP_LEATHER : SoundEvents.ITEM_PICKUP, 0.8f);
    }

    ItemStack toItem() {
        ItemStack s = new ItemStack(getBlockState().getBlock());
        CompoundTag t = new CompoundTag();
        if (!empty()) ContainerHelper.saveAllItems(t, items);
        if (!code.isEmpty()) t.putString("Code", code);
        if (icon.length > 0) t.putByteArray("Icon", icon);
        if (vault != null && !empty()) t.putUUID("Vault", vault);
        CaseItem.store(s, getType(), t);
        looks(s);
        return s;
    }

    void looks(ItemStack s) {
        if (color != -1 && s.getItem() instanceof DyeableLeatherItem d) d.setColor(s, color);
        if (!name.isEmpty()) s.setHoverName(net.minecraft.network.chat.Component.literal(name));
    }

    /** Nome e cor do item que virou este bloco. */
    void dress(ItemStack s) {
        name = s.hasCustomHoverName() ? s.getHoverName().getString() : "";
        color = s.getItem() instanceof DyeableLeatherItem d && d.hasCustomColor(s) ? d.getColor(s) : -1;
        changed();
    }

    // ------------------------------------------------------------------ tela

    /** Visto como um baú pela tela; o que muda aqui muda na caixa. */
    SimpleContainer container() {
        return new SimpleContainer(items.toArray(new ItemStack[0])) {
            @Override
            public void setChanged() {
                super.setChanged();
                if (taken || isRemoved()) return;
                for (int i = 0; i < getContainerSize(); i++) items.set(i, getItem(i));
                // quem está em volta vê o conteúdo mudar; a tela tem a sua própria sincronia
                changed();
            }

            @Override
            public boolean canPlaceItem(int slot, ItemStack s) {
                return s.getItem().canFitInsideContainerItems();
            }

            @Override
            public boolean stillValid(Player p) {
                return !isRemoved() && !taken && open() && p.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5) <= 64;
            }

            @Override
            public void startOpen(Player p) {
                viewers++;
                if (!kind.locks) setOpen(true);
            }

            @Override
            public void stopOpen(Player p) {
                viewers = Math.max(0, viewers - 1);
                if (isRemoved() || taken) return;
                if (!kind.locks && viewers == 0) setOpen(false);
                if (!empty()) CaseVault.save(CaseBlockEntity.this, p);
            }
        };
    }

    int viewers() {
        return viewers;
    }

    UUID vault() {
        if (vault == null) {
            vault = UUID.randomUUID();
            setChanged();
        }
        return vault;
    }

    // ------------------------------------------------------------------ dados

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        ContainerHelper.saveAllItems(t, items);
        if (!code.isEmpty()) t.putString("Code", code);
        if (!name.isEmpty()) t.putString("Name", name);
        if (color != -1) t.putInt("Color", color);
        if (icon.length > 0) t.putByteArray("Icon", icon);
        if (vault != null) t.putUUID("Vault", vault);
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        items.clear();
        ContainerHelper.loadAllItems(t, items);
        code = validCode(t.getString("Code")) ? t.getString("Code") : "";
        lockedView = t.getBoolean("Locked");
        name = t.getString("Name");
        color = t.contains("Color") ? t.getInt("Color") : -1;
        icon = br.com.closelook.document.PaperIcon.valid(t.getByteArray("Icon")) ? t.getByteArray("Icon") : new byte[0];
        vault = t.hasUUID("Vault") ? t.getUUID("Vault") : null;
        version++;
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag t = saveWithoutMetadata();
        t.remove("Code");
        t.remove("Vault");
        if (!open()) t.remove("Items");
        if (!code.isEmpty()) t.putBoolean("Locked", true);
        return t;
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        viewers = 0;
    }
}
