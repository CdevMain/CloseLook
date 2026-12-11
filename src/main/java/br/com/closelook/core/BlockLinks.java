package br.com.closelook.core;

import br.com.closelook.block.InvestigationBoardBlock;
import br.com.closelook.block.InvestigationDeskBlock;
import br.com.closelook.block.LinkedInvestigationBlockEntity;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.admin.AdminPermissions;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Vínculo entre mesas/quadros e investigações. Uma investigação vinculada só é acessada pelos blocos a que está
 * vinculada, e só pode ser vinculada a blocos do mesmo dono. Só o dono do bloco (ou um administrador) quebra o
 * bloco; quebrar desfaz o vínculo, mas nunca apaga a investigação.
 */
public final class BlockLinks {
    private BlockLinks() {
    }

    public static String key(LinkedInvestigationBlockEntity be) {
        return Investigation.blockKey(be.getLevel().dimension(), be.getBlockPos());
    }

    /** A investigação aparece para vincular neste bloco? */
    public static boolean linkable(Investigation inv, LinkedInvestigationBlockEntity be) {
        return inv != null && inv.linkableBy(be.blockOwner(), key(be));
    }

    public static void link(InvestigationStorage storage, LinkedInvestigationBlockEntity be, Investigation inv) {
        unlink(storage, be);
        inv.addBlockLink(key(be), be.blockOwner());
        be.setInvestigationId(inv.id());
        storage.setDirty();
    }

    public static void unlink(InvestigationStorage storage, LinkedInvestigationBlockEntity be) {
        UUID old = be.investigationId();
        if (old != null) {
            Investigation prev = storage.get(old);
            if (prev != null && prev.removeBlockLink(key(be))) storage.setDirty();
        }
        be.setInvestigationId(null);
    }

    /** Mundos antigos: o bloco já apontava para a investigação, mas o vínculo não estava registrado. */
    public static void ensureRecorded(InvestigationStorage storage, LinkedInvestigationBlockEntity be, Investigation inv) {
        String k = key(be);
        if (!inv.blockLinks().containsKey(k)) {
            inv.addBlockLink(k, be.blockOwner());
            storage.setDirty();
        }
    }

    /** Bloco principal (mesa MAIN ou origem do quadro) de qualquer parte, ou null. */
    @Nullable
    public static LinkedInvestigationBlockEntity mainOf(Level level, BlockPos pos, BlockState state) {
        BlockPos main = null;
        if (state.getBlock() instanceof InvestigationDeskBlock) main = InvestigationDeskBlock.mainPos(pos, state);
        else if (state.getBlock() instanceof InvestigationBoardBlock b) main = b.originOf(pos, state);
        return main != null && level.getBlockEntity(main) instanceof LinkedInvestigationBlockEntity be ? be : null;
    }

    public static boolean canBreak(ServerPlayer player, LinkedInvestigationBlockEntity be) {
        return be.blockOwner() == null || be.isBlockOwner(player.getUUID()) || AdminPermissions.isAdmin(player);
    }

    /** Chamado quando o bloco principal sai do mundo. */
    public static void removed(Level level, LinkedInvestigationBlockEntity be) {
        if (level instanceof ServerLevel sl && be.investigationId() != null)
            unlink(InvestigationStorage.get(sl.getServer()), be);
    }

    public static void denyBreak(ServerPlayer player, LinkedInvestigationBlockEntity be) {
        player.displayClientMessage(Component.translatable("closelook.message.cannot_break", be.blockOwnerName()), true);
    }
}
