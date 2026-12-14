package br.com.closelook.lab;

import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.SharingManager;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Montar ({@code virus} presente) ou desfazer o vírus da lâmina que está no microscópio, ou revelar uma foto do que se vê. */
public record C2SLabOp(BlockPos pos, CompoundTag virus) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeNbt(virus);
    }

    public static C2SLabOp decode(FriendlyByteBuf buf) {
        BlockPos p = buf.readBlockPos();
        CompoundTag t = buf.readNbt();
        return new C2SLabOp(p, t == null ? new CompoundTag() : t);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p == null || p.isSpectator() || !p.level().isLoaded(pos) || p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64) return;
        if (!(p.level().getBlockEntity(pos) instanceof MicroscopeBlockEntity m)) return;
        if (virus.contains("photo")) photo(p, virus.getString("title"), virus.getString("photo"));
        else if (virus.contains("note")) {
            // As duas amostras são as de verdade: a da lâmina e a que está no inventário de quem anota.
            int slot = virus.getInt("note"), layer = virus.getInt("layer");
            var pile = SlideItem.stacked(m.slide());
            if (slot < 0 || slot >= p.getInventory().getContainerSize()) return;
            if (!Traces.note(p, layer <= 0 || layer > pile.size() ? m.slide() : pile.get(layer - 1), p.getInventory().getItem(slot)))
                p.displayClientMessage(Component.translatable("closelook.microscope.note.none"), true);
        } else if (virus.contains("collect")) m.collect(p);
        else if (virus.contains("exam")) {
            var pile = SlideItem.stacked(m.slide());
            int layer = virus.getInt("exam");
            m.exam(p, layer <= 0 || layer > pile.size() ? m.slide() : pile.get(layer - 1));
        } else if (virus.isEmpty()) m.undo();
        else m.build(p, Virus.load(virus));
    }

    /** A imagem já chegou pelo envio normal de imagens (que confere tamanho e formato); aqui vira uma fotografia. */
    public static boolean photo(ServerPlayer p, String title, String hash) {
        var docs = DocumentStorage.get(p.server);
        var r = DocumentManager.create(docs, DocumentManager.maxDocuments(), SharingManager.Actor.of(InvestigationStorage.get(p.server), p),
                DocumentType.PHOTO, title, hash);
        if (!r.ok()) {
            p.displayClientMessage(Component.translatable(r.status().translationKey()), true);
            return false;
        }
        ItemStack s = new ItemStack(ModItems.DOCUMENT.get());
        DocumentItem.bind(s, r.document());
        if (!p.getInventory().add(s)) p.drop(s, false);
        p.level().playSound(null, p.blockPosition(), SoundEvents.SPYGLASS_USE, SoundSource.PLAYERS, 0.9f, 1.5f);
        p.displayClientMessage(Component.translatable("closelook.microscope.photo.done"), true);
        return true;
    }
}
