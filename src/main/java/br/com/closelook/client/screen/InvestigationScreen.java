package br.com.closelook.client.screen;

import java.util.UUID;

/** Tela ligada a uma investigação; usada para aplicar atualizações e fechar ao perder o acesso. */
public interface InvestigationScreen {
    UUID investigationId();
}
