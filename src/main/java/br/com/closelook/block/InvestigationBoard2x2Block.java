package br.com.closelook.block;

import net.minecraft.world.level.block.state.properties.EnumProperty;

/** Quadro investigativo 2x2. Uma variante 2x3 é criada da mesma forma com {@link BoardSize#TWO_BY_THREE}. */
public class InvestigationBoard2x2Block extends InvestigationBoardBlock {
    public static final EnumProperty<BoardPart> PART = EnumProperty.create("part", BoardPart.class,
            BoardSize.TWO_BY_TWO.parts::contains);

    public InvestigationBoard2x2Block(Properties props) {
        super(props);
    }

    @Override
    public BoardSize size() {
        return BoardSize.TWO_BY_TWO;
    }

    @Override
    public EnumProperty<BoardPart> partProperty() {
        return PART;
    }
}
