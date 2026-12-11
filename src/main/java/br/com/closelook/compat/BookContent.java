package br.com.closelook.compat;

import java.util.List;

/**
 * Conteúdo lido de um livro. {@code pages} é o texto puro de cada página; {@code rawPages}, quando
 * não vazio, é o conteúdo original (componentes JSON do Minecraft) usado para abrir o leitor
 * original do jogo.
 */
public record BookContent(String title, String author, List<String> pages, List<String> rawPages) {
}
