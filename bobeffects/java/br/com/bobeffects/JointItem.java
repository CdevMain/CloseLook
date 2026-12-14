package br.com.bobeffects;

import br.com.closelook.item.CigarItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * O cigarro e a bituca com o Close Look instalado: um parente do charuto, e por isso acende, solta fumaça, deita na
 * mesa, descansa no cinzeiro e deixa bituca do mesmo jeito. Só é carregado quando aquele mod existe.
 */
public class JointItem extends CigarItem {
    public JointItem(boolean butt, Properties props) {
        super(butt, props);
    }

    @Override
    protected int total() {
        return CigaretteItem.PUFFS;
    }

    @Override
    protected ItemStack finished() {
        return new ItemStack(BobEffects.CIGARETTE_BUTT.get());
    }

    @Override
    public ResourceLocation lying(ItemStack s) {
        return BobEffects.id(butt ? "block/cigarette_butt_lying" : lit(s) ? "block/cigarette_lit_lying" : "block/cigarette_lying");
    }

    @Override
    protected String finishedText() {
        return "item.bobeffects.cigarette.finished";
    }

    @Override
    protected void puffed(Player p) {
        CigaretteItem.puffed(p);
    }
}
