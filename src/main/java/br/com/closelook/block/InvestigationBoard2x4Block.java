package br.com.closelook.block;

import net.minecraft.world.level.block.state.properties.EnumProperty;

/** Quadro investigativo grande: 2 blocos de altura por 4 de largura. */
public class InvestigationBoard2x4Block extends InvestigationBoardBlock {
    public static final EnumProperty<BoardPart> PART = EnumProperty.create("part", BoardPart.class,
            BoardSize.TWO_BY_FOUR.parts::contains);

    public InvestigationBoard2x4Block(Properties props) {
        super(props);
    }

    @Override
    public BoardSize size() {
        return BoardSize.TWO_BY_FOUR;
    }

    @Override
    public EnumProperty<BoardPart> partProperty() {
        return PART;
    }
}
