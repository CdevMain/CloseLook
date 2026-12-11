package br.com.closelook.block;

import net.minecraft.world.level.block.state.properties.EnumProperty;

/** Quadro investigativo de 1 bloco de altura por 2 de largura. */
public class InvestigationBoard1x2Block extends InvestigationBoardBlock {
    public static final EnumProperty<BoardPart> PART = EnumProperty.create("part", BoardPart.class,
            BoardSize.ONE_BY_TWO.parts::contains);

    public InvestigationBoard1x2Block(Properties props) {
        super(props);
    }

    @Override
    public BoardSize size() {
        return BoardSize.ONE_BY_TWO;
    }

    @Override
    public EnumProperty<BoardPart> partProperty() {
        return PART;
    }
}
