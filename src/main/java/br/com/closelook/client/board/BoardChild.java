package br.com.closelook.client.board;

import br.com.closelook.client.screen.BoardScreen;

/** Diálogo aberto a partir do quadro; volta para ele ao fechar e recebe suas atualizações. */
public interface BoardChild {
    BoardScreen board();
}
