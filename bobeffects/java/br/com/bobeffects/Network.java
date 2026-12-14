package br.com.bobeffects;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** A lista das doenças para os clientes, e os pedidos da tela da administração. */
public final class Network {
    private static final String PROTOCOL = "3";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(BobEffects.id("main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private Network() {
    }

    static void register() {
        CHANNEL.messageBuilder(All.class, 0, NetworkDirection.PLAY_TO_CLIENT).encoder(All::encode).decoder(All::decode).consumerMainThread(All::handle).add();
        CHANNEL.messageBuilder(Request.class, 1, NetworkDirection.PLAY_TO_SERVER).encoder(Request::encode).decoder(Request::decode).consumerMainThread(Request::handle).add();
        CHANNEL.messageBuilder(Known.class, 2, NetworkDirection.PLAY_TO_CLIENT).encoder((m, b) -> {
            b.writeVarInt(m.studied);
            b.writeVarInt(m.told);
        }).decoder(b -> new Known(b.readVarInt(), b.readVarInt())).consumerMainThread((m, ctx) -> Diagnosis.receive(m.studied, m.told)).add();
    }

    /** As doenças que este jogador sabe reconhecer e as que já lhe contaram que tem, um bit por doença. */
    public record Known(int studied, int told) {
    }

    static void known(ServerPlayer p, int studied, int told) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Known(studied, told));
    }

    private static All all(boolean open) {
        CompoundTag t = new CompoundTag();
        t.put("all", Diseases.list());
        return new All(t, open);
    }

    static void sync(ServerPlayer p) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), all(false));
    }

    static void sync(MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) return;
        CHANNEL.send(PacketDistributor.ALL.noArg(), all(false));
        server.getPlayerList().getPlayers().forEach(Diagnosis::sync);
    }

    /** Abre a tela das doenças para este administrador. */
    public static void open(ServerPlayer p) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), all(true));
    }

    public record All(CompoundTag data, boolean open) {
        void encode(FriendlyByteBuf buf) {
            buf.writeNbt(data);
            buf.writeBoolean(open);
        }

        static All decode(FriendlyByteBuf buf) {
            CompoundTag t = buf.readNbt();
            return new All(t == null ? new CompoundTag() : t, buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> ctx) {
            Diseases.receive(data.getList("all", net.minecraft.nbt.Tag.TAG_COMPOUND));
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> br.com.bobeffects.client.DiseaseScreen.changed(open));
        }
    }

    public enum Op {SAVE, DELETE, GIVE, CURE}

    /** {@code data}: a doença (SAVE); {@code who}: o nome do jogador (GIVE e CURE). */
    public record Request(Op op, int slot, CompoundTag data, String who) {
        void encode(FriendlyByteBuf buf) {
            buf.writeEnum(op);
            buf.writeVarInt(slot);
            buf.writeNbt(data);
            buf.writeUtf(who, 64);
        }

        static Request decode(FriendlyByteBuf buf) {
            Op op = buf.readEnum(Op.class);
            int slot = buf.readVarInt();
            CompoundTag t = buf.readNbt();
            return new Request(op, slot, t == null ? new CompoundTag() : t, buf.readUtf(64));
        }

        void handle(Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer p = ctx.get().getSender();
            if (p == null || !p.hasPermissions(2) || slot < 0 || slot >= Disease.SLOTS) return;
            switch (op) {
                case SAVE -> {
                    Disease d = Disease.load(data);
                    if (d != null) Diseases.set(p.server, slot, d);
                }
                case DELETE -> Diseases.set(p.server, slot, null);
                default -> {
                    ServerPlayer to = p.server.getPlayerList().getPlayerByName(who);
                    Disease d = Diseases.get(slot);
                    if (to == null || d == null) return;
                    boolean ok = op == Op.GIVE ? Diseases.infect(to, slot) : Diseases.cure(to, slot);
                    p.displayClientMessage(Component.translatable("bobeffects.disease." + (op == Op.GIVE ? "given" : "removed") + (ok ? "" : ".fail"), to.getDisplayName(), d.name()), true);
                }
            }
        }
    }
}
