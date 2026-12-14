package br.com.closelook.entity;

import br.com.closelook.item.CassetteItem;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;

/**
 * Objeto pequeno deitado numa superfície — fita cassete ou lápis (agachar + clicar na face de cima). Clique pega de
 * volta; sem apoio, ou com um bloco de colisão inteira colocado por cima, cai como item — como as pilhas de papéis.
 */
public class PlacedCassetteEntity extends Entity {
    private static final EntityDataAccessor<ItemStack> DATA_STACK = SynchedEntityData.defineId(PlacedCassetteEntity.class,
            EntityDataSerializers.ITEM_STACK);

    public PlacedCassetteEntity(EntityType<? extends PlacedCassetteEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public ItemStack stack() {
        return entityData.get(DATA_STACK);
    }

    public void setStack(ItemStack stack) {
        entityData.set(DATA_STACK, br.com.closelook.money.Money.piles(stack) ? stack.copy() : stack.copyWithCount(1));
    }

    /** Tamanho da caixa (mira, contorno) conforme o objeto: fita e lápis são baixos; copos e frascos, altos. */
    @Override
    public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
        if (entityData == null) return super.getDimensions(pose);
        ItemStack s = stack();
        if (s.getItem() instanceof br.com.closelook.item.DrinkwareItem cup) return switch (cup.kind) {
            case WINE -> net.minecraft.world.entity.EntityDimensions.fixed(0.22f, 0.47f);
            case GLASS -> net.minecraft.world.entity.EntityDimensions.fixed(0.22f, 0.32f);
            case WHISKY -> net.minecraft.world.entity.EntityDimensions.fixed(0.3f, 0.24f);
            case MUG -> net.minecraft.world.entity.EntityDimensions.fixed(0.3f, 0.29f);
            case ESPRESSO -> net.minecraft.world.entity.EntityDimensions.fixed(0.32f, 0.2f);
        };
        if (s.getItem() instanceof br.com.closelook.item.LiquidVesselItem v)
            return net.minecraft.world.entity.EntityDimensions.fixed(v.vial ? 0.2f : 0.36f, v.vial ? 0.37f : 0.1f);
        if (s.getItem() instanceof br.com.closelook.item.TablewareItem t) return switch (t.kind) {
            case PLATE -> net.minecraft.world.entity.EntityDimensions.fixed(0.58f, 0.08f);
            case BOWL -> net.minecraft.world.entity.EntityDimensions.fixed(0.4f, 0.2f);
            case CUTLERY -> net.minecraft.world.entity.EntityDimensions.fixed(0.36f, 0.05f);
            case NAPKIN -> net.minecraft.world.entity.EntityDimensions.fixed(0.44f, 0.045f);
            case GLASS_VASE -> net.minecraft.world.entity.EntityDimensions.fixed(0.27f, 0.45f);
            case CERAMIC_VASE -> net.minecraft.world.entity.EntityDimensions.fixed(0.33f, 0.45f);
            case JUG -> net.minecraft.world.entity.EntityDimensions.fixed(0.38f, 0.52f);
            case ASHTRAY -> net.minecraft.world.entity.EntityDimensions.fixed(0.4f, 0.09f);
            case CIGAR_BOX -> net.minecraft.world.entity.EntityDimensions.fixed(0.52f,
                    br.com.closelook.item.TablewareItem.isOpen(s) ? 0.56f : 0.2f);
        };
        if (s.getItem() instanceof br.com.closelook.item.LiquorItem l)
            return net.minecraft.world.entity.EntityDimensions.fixed(l.liquor.half * 2 / 16f + 0.04f, (l.liquor.body + 5f) / 16f);
        if (s.getItem() instanceof br.com.closelook.item.CigarItem)
            return net.minecraft.world.entity.EntityDimensions.fixed(0.4f, 0.07f);
        if (s.getItem() instanceof br.com.closelook.item.RealBookItem)
            return net.minecraft.world.entity.EntityDimensions.fixed(0.46f, 0.15f);
        if (s.getItem() instanceof br.com.closelook.lab.GasCanisterItem) return net.minecraft.world.entity.EntityDimensions.fixed(0.24f, 0.38f);
        if (s.getItem() instanceof br.com.closelook.lab.MedicalGuideItem) return net.minecraft.world.entity.EntityDimensions.fixed(0.5f, 0.16f);
        if (s.getItem() instanceof br.com.closelook.item.DeskItem d) return switch (d.kind) {
            case PENCIL_CUP -> net.minecraft.world.entity.EntityDimensions.fixed(0.24f, 0.42f);
            case INK_PAD -> net.minecraft.world.entity.EntityDimensions.fixed(0.5f, br.com.closelook.item.DeskItem.contents(s).isEmpty() ? 0.12f : 0.34f);
            default -> net.minecraft.world.entity.EntityDimensions.fixed(0.32f, 0.05f);
        };
        if (s.getItem() instanceof br.com.closelook.item.StampItem) return net.minecraft.world.entity.EntityDimensions.fixed(0.24f, 0.28f);
        if (s.getItem() instanceof br.com.closelook.lab.TubeRackItem) return net.minecraft.world.entity.EntityDimensions.fixed(0.5f, 0.44f);
        if (s.getItem() instanceof br.com.closelook.lab.SyringeItem || s.getItem() instanceof br.com.closelook.lab.DropperItem)
            return net.minecraft.world.entity.EntityDimensions.fixed(0.36f, 0.09f);
        if (s.getItem() instanceof br.com.closelook.lab.PillItem) return net.minecraft.world.entity.EntityDimensions.fixed(0.14f, 0.06f);
        if (s.getItem() instanceof br.com.closelook.lab.MedicineItem m) return switch (m.kind) {
            case BOTTLE -> net.minecraft.world.entity.EntityDimensions.fixed(0.26f, 0.36f);
            case BOX -> net.minecraft.world.entity.EntityDimensions.fixed(0.34f, 0.24f);
            case SYRUP -> net.minecraft.world.entity.EntityDimensions.fixed(0.26f, 0.42f);
        };
        if (s.getItem() instanceof br.com.closelook.lab.TestStripItem) return net.minecraft.world.entity.EntityDimensions.fixed(0.24f, 0.05f);
        if (s.getItem() instanceof br.com.closelook.lab.SlideItem)
            return net.minecraft.world.entity.EntityDimensions.fixed(0.3f, 0.05f + 0.035f * br.com.closelook.lab.SlideItem.stacked(s).size());
        if (br.com.closelook.money.Money.piles(s))
            return net.minecraft.world.entity.EntityDimensions.fixed(s.getCount() == 1 ? 0.3f : 0.4f, 0.05f + Math.min(64, s.getCount()) / 64f * 0.15f);
        return super.getDimensions(pose);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_STACK.equals(key)) refreshDimensions();
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(DATA_STACK, ItemStack.EMPTY);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setStack(ItemStack.of(tag.getCompound("Item")));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.put("Item", stack().save(new CompoundTag()));
    }

    /** Itens de outros mods (ou do jogo) que também podem ser deixados deitados. */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> PLACEABLE =
            net.minecraft.tags.ItemTags.create(br.com.closelook.CloseLook.id("placeable"));

    /** Itens que podem ficar deitados na mesa. */
    public static boolean placeable(ItemStack s) {
        return s.is(PLACEABLE) || s.getItem() instanceof CassetteItem || s.getItem() instanceof br.com.closelook.item.PencilItem
                || s.getItem() instanceof br.com.closelook.item.DrinkwareItem
                || s.getItem() instanceof br.com.closelook.item.LiquidVesselItem
                || s.getItem() instanceof br.com.closelook.item.TablewareItem
                || s.getItem() instanceof br.com.closelook.item.CigarItem
                || s.getItem() instanceof br.com.closelook.item.LiquorItem
                || s.getItem() instanceof br.com.closelook.item.RealBookItem
                || s.getItem() instanceof br.com.closelook.item.WritingToolItem
                || s.getItem() instanceof br.com.closelook.item.DeskItem
                || s.getItem() instanceof br.com.closelook.item.MagnifierItem
                || s.getItem() instanceof br.com.closelook.item.StampItem
                || s.getItem() instanceof br.com.closelook.lab.SlideItem
                || s.getItem() instanceof br.com.closelook.lab.TestStripItem
                || s.getItem() instanceof br.com.closelook.lab.TubeRackItem
                || s.getItem() instanceof br.com.closelook.lab.SyringeItem
                || s.getItem() instanceof br.com.closelook.lab.DropperItem
                || s.getItem() instanceof br.com.closelook.lab.MedicineItem
                || s.getItem() instanceof br.com.closelook.lab.MedicalGuideItem
                || s.getItem() instanceof br.com.closelook.lab.GasCanisterItem
                || s.getItem() instanceof br.com.closelook.lab.PillItem;
    }

    /** Quanto o que está em cima deste objeto sobe (guardanapo e porta-copos); 0 se não serve de apoio. */
    private static double lift(ItemStack under, ItemStack over) {
        if (isNapkin(under)) return isNapkin(over) || br.com.closelook.item.DeskItem.isCoaster(over) ? 0 : NAPKIN_HEIGHT;
        return br.com.closelook.item.DeskItem.isCoaster(under) && over.getItem() instanceof br.com.closelook.item.DrinkwareItem
                ? br.com.closelook.item.DeskItem.COASTER_HEIGHT : 0;
    }

    /** Porta-copos livre perto do ponto: o copo encaixa no meio dele. */
    @javax.annotation.Nullable
    private static PlacedCassetteEntity coasterNear(Level level, double x, double y, double z) {
        PlacedCassetteEntity best = null;
        double dist = 0.34 * 0.34;
        for (PlacedCassetteEntity o : level.getEntitiesOfClass(PlacedCassetteEntity.class, new net.minecraft.world.phys.AABB(x - 0.5, y - 0.1, z - 0.5, x + 0.5, y + 0.2, z + 0.5))) {
            if (o.isRemoved() || !br.com.closelook.item.DeskItem.isCoaster(o.stack())) continue;
            double d = (o.getX() - x) * (o.getX() - x) + (o.getZ() - z) * (o.getZ() - z);
            boolean taken = !level.getEntitiesOfClass(PlacedCassetteEntity.class, o.getBoundingBox().inflate(0, 0.1, 0).deflate(0.08, 0, 0.08),
                    c -> !c.isRemoved() && c.stack().getItem() instanceof br.com.closelook.item.DrinkwareItem).isEmpty();
            if (d < dist && !taken) {
                dist = d;
                best = o;
            }
        }
        return best;
    }

    /** Agachado, clique na face de cima com o item: deita ele ali (perto de onde clicou, levemente girado). */
    public static net.minecraft.world.InteractionResult place(net.minecraft.world.item.context.UseOnContext ctx) {
        Player player = ctx.getPlayer();
        if (player == null || !player.isShiftKeyDown() || ctx.getClickedFace() != net.minecraft.core.Direction.UP || !placeable(ctx.getItemInHand()))
            return net.minecraft.world.InteractionResult.PASS;
        Level level = ctx.getLevel();
        BlockPos clicked = ctx.getClickedPos();
        double top = DocumentPileEntity.supportTop(level, clicked);
        if (Double.isNaN(top)) return net.minecraft.world.InteractionResult.PASS;
        boolean partial = top < clicked.getY() + 1;
        BlockPos space = partial ? clicked : clicked.above();
        if (!partial && !level.getBlockState(space).getCollisionShape(level, space).isEmpty())
            return net.minecraft.world.InteractionResult.FAIL;
        if (level.isClientSide) return net.minecraft.world.InteractionResult.SUCCESS;
        if (!level.mayInteract(player, clicked)) return net.minecraft.world.InteractionResult.FAIL;
        return placeAt(level, player, ctx.getItemInHand(), clicked, top, ctx.getClickLocation());
    }

    /** Prato, talheres, copo... e guardanapo montam o lugar à mesa: podem se encostar (os talheres ao lado do prato). */
    private static boolean setting(ItemStack s) {
        var k = br.com.closelook.item.TablewareItem.kind(s);
        return k == br.com.closelook.item.TablewareItem.Kind.PLATE || k == br.com.closelook.item.TablewareItem.Kind.BOWL
                || k == br.com.closelook.item.TablewareItem.Kind.CUTLERY || k == br.com.closelook.item.TablewareItem.Kind.NAPKIN
                || s.getItem() instanceof br.com.closelook.item.DrinkwareItem
                || br.com.closelook.item.DeskItem.isCoaster(s)
                || s.getItem() instanceof br.com.closelook.item.LiquorItem;
    }

    /** Deita o item na mesa (bloco {@code clicked}, topo {@code top}) perto de {@code hit}; sobe se estiver sobre um guardanapo. */
    public static net.minecraft.world.InteractionResult placeAt(Level level, Player player, ItemStack held, BlockPos clicked, double top,
                                                               net.minecraft.world.phys.Vec3 hit) {
        PlacedCassetteEntity e = new PlacedCassetteEntity(br.com.closelook.registry.ModEntities.PLACED_CASSETTE.get(), level);
        e.setStack(held);
        e.refreshDimensions();
        // Como o porta-retrato: onde clicou (até os cantos do bloco), de frente para quem colocou.
        double half = Math.min(0.45, e.getBbWidth() / 2 + 0.02);
        double x = Math.max(clicked.getX() + half, Math.min(clicked.getX() + 1 - half, hit.x));
        double z = Math.max(clicked.getZ() + half, Math.min(clicked.getZ() + 1 - half, hit.z));
        PlacedCassetteEntity coaster = held.getItem() instanceof br.com.closelook.item.DrinkwareItem ? coasterNear(level, hit.x, top, hit.z) : null;
        if (coaster != null) {
            x = coaster.getX();
            z = coaster.getZ();
        }
        e.moveTo(x, top, z, player.getYRot() + 180f, 0);
        // Não encosta em outro objeto, pilha de papéis ou porta-retrato — exceto em cima do guardanapo: prato, talheres,
        // copo etc. podem ficar sobre ele (montar o lugar à mesa).
        var box = e.getBoundingBox().deflate(0.01);
        var touching = level.getEntities(e, box, o -> !o.isRemoved() && (o instanceof PlacedCassetteEntity
                || o instanceof DocumentPileEntity || o instanceof PhotoFrameEntity));
        boolean fits = touching.stream().allMatch(o -> o instanceof PlacedCassetteEntity pc
                && (isNapkin(pc.stack()) && !isNapkin(e.stack()) || setting(pc.stack()) && setting(e.stack()) && !isNapkin(e.stack())));
        if (!touching.isEmpty() && !fits) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("closelook.place.no_room"), true);
            return net.minecraft.world.InteractionResult.FAIL;
        }
        double up = 0;
        for (var o : touching) if (o instanceof PlacedCassetteEntity pc) up = Math.max(up, lift(pc.stack(), e.stack()));
        if (up > 0) e.moveTo(x, top + up, z, e.getYRot(), 0);
        level.addFreshEntity(e);
        level.playSound(null, x, top, z, SoundEvents.ITEM_FRAME_ADD_ITEM, net.minecraft.sounds.SoundSource.BLOCKS, 0.6f, 1.4f);
        // um exemplar é único: o livro sai da mão mesmo no criativo (senão os dois dividiriam marcadores e riscos)
        if (!player.getAbilities().instabuild || br.com.closelook.item.RealBookItem.copyId(held) != null) held.shrink(e.stack().getCount());
        return net.minecraft.world.InteractionResult.CONSUME;
    }

    /** Charuto aceso deitado na mesa ou apoiado no cinzeiro: fiozinho de fumaça saindo da ponta. */
    private void smoke() {
        ItemStack s = stack();
        double lx, ly, lz;
        if (br.com.closelook.item.CigarItem.lit(s)) {
            lx = 8; ly = 0.9; lz = 5.2;
        } else if (br.com.closelook.item.TablewareItem.is(s, br.com.closelook.item.TablewareItem.Kind.ASHTRAY)
                && !br.com.closelook.item.TablewareItem.resting(s).isEmpty()) {
            lx = 8; ly = 2.0; lz = 2.7;
        } else return;
        if (random.nextInt(3) != 0) return;
        var tip = new net.minecraft.world.phys.Vec3((lx - 8) / 16, ly / 16, (lz - 8) / 16).yRot((float) Math.toRadians(-getYRot()));
        level().addParticle(br.com.closelook.registry.ModParticles.CIGAR_SMOKE.get(),
                getX() + tip.x, getY() + tip.y, getZ() + tip.z, 0, 0.004, 0);
    }

    /** Altura do guardanapo dobrado: o que fica em cima dele sobe isso. */
    public static final double NAPKIN_HEIGHT = 0.7 / 16.0;

    public static boolean isNapkin(ItemStack s) {
        return br.com.closelook.item.TablewareItem.is(s, br.com.closelook.item.TablewareItem.Kind.NAPKIN);
    }

    /** Altura certa de apoio aqui: o topo do bloco, mais o guardanapo se houver um embaixo. */
    public double restingY() {
        BlockPos below = BlockPos.containing(getX(), getY() - 0.01 - (isNapkin(stack()) ? 0 : NAPKIN_HEIGHT), getZ());
        double top = DocumentPileEntity.supportTop(level(), below);
        if (Double.isNaN(top)) top = DocumentPileEntity.supportTop(level(), below.below());
        if (Double.isNaN(top) || isNapkin(stack())) return top;
        var under = getBoundingBox().move(0, -NAPKIN_HEIGHT - 0.02, 0).deflate(0.01);
        double up = 0;
        for (Entity o : level().getEntities(this, under, o -> !o.isRemoved() && o instanceof PlacedCassetteEntity))
            up = Math.max(up, lift(((PlacedCassetteEntity) o).stack(), stack()));
        return top + up;
    }

    /** Sem apoio embaixo ou soterrada por um bloco inteiro: deve cair. */
    public boolean shouldDrop() {
        BlockPos below = BlockPos.containing(getX(), getY() - 0.01 - NAPKIN_HEIGHT, getZ());
        return Double.isNaN(DocumentPileEntity.supportTop(level(), below))
                || DocumentPileEntity.fullBlockAt(level(), BlockPos.containing(getX(), getY() + 0.02, getZ()));
    }

    private void dropAndDiscard() {
        if (!stack().isEmpty()) spawnAtLocation(stack().copy());
        setStack(ItemStack.EMPTY);
        discard();
    }

    @Override
    public void tick() {
        // Objeto parado: sem o tick de criatura (fogo, água, portal). Numa sala cheia, cada um confere o apoio num instante diferente.
        if (level().isClientSide) {
            smoke();
            return;
        }
        if ((tickCount + getId()) % 20 != 0) return;
        if (!placeable(stack()) || shouldDrop()) {
            dropAndDiscard();
            return;
        }
        // Tiraram o guardanapo de baixo: desce até a mesa.
        double rest = restingY();
        if (!Double.isNaN(rest) && Math.abs(rest - getY()) > 0.004) moveTo(getX(), rest, getZ(), getYRot(), 0);
    }

    /** Altura (a partir da base) do último clique neste objeto; NaN se não veio a posição. */
    private double lastHitY = Double.NaN, lastHitSide;

    /** Quanto para a direita do meio do objeto (visto de frente) foi o último clique, em blocos. */
    public double lastHitSide() {
        return lastHitSide;
    }

    public double lastHitY() {
        return lastHitY;
    }

    /** O cliente manda primeiro onde clicou e depois o clique: guarda a altura para saber se pegou a tampa da caixa. */
    @Override
    public InteractionResult interactAt(Player player, net.minecraft.world.phys.Vec3 at, InteractionHand hand) {
        lastHitY = at.y;
        double turn = Math.toRadians(getYRot());
        lastHitSide = at.x * Math.cos(turn) + at.z * Math.sin(turn);
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (stack().getItem() instanceof br.com.closelook.lab.MedicalGuideItem && hand == InteractionHand.MAIN_HAND && !player.isShiftKeyDown()) {
            br.com.closelook.lab.MedicalGuideItem.read(level());
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        try {
            return doInteract(player, hand);
        } finally {
            lastHitY = Double.NaN;
        }
    }

    private InteractionResult doInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level().isClientSide) {
            // Livro na mesa: clique lê ali mesmo (agachado, pega).
            if (!player.isShiftKeyDown() && stack().getItem() instanceof br.com.closelook.item.RealBookItem && !br.com.closelook.item.RealBookItem.isBlank(stack()))
                net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                        () -> () -> br.com.closelook.client.book.ClientBooks.openEntity(getUUID()));
            return InteractionResult.SUCCESS;
        }
        ItemStack held = player.getItemInHand(hand);
        ItemStack here = stack();
        if (!player.isShiftKeyDown() && here.getItem() instanceof br.com.closelook.item.RealBookItem && !br.com.closelook.item.RealBookItem.isBlank(here))
            return InteractionResult.CONSUME;
        // Tira de teste nova num copo, prato, garrafa ou amostra da mesa: testa sem pegar.
        // Monte de dinheiro ou fichas: com o mesmo na mão, junta; agachado e de mãos vazias, pega um só.
        if (br.com.closelook.money.Money.piles(here) && level().mayInteract(player, blockPosition())) {
            int room = here.getMaxStackSize() - here.getCount();
            if (ItemStack.isSameItemSameTags(held, here) && room > 0) {
                int n = Math.min(room, player.isShiftKeyDown() ? 1 : held.getCount());
                setStack(here.copyWithCount(here.getCount() + n));
                if (!player.getAbilities().instabuild) held.shrink(n);
                playSound(SoundEvents.ITEM_FRAME_ADD_ITEM, 0.5f, 1.6f);
                return InteractionResult.CONSUME;
            }
            if (held.isEmpty() && player.isShiftKeyDown() && here.getCount() > 1) {
                player.setItemInHand(hand, here.copyWithCount(1));
                setStack(here.copyWithCount(here.getCount() - 1));
                playSound(SoundEvents.ITEM_PICKUP, 0.5f, 1.5f);
                return InteractionResult.CONSUME;
            }
        }
        if (br.com.closelook.lab.TestStripItem.dip(player, held, here)) return InteractionResult.CONSUME;
        if (br.com.closelook.lab.TubeRackItem.interact(this, player, hand, held, here)) return InteractionResult.CONSUME;
        // Coletor de amostras no que está na mesa (copo, prato, garrafa, jarra, frasco, seringa...): coleta sem pegar.
        if (held.getItem() instanceof br.com.closelook.item.SampleCollectorItem && br.com.closelook.core.LabService.collectable(here)
                && player instanceof net.minecraft.server.level.ServerPlayer sp) {
            br.com.closelook.core.LabService.collect(sp, held, here);
            return InteractionResult.CONSUME;
        }
        if (br.com.closelook.lab.MedicineItem.interact(this, player, hand, held, here)) return InteractionResult.CONSUME;
        ItemStack mixed = here.copy();
        if (br.com.closelook.lab.DropperItem.touch(player, held, mixed, position().add(0, 0.2, 0))) {
            setStack(mixed);
            return InteractionResult.CONSUME;
        }
        if (br.com.closelook.item.DeskItem.interact(this, player, hand, held, here)) return InteractionResult.CONSUME;
        if (here.getItem() instanceof br.com.closelook.lab.SlideItem && br.com.closelook.lab.SlideItem.interact(this, player, hand, held, here))
            return InteractionResult.CONSUME;
        // Copo na mão, clicando no porta-copos: encaixa em cima.
        if (br.com.closelook.item.DeskItem.isCoaster(here) && held.getItem() instanceof br.com.closelook.item.DrinkwareItem) {
            BlockPos below = BlockPos.containing(getX(), getY() - 0.01, getZ());
            double top = DocumentPileEntity.supportTop(level(), below);
            if (!Double.isNaN(top)) placeAt(level(), player, held, below, top, position());
            return InteractionResult.CONSUME;
        }
        if (TablewareActions.interact(this, player, hand, held, here)) return InteractionResult.CONSUME;
        boolean liquidHolder = here.getItem() instanceof br.com.closelook.item.DrinkwareItem
                || here.getItem() instanceof br.com.closelook.item.LiquidVesselItem;
        // Frasco pequeno cheio num copo com bebida: tempera.
        if (br.com.closelook.item.LiquidVesselItem.pours(held)
                && here.getItem() instanceof br.com.closelook.item.DrinkwareItem) {
            if (br.com.closelook.item.LiquidVesselItem.seasonFrom(player, held, here)) setStack(here);
            return InteractionResult.CONSUME;
        }
        // Bebida na mão olhando um recipiente vazio: o líquido é copiado para ele (a bebida da mão não é gasta),
        // com todos os atributos.
        if (liquidHolder && !br.com.closelook.world.Drink.filled(here) && br.com.closelook.world.Drink.pourable(held)) {
            br.com.closelook.world.Drink.fillFrom(here, held);
            if (here.getItem() instanceof br.com.closelook.item.LiquidVesselItem v && v.vial)
                br.com.closelook.world.Drink.setFiller(here, player.getName().getString());
            setStack(here);
            playSound(SoundEvents.BOTTLE_EMPTY, 0.7f, 1.2f);
            return InteractionResult.CONSUME;
        }
        if (!level().mayInteract(player, blockPosition()) || stack().isEmpty()) return InteractionResult.CONSUME;
        ItemStack out = stack().copy();
        setStack(ItemStack.EMPTY);
        discard();
        if (player.getItemInHand(hand).isEmpty()) player.setItemInHand(hand, out);
        else if (!player.getInventory().add(out)) player.drop(out, false);
        playSound(SoundEvents.ITEM_PICKUP, 0.5f, 1.3f);
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved()) return false;
        if (source.getEntity() instanceof Player p && !level().mayInteract(p, blockPosition())) return false;
        dropAndDiscard();
        return true;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved() && br.com.closelook.world.InteractionMode.allows(this,
                stack().getItem() instanceof br.com.closelook.lab.MedicalGuideItem || stack().getItem() instanceof br.com.closelook.item.RealBookItem && !br.com.closelook.item.RealBookItem.isBlank(stack()));
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public ItemStack getPickResult() {
        ItemStack s = stack();
        return br.com.closelook.item.RealBookItem.copyId(s) != null ? br.com.closelook.item.RealBookItem.pendingCopy(s) : s.copy();
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
