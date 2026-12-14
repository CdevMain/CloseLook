# Close Look

Mod de investigação documental para **Minecraft Forge 1.20.1** (Forge 47.4.x, Java 17).
Mod ID `closelook`, pacote `br.com.closelook`.

## Build e testes

Use o JDK 17 (`JAVA_HOME` apontando para ele):

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
.\gradlew build                # compila e gera build/libs/closelook-<versão>.jar e bobeffects-<versão>.jar
.\gradlew runGameTestServer    # testes automatizados em servidor real (sai com erro se algum falhar)
.\gradlew runClient            # cliente de desenvolvimento
.\gradlew runServer            # servidor dedicado de desenvolvimento
```

## Estado atual

| Fase | Situação |
|------|----------|
| 1 — Fundação (Gradle, registros, configs, rede, persistência) | concluída e testada |
| 2 — Investigações e blocos (mesa 2x1, quadro 2x2, gravador) | implementada; lógica testada; telas sem teste manual no jogo |
| 3 — Compartilhamento (convites, aceitação, revogação, permissões, sincronização) | implementada; regras testadas; telas e uso com dois jogadores sem teste manual |
| 4 — Quadro investigativo (canvas, zoom, pan, elementos, linhas, grupos, notas, redimensionamento, salvamento automático) | implementada; regras e rede testadas; tela do quadro sem teste manual no jogo |
| 5 — Motor de documentos (tipos, notas, páginas, fotografias, sprites, editor, cópias, revisões, linhagem) | implementada; regras, persistência, receita e imagens testadas; telas sem teste manual no jogo |
| 6 — Fichas, livros e fotografias (fichas de personagens, relações, leitor de livros, adaptadores de livros e câmeras, anexos no quadro) | implementada; regras, adaptadores e importação testados; telas sem teste manual no jogo |
| 7 — Bloco de Arquivo (modelo 3D, pastas nomeadas, fichas/documentos/fotos guardados por referência, controle de acesso) | implementada; regras, persistência e bloco testados; telas sem teste manual no jogo |
| 8 — Documentos físicos (papéis na parede, pilhas de documentos, renderização, interações, persistência) | implementada; persistência, regras e queda testadas; renderização sem teste manual no jogo |
| 9 — Perguntas e respostas (tipos, validação, modalidades individual/coletiva/competitiva, privacidade, histórico, confirmação, gerenciamento) | implementada; validação, modalidades, histórico e privacidade testados; telas sem teste manual no jogo |
| 10 — Administração (painel da DM, rastreamento de lore, documentos, jogadores, investigações, Visão da Verdade, auditoria, exportação/importação) | implementada; regras, lore, exportação/importação, duplicatas, comparação e recusa a não-administradores testadas; painel sem teste manual no jogo |
| 11 — Backup automático individual (por UUID, um por dia, retenção de dois, gravação validada e atômica, restauração pelo dono ou pela DM) | implementada; separação entre jogadores, retenção, falhas e restauração testadas; tela sem teste manual no jogo |
| 12 — Compatibilidade (camada de adaptadores: livros, câmeras, inventários, Curios, armazenamentos externos, renderização e modelos de itens/blocos) | implementada; inventários, Curios simulado, armazenamentos e falhas de adaptador testados; `build` e servidor dedicado verificados; Curios real não testado (não instalado) |

## Estrutura

```
src/main/java/br/com/closelook/
  CloseLook.java            ponto de entrada
  config/                   configs de servidor (limites, admin, backup) e cliente (visual)
  core/                     InvestigationStorage (SavedData), InvestigationManager, PermissionManager,
                            InvestigationAccess (validação de acesso no servidor), PlayerInvestigationData,
                            SharingManager (regras de compartilhamento), SharingService (notificações, pesquisa),
                            InvestigationSync (atualização ao vivo de quem está com a investigação aberta),
                            BoardManager (operações do quadro com validação de permissões)
  investigation/            Investigation, InvestigationElement, InvestigationRelation, InvestigationGroup, HistoryEntry
  sharing/                  papéis, permissões individuais, participantes, convites
  board/                    limites do quadro (BoardRules), deltas e resultados das operações
  block/                    mesa, quadro (base genérica preparada para 2x3), block entities
  item/                     gravador portátil
  network/                  SimpleChannel, pacotes C2S (pedidos) e S2C (dados autorizados)
  client/                   telas (apenas cliente, alcançadas via DistExecutor)
  admin/, command/, event/  administração (DM), comandos, salvamento periódico, login/logout
  gametest/                 testes automatizados
```

Os dados das investigações ficam em `world/data/closelook_investigations.dat`, e não nos blocos.
Quebrar uma mesa ou um quadro não apaga a investigação.

## Compartilhamento

* O acesso a uma investigação só existe por convite aceito. Achar uma mesa ou um quadro, ou conhecer o UUID,
  não dá acesso; o servidor valida tudo.
* Na visão geral da investigação, **Participantes** abre a lista com proprietário, participantes e convites
  pendentes. Quem pode convidar usa **Convidar jogador**: pesquisa o nome (jogadores online e já conhecidos
  pelo servidor), escolhe o papel e as permissões iniciais e envia.
* O convidado recebe uma notificação na tela e uma mensagem no chat com atalho. Convites recebidos offline são
  lembrados ao entrar. Os convites ficam no botão **Convites** da lista de investigações ou em `/closelook invites`.
* O proprietário troca papéis, concede ou retira permissões específicas sem remover o participante, remove
  participantes e transfere a propriedade (é preciso digitar o nome exato da investigação; o antigo dono
  passa a Administrador). Um Administrador com "Gerenciar participantes" remove Editores e Leitores. Qualquer
  participante pode sair.
* Quem convida sem controlar permissões só oferece as permissões que ele mesmo tem, e não convida Administradores.
* Alterações chegam na hora a quem está com a investigação aberta. Quem perde o acesso tem a tela fechada.
  Texto ainda não salvo é mantido, e salvar por cima de uma alteração alheia gera aviso de conflito.
* `allowSharing = false` bloqueia convites novos. `allowInvites = false` deixa só a administração do servidor
  convidar. Cada investigação aceita até 64 participantes mais convites pendentes.

## Quadro investigativo

* Abre direto ao usar o quadro físico, ou pelo botão **Quadro** da visão geral (mesa e gravador).
* Roda do mouse dá zoom no ponto do cursor; arrastar o fundo move o canvas. Clique seleciona, arrastar move,
  o quadradinho no canto do selecionado redimensiona, duplo clique abre o elemento, botão direito abre o menu.
* Elementos disponíveis nesta fase: **notas** (título, texto, cor, categoria), **notas vinculadas** a outro
  elemento (linha tracejada) e **itens/blocos** escolhidos do inventário. O item não é consumido: o quadro
  guarda uma cópia, mostra o ícone/modelo 3D, nome, quantidade e o tooltip do item. NBT acima de 2 KB não é
  guardado. Documentos, fotografias e livros entram pelo botão **+ Doc** (ver abaixo); fichas e livros/fotos de outros mods também (ver abaixo).
* Rotação e escala ficam no editor do elemento. **Linhas** têm cor, tipo, rótulo e descrição, e ficam presas aos
  elementos, não às posições. **Grupos** têm nome e cor, desenham uma moldura em volta dos membros e podem ser
  recolhidos numa pasta. **Busca** filtra por título, texto, categoria, tipo e id do item; Enter pula para o próximo.
* Cada alteração vai na hora para o servidor (salvamento automático), que valida a permissão e manda só o que
  mudou para todos com o quadro aberto. Editar um elemento que outra pessoa acabou de editar gera aviso de conflito.
* Zoom, posição, seleção, grupos recolhidos e busca são lembrados ao abrir outras telas e voltar (durante a sessão).
* Permissões: criar notas (`CREATE_NOTES`), adicionar itens (`ADD_ELEMENTS`), mover/redimensionar/girar/agrupar
  (`MOVE_ELEMENTS`), editar e excluir (`EDIT_ELEMENTS`), linhas (`CREATE_RELATIONS`).

## Documentos

* **Item Documento**: papel + bolsa de tinta (sem forma). Em branco, empilha até 16; ao usar, escolhe-se o tipo
  e o título. Tipos: página impressa, página manuscrita, nota pequena, página arrancada, fotografia, livro e
  personalizado, cada um com papel e ícone próprios.
* **Notas pequenas** ocupam um quarto da página; até 4 por página (**+ Nota no grupo**). **Inserir notas em…**
  copia o grupo como uma página de outro documento (o mesmo vale para qualquer página: **Copiar página para…**).
* **Editor visual** (botão **Editar página**): camadas de texto (negrito, itálico, sublinhado, alinhamento, letra
  manuscrita, largura, cor), imagens e 16 marcas (papel queimado, café, sujeira, poeira, digitais, lama, rasgo,
  corte, dobra, rabisco, risco, tinta, selo, carimbo, assinatura, tarja de censura), além do papel amassado.
  Cada camada tem posição (arrastar), escala (roda), rotação (Shift + roda), opacidade e ordem. As marcas são
  camadas independentes: o texto por baixo nunca é apagado.
* **Imagens**: coloque PNGs (até 512×512 px e 512 KB) na pasta `closelook_images` do Minecraft e escolha em
  **+ Imagem** ou ao criar uma fotografia. O servidor valida, recodifica e guarda cada imagem uma vez só
  (`world/closelook/images/<sha1>.png`), com limite de 64 imagens por jogador. Os clientes baixam sob demanda,
  só quem pode ler um documento que usa a imagem.
* **Revisões**: cada alteração gera uma revisão (até 20; a original nunca é descartada). Qualquer revisão pode
  ser vista e restaurada; restaurar cria uma revisão nova. Salvar sobre uma versão desatualizada avisa conflito.
* **Cópias**: documento + papel + bolsa de tinta na bancada. O original volta para a grade; a cópia recebe
  identidade, dono, histórico e revisões próprios ao ser retirada, e registra a linhagem (origem, original,
  geração, revisão copiada, quem copiou). Estados: Original, Cópia, Cópia alterada.
* **No quadro**: **+ Doc → Novo documento** cria direto no quadro; **Anexar do inventário** coloca uma referência
  (o item fica com você; cada documento aparece uma vez por quadro). Miniatura da primeira página em modo
  compacto ou fixo (menu do botão direito); com a configuração de cliente `documentDisplayMode = HOVER`, passar o
  mouse amplia sem mudar o tamanho salvo. Livros mostram só ícone e nome. Duplo clique abre o documento.
* **Permissões**: quem tem o item ou acesso de leitura ao quadro lê. Editar: dono do documento, administração do
  servidor, ou `MANAGE_DOCUMENTS` no quadro onde ele está anexado. Anexar exige `ATTACH_DOCUMENTS`. Jogadores com
  edição bloqueada não editam nem criam. Limite de documentos por jogador em `maxDocumentsPerPlayer`.
* Armazenamento: cada documento em `world/closelook/documents/<uuid>.dat` (NBT comprimido, gravação atômica),
  carregado sob demanda; o quadro guarda só a referência.

### Pasta de marcadores
Qualquer PNG em `config/closelook/marcadores` (do servidor, ou do jogo em um jogador) aparece junto das marcas do editor de documentos. No mundo de um jogador, o quadradinho **+** abre a pasta. Até 200 imagens; as maiores que 512 px são reduzidas. Para vir dentro do jar: `src/main/resources/closelook_marcadores/`.

## Fichas de personagens

* **Ficha de personagem** (2 papéis + bolsa de tinta = 2 fichas em branco). Ao usar, escolhe-se o tipo (suspeito,
  vítima, testemunha, investigador, organização, secundário, desconhecido) e o nome.
* Campos: foto, nome, idade, gênero, descrição, ocupação/função, ID personalizado, apelidos, última localização,
  status (vivo, falecido, desaparecido, desconhecido) e observações. Aba **Relações** liga a ficha a outras fichas
  (com rótulo, ex.: "irmã"); aba **Documentos** vincula documentos e fotografias (uma fotografia vinculada pode
  virar a foto da ficha). Alvos vêm do quadro ou do inventário; o servidor confere se quem pede pode lê-los.
* No quadro: **+ Doc → Nova ficha** ou **Anexar ficha do inventário**. Miniatura com foto, nome e status; modo fixo
  amplia; aceita redimensionamento, linhas e notas como qualquer elemento.
* Permissões iguais às dos documentos (dono, administração ou `MANAGE_DOCUMENTS` no quadro editam).

## Livros e fotografias de outros mods

* Adaptadores (`br.com.closelook.compat`): **nativo** para livro escrito e livro e pena; **genérico** para itens
  com NBT `pages` (formato do Minecraft) e para fotos com PNG gravado no NBT do item. Outros itens são tratados
  como objetos comuns. Outros mods podem registrar adaptadores em `CompatRegistry.registerBook/registerPhoto`.
* Segurar o livro/foto e clicar no quadro ou na mesa anexa direto. Fotos dos mods **Camera** (henkelmax) e
  **Camerapture** são lidas do servidor e viram fotografias do Close Look. Pelo quadro: **+ Doc → Livro ou foto de outro
  mod…**, depois **Anexar** (o item fica com você), **Transferir** (o item fica guardado na investigação; quem
  gerencia pode **Retirar item físico**) ou **Copiar** (gasta um documento em branco e gera uma versão editável).
* Livros anexados são só leitura e abrem no leitor original do Minecraft; **Detalhes** mostra origem e revisões.
  Fotos importadas viram fotografias do Close Look (miniatura, ampliação, inserção em documentos e fichas).

## Arquivo e pastas

* **Arquivo** (tábuas + 2 ferro + baú): armário de gavetas que aceita **apenas pastas de arquivo do Close Look**.
  **Empilhável**: cada bloco tem **15 espaços**; blocos do mesmo Arquivo colocados um em cima do outro viram um
  móvel só (2 blocos = 30, 3 = 45…, até 16 de altura). As pastas da pilha ficam no bloco de baixo. Tirar um bloco
  da pilha passa o excedente para a parte de cima, se couber; o resto cai como item. Há versões em todas as
  madeiras vanilla (tábuas da madeira + 2 pastas + baú) e de **metal** (ferro + 2 pastas + baú; quebra com picareta). Não é um baú: a tela lista as pastas; pastas sem acesso aparecem trancadas, sem nome nem conteúdo.
* **Pasta de arquivo** (couro + 2 papéis = 2 pastas em branco). Ao usar uma em branco, escolhe-se o nome. No
  Arquivo, **Nova pasta** gasta uma pasta em branco do inventário; **Guardar pasta** ou clicar no bloco com a pasta
  na mão a coloca numa gaveta; **Retirar** devolve o item. Quebrar o Arquivo derruba as pastas; nada se perde.
* Cada pasta tem UUID, nome, dono, data de criação e de alteração, conteúdo e participantes. Guarda fichas,
  documentos, notas, páginas, fotografias e livros/fotos compatíveis de outros mods. **Guardar item** tira o item
  do inventário e guarda só a referência ao registro (sem duplicar); **Retirar** devolve um item ligado ao mesmo
  registro (ou o item original, no caso de livros de outros mods). Também é possível reordenar (▲ ▼) e mover
  entre pastas do mesmo Arquivo; dois cliques abrem a ficha ou o documento.
* Acesso: dono e administração têm tudo; o dono compartilha por nome com **Consultar** (só leitura) ou
  **Organizar** (guardar, retirar, renomear, mover). Participantes podem sair da pasta. Estar perto do Arquivo não
  dá acesso a nada: o servidor confere a pasta, o alcance do bloco e a permissão em cada pedido.
* **Ler como livro**: a pasta vira um livro montado, com duas páginas por vez. Cada documento entra com todas as
  suas páginas (papéis, notas, fotografias, livros) e cada ficha ocupa uma página. Um clique seleciona a página,
  o segundo abre a entrada já naquela página. Quem organiza monta o livro: **Guardar aqui** coloca o item logo
  depois da página selecionada, ◀ ▶ mudam a entrada de lugar e **Retirar** a devolve ao inventário.

## Páginas: fotos, sprites e notas

* **Fotos (imagens)** são retângulos que ocupam as linhas: o texto da mesma página (ou da mesma nota) não passa
  por baixo. Em cada linha o texto usa o maior trecho livre ao lado da imagem; se sobrar menos de 30 px, a linha
  fica vazia e o texto continua depois do fim da imagem. Texto girado segue a própria rotação e não contorna.
* **Sprites** (queimadura, digital, mancha, carimbo…) valem pelo pixel: só os pixels visíveis cobrem o que está
  embaixo, os cantos transparentes deixam o texto à mostra, e o clique seleciona o sprite só onde há pixel visível.
  Sprites não empurram o texto.
* **Grupos de notas** (até 4 por página): 1 nota fica no meio; 2 ficam lado a lado; 3 = duas em cima e uma embaixo,
  entre as duas; 4 = duas linhas de duas. No leitor, **Retirar nota** transforma a nota escolhida numa nota
  pequena própria que vai para o inventário (as demais se reorganizam; o grupo mantém ao menos uma), e **Colocar
  nota** põe uma nota pequena do inventário numa vaga livre (o item é consumido).
* Pastas ficam em `world/data/closelook_folders.dat`; o limite de pastas por jogador usa `maxDocumentsPerPlayer`.

## Documentos físicos no mundo

* Com um documento na mão, **agachar + clicar** numa face lateral de bloco prende o papel na parede; na face de cima
  começa uma pilha (ou aumenta a pilha que já está ali, até 16 papéis). Lajes e mesas também servem de apoio.
* **Na parede**: até 4 papéis por ponto — clicar num papel preso com outro documento na mão prende o novo ao lado,
  um pouco acima. Olhando um papel, aparece um contorno branco exatamente em volta dele (não da hitbox) e o clique
  abre aquele papel. Grupos de notas (2, 3 ou 4) aparecem agrupados no mundo. O tooltip mostra título e tipo. Quem pode retirar vê **Retirar do lugar** no
  leitor (ou bate no papel). Se a parede some, o papel cai como item; outras fontes de dano não o destroem.
* **Área de clique no chão**: como na parede, cada papel do chão tem a área do próprio tamanho (nota pequena,
  página grande, girando junto) e o contorno branco envolve só a folha olhada.
* **Pilha**: clique com documento na mão empilha; clique vazio lista os papéis (Ler / Retirar); agachado e vazio pega
  o de cima. Sem apoio embaixo, os papéis caem como itens. Um bloco de colisão inteira colocado em cima da pilha
  derruba os papéis como itens (como a moldura); blocos que não fecham o espaço, como o caldeirão, não derrubam.
* Cada papel guarda o item inteiro (identidade, conteúdo e referências continuam no registro do documento) e uma
  semente que varia rotação, posição, deslocamento e textura no desenho. Fotografias mostram a imagem real.
* Ler um papel exposto é livre para quem está ao alcance (ele está à vista); editar segue as regras do documento;
  retirar é de quem colocou o papel, do dono do documento e da administração. Tudo é salvo com a própria entidade.
* Texturas: `assets_source/tools/generate_paper_assets.py` (duas variações por tipo).

## Perguntas e respostas

* Na visão geral da investigação, **Perguntas** lista os desafios com a sua situação (sem resposta, tentou,
  resolvida). Quem tem acesso à investigação responde; a administração (DM) cria, edita e remove.
* Tipos: **escolha única**, **escolha múltipla** (conjunto exato), **resposta escrita** e **senha/código**.
  Comparação feita só no servidor, sem tolerância a erros: diferenciar ou ignorar maiúsculas, ignorar espaços
  externos, **comparação exata** caractere a caractere e várias respostas aceitas (formas de escrita).
* Modalidades: **Individual** (padrão de toda pergunta nova), **Coletiva** (um acerto resolve para a investigação
  ou para a equipe do placar configurada, registrando quem acertou) e **Competitiva** (o primeiro acerto na ordem
  de chegada ao servidor vence; os demais ainda podem acertar). Trocar a modalidade fica registrado e não altera
  as tentativas antigas (cada uma guarda a modalidade da época).
* Visibilidade das respostas, independente da modalidade: **Privada** (só quem respondeu e a DM), **Equipe**
  (mesma equipe do placar), **Investigação** e **Pública** (participantes veem; na pública o acerto também é
  anunciado a todos os jogadores online, sem o texto da pergunta nem a resposta).
* Acerto: som (identificador configurável; vazio = sem som), efeito (título, animação do item, partículas ou
  nenhum) e mensagem personalizada. Na coletiva, quem foi coberto pelo acerto também recebe o efeito.
* A DM vê na pergunta: respostas aceitas/alternativas corretas, regras, modalidade e histórico de trocas,
  participantes, todas as tentativas com horário e resultado, e o vencedor.
* Dados em `world/data/closelook_questions.dat`.

## Configurações

Servidor (`world/serverconfig/closelook-server.toml`, sincronizado com os clientes):

| Opção | Padrão | Efeito |
|---|---|---|
| `investigationsPerPlayer` | 4 | limite padrão de investigações próprias (a DM ajusta por jogador no painel) |
| `maxElementsPerInvestigation` | 256 | elementos por quadro |
| `maxAttachmentsPerInvestigation` | 128 | anexos por quadro (documentos, fotografias e fichas; notas e itens não contam) |
| `maxDocumentsPerPlayer` | 500 | documentos criados por jogador |
| `allowSharing` / `allowInvites` | true | compartilhamento e convites |
| `adminPermissionLevel` / `adminPlayers` | 2 / vazio | quem é administrador do Close Look |
| `loreTracking` | true | desligado, nenhum evento de lore é registrado |
| `loreOutlines` | true | desligado, nenhum contorno é desenhado |
| `books.allowBookImport` | true | desligado, só administradores importam livros |
| `books.booksPerPlayer` | 5 | livros que cada jogador pode enviar (administradores: sem limite) |
| `saveIntervalSeconds` | 60 | gravação periódica dos dados alterados |
| `automaticBackups` | true | desligado, o início do servidor não gera backups (os existentes ficam) |
| `backupsPerPlayer` | 2 | fixo em 2, como pede a especificação |

Cliente (`config/closelook-client.toml`; não muda nenhuma regra do servidor): `uiScale` (escala das telas do
Close Look, aplicada só enquanto elas estão abertas), `soundVolume` (sons de confirmação), `animations`
(entrada discreta das telas), `visualEffects` (contornos de lore e efeitos de resposta correta), `defaultZoom`
(zoom inicial do quadro), `staticMeshes` (objetos parados desenhados de uma vez só, muito mais rápido; desligue se outro
mod de vídeo os mostrar errado) e `documentDisplayMode` (modo de exibição dos documentos no quadro).

## Compatibilidade com modpacks

O Close Look funciona sozinho; integrações ficam em `compat/` (servidor e comum) e `client/compat/` (desenho),
separadas da lógica central. Nenhuma classe de outro mod é referenciada diretamente, e um adaptador com erro
é ignorado e registrado no log, sem impedir o carregamento.

| Interface | Implementações | Nível |
|---|---|---|
| `BookAdapter` | livro escrito do Minecraft; leitura genérica de NBT de livros | nativo / genérico |
| `CameraAdapter` | fotografias com PNG embutido no NBT | genérico |
| `InventoryAdapter` | inventário + cursor + conteúdo de caixas (shulker); itens com inventário pelo Forge (mochilas) | nativo / genérico |
| `CuriosAdapter` | Curios por reflexão (API nova e antiga), ativado só se `curios` estiver carregado | nativo |
| `ExternalStorageAdapter` | blocos `Container`; qualquer bloco com a capability de inventário do Forge | nativo / genérico |
| `RenderingAdapter` | desenho protegido: renderizador de outro mod que falhar vira marcador "?" | — |
| `ItemModelAdapter` / `BlockModelAdapter` | modelo do item / do bloco | nativo (Minecraft/Close Look), genérico (outros mods), não suportado (sem modelo) |

* O rastreamento de lore usa os adaptadores de inventário (vê objetos em slots do Curios, caixas e mochilas) e
  de armazenamento (funis e armazenamentos de outros mods contam como "guardado").
* O nível de suporte aparece na edição de elementos de item/bloco do quadro e em `/closelook compat`, que lista
  as integrações ativas, o estado do Curios e o nível do item na mão.
* Outros mods podem registrar adaptadores com `CompatRegistry.register*` e `ClientCompat.registerItem/registerBlock`.

## Backups individuais

* A cada início do servidor, cada jogador com dados ganha o backup do dia em
  `world/data/closelook/backups/<UUID>/<AAAA-MM-DD>/backup.dat`, feito a partir do que foi gravado no
  encerramento anterior. Reiniciar várias vezes no mesmo dia substitui só o backup daquele dia.
* Conteúdo: investigações das quais o jogador é dono (quadro, elementos e posições, relações, grupos,
  participantes, permissões, histórico e perguntas), os documentos/notas/fotografias e fichas dele e os
  referenciados por essas investigações e pelas pastas do Bloco de Arquivo dele (com ordem e referências).
  As imagens não são copiadas: ficam referenciadas pelo hash no armazenamento, que nunca as apaga.
* Investigação compartilhada entra só no backup do dono, com os participantes daquele dia.
* Retenção: os dois backups mais recentes de cada jogador. A gravação usa arquivo temporário, releitura para
  validar e troca atômica; só depois os antigos são removidos. Se algo falhar, o erro vai para o log e os
  backups anteriores e os dados principais ficam intactos.
* `/closelook backups` abre seus backups: data, investigações, dados incluídos, **Restaurar tudo deste dia** ou
  ↺ para uma investigação, sempre com confirmação. Restaurar não altera o backup, e o outro continua disponível.
  Nada que hoje pertence a outro jogador é alterado (por exemplo, uma investigação transferida depois).
* A DM vê e restaura os backups de qualquer jogador na aba **Jogadores** do painel; a ação fica na auditoria.

## Painel da DM

* `/closelook admin` (só administradores) abre o painel. Tudo é montado e validado no servidor; nada do painel,
  em especial a **Visão da Verdade**, é enviado a quem não é administrador.
* **Resumo**: investigações, jogadores, documentos, cópias, fichas, fotografias, perguntas, objetos de lore, pastas
  e atividades recentes (auditoria + histórico das investigações).
* **Lore**: segure um item e use **Marcar item da mão** (um item por vez: cada exemplar recebe UUID próprio).
  Configura nome, descrição, categoria, importância, contorno (liga/desliga e cor hexadecimal) e investigação
  vinculada. O servidor registra só o que observa: coleta, transferência (pegar o que outro largou), guardar e
  retirar de contêineres, descarte, morte do portador, destruição (lava, fogo, vazio, explosão, tempo esgotado),
  funis, e uma varredura dos inventários online a cada 5 s (última localização, portador e **duplicação** — o
  mesmo UUID em dois lugares). Inventários offline e armazenamentos não integrados não são "vistos".
* **Documentos**: abrir (ver, editar, restaurar versões), marcar como oficial, bloquear edição (só a DM edita),
  arquivar/recuperar (arquivado fica só leitura), árvore de cópias e **comparar versões** ("a-b": linhas
  removidas/acrescentadas, imagens, sprites e notas).
* **Jogadores**: investigações próprias e compartilhadas, documentos, fichas, pastas, objetos de lore com ele,
  limite individual (+1, −1, padrão), bloqueio de edição, permissão de administrador do Close Look (lista
  `adminPlayers` da configuração) e histórico da auditoria.
* **Investigações**: abrir (editar e compartilhar pela tela normal), bloquear, arquivar/restaurar (arquivada fica
  só leitura), duplicar, transferir para qualquer jogador conhecido e excluir (digitando o nome; remove também as
  perguntas).
* **Visão da Verdade**: acontecimentos oficiais, identidades verdadeiras, relações, motivações, informações ocultas
  e conexões não descobertas, com texto livre e investigação vinculada.
* **Auditoria**: toda ação do painel fica registrada (quem, quando, o quê, alvo), com filtro.
* **Ferramentas**: busca global (inclusive no texto dos documentos), **Exportar JSON**, **Gerar relatório**,
  **Detectar duplicatas** e **Importar** um JSON colocado em `world/closelook/exports` (só cria registros que
  ainda não existem; nada é sobrescrito). Imagens não entram no JSON (são referenciadas pelo hash).
* Dados em `world/data/closelook_lore.dat` e `world/data/closelook_admin.dat`.

## Mesas, quadros, carimbos e gravador

* **Mesas de investigação** em todas as madeiras vanilla (receita com as tábuas da madeira; a mesa original, de
  nogueira, usa couro no centro). O gaveteiro tem **2 gavetas (18 espaços)**: clique direito na parte de baixo
  da mesa abre as gavetas; no tampo, abre a investigação. Quebrar a mesa derruba o que estava nas gavetas.
* **Quadros**: 1x2 (1 bloco de altura × 2 de largura), 2x2 e 2x4 (2 × 4; receita: dois quadros 2x2).
* **Carimbo**: clique direito com um carimbo em branco abre a grade de desenho (24×24, 5 tintas). Ao gerar, o
  servidor sorteia a identidade: alguns pixels saem com o tom levemente diferente, então dois carimbos com o mesmo
  desenho imprimem diferente e uma cópia aparece lado a lado. Com o carimbo no inventário, o editor de documentos
  mostra o ícone ◉: o cursor vira a prévia com contorno e o clique carimba. O servidor só aceita a impressão de
  um carimbo que está com quem salva e grava sempre o desenho do item.
* **Carimbo de assinatura**: igual ao carimbo, com a grade fina e larga (56×12). As variações de tom de carimbos e
  assinaturas são sutis a olho nu e ficam bem visíveis pela lupa.
* **Lupa**: com ela no inventário, a tela de documentos ganha **Lupa** (o cursor vira uma lente que amplia o que
  está embaixo) e **Comparar** (escolhe outro documento do inventário e divide a tela, uma página de cada lado).
* **Gravador portátil**: não abre mais investigações. Na mão, o clique direito abre a telinha da fita; agachado
  (Shift + clique) coloca no chão. No encaixe de Curios ou no inventário ele também grava e toca: J começa e para,
  K abre a tela, e o som acompanha quem o leva. No modelo, os botões do topo funcionam olhando
  para eles: rebobinar, tocar, parar e o vermelho de gravar; a luz pisca enquanto grava. Clicar no corpo abre a
  tela (fita, etiqueta escrita, contador e botões). Grava sempre no fim do áudio que já existe (nunca por cima) e
  para sozinho no fim da fita com o som de fim de fita. Tocar com a fita no fim repete os últimos 5 segundos; para
  voltar ao começo, rebobine — no gravador colocado leva alguns segundos (6 s de fita por tick: 5 min em 2,5 s,
  20 min em 10 s), com o chiado do rebobinar; qualquer outro botão interrompe. Redstone: nível 3 rebobina, 2 toca, 15 começa a gravar, 14 para a gravação.
* **Voz**: com o Simple Voice Chat (opcional), o gravador capta a voz de quem está perto, com o volume conforme a
  distância até ele, e toca a fita como som posicional no lugar do gravador. Sem o Voice Chat a fita
  grava só os sons em volta. Áudio em `<mundo>/data/closelook/recordings/<id>.clrc`, gravado ao parar e a cada salvamento.
* **Sons em volta**: a fita também guarda o que o servidor toca por perto, no volume da distância: blocos colocados e
  quebrados, passos, portas, bichos, explosões, trovões, toca-discos e outras fitas tocando. Não entram os sons que só
  existem no cliente de cada um (chuva, ambiente das cavernas) nem uma música que já estava na metade.
* **Fitas cassete**: normal (5 min, rolo branco), estendida (10 min) e grande (20 min). Embaixo do nome, o tooltip
  diz se a fita é **original** ou **cópia** e se **precisa rebobinar**. Agachado + clique com a fita na face de cima
  de uma superfície a deita ali (clique pega de volta); um bloco inteiro colocado por cima a derruba como item.
* **Lápis**: com a fita numa mão e o lápis na outra, segure o botão direito para rebobinar à mão (mais devagar que o
  gravador), com o som do rebobinar. Gravador e fitas são
  tingíveis com corantes na bancada. Clicar no quadro com uma fita a prende ali (não toca no quadro); ligue uma
  **Transcrição** (papel branco de linhas azuis, novo tipo de documento) a ela com uma relação.
* **Copiadora de fitas**: original de um lado, fita virgem do mesmo tipo do outro; a cópia toca o áudio inteiro e
  leva o tempo real dele. Tirar uma fita no meio cancela.
* **Controle do gravador**: Shift + clique num gravador colocado vincula; depois, o clique faz o gravador gravar
  até o fim da fita e só quem apertou ouve o aviso sonoro. O gravador precisa estar carregado.
* **Molduras de fotos**: a moldura de parede (face lateral) guarda um grupo de até 4 fotografias em grade 2x2; o
  porta-retrato fica em pé em cima da mesa com uma foto. Clique com uma fotografia para colocar (na célula que você
  olha), clique vazio abre a foto olhada, agachado retira (mesmas regras de quem retira papéis). Moldura vazia sai
  com agachar + clique ou batendo nela (quem colocou ou administração). Fotos de outros mods (Camerapture e afins)
  também entram direto: a imagem vira uma fotografia do Close Look e o item original fica guardado na moldura, voltando
  igual quando retirado.
* **Papéis na parede nunca se sobrepõem**: o leque de papéis de um ponto é espaçado pelo contorno real de cada folha,
  e um papel ou moldura novo é recusado ("Sem espaço") se cobrir outro papel ou moldura da mesma parede.
* **Objetos na mesa**: agachado, clique na face de cima com uma fita, o lápis, um copo, xícara, taça, frasco ou tubo
  para deixá-los ali, como o porta-retrato: onde você clicou (até os cantos do bloco) e de frente para você; se
  encostaria em outro objeto, é recusado. Clique pega de volta; sem apoio caem.
* **Copo, xícara, taça e xícara de café**: vêm vazios. Com uma bebida na outra mão, o clique enche (poções, leite,
  mel e bebidas de outros mods; grãos de cacau viram café). O líquido pega a cor da bebida: a cor da poção, ou a cor
  dominante do sprite do item. Segurar o clique bebe (os efeitos valem; café dá velocidade e pressa) e o recipiente
  fica sujo com o resto da bebida e a marca de quem bebeu.
* **Servir na mesa**: olhando um copo, xícara, taça, tubo ou frasco deixado na mesa (aparece o contorno branco, o
  mesmo dos papéis da parede, também em pilhas de papéis e molduras), clique com
  uma bebida na mão: o líquido é copiado para lá com todos os atributos, sem gastar o da mão. Com mod de café instalado
  (item `coffee_beans` e afins), os grãos de café substituem o cacau.
* **Frasco pequeno (tempero/veneno)**: encha com uma poção; clique com ele num copo com bebida (na outra mão ou na
  mesa) para colocar o líquido dentro, até 5 líquidos diferentes por bebida. Quem bebe recebe os efeitos de tudo, mas
  nada mata: dano instantâneo não vale e murchar vira veneno. O frasco guarda o DNA de quem o encheu.
* **Laboratório**:
  * **Coletor de amostras**: clique num copo usado, frasco ou tubo de ensaio (na outra mão ou na mesa): sai uma
    **amostra** com código (ex.: AM-7K3QZ), sem revelar nada.
  * **Analisador de laboratório** (só administração: sem receita; só a administração coloca e quebra; qualquer jogador
    usa): clique com a amostra e espere 15 minutos, para qualquer tipo de leitura (a telinha da frente mostra a porcentagem e "OK" no fim); clique de novo para retirar o **laudo** (genético quando há DNA; **laudo químico**, sem nenhuma menção a DNA, quando é só líquido), um papel timbrado
    de laboratório (faixa verde-azulada com frasco e "LAB", ícone próprio) só de leitura (o texto só a administração edita) que abre como documento e vai para o chão, a parede,
    o quadro e fichários como qualquer papel.
  * **Laudo**: código de cores de cada líquido (todo líquido, poção ou bebida de outro mod tem o seu, sempre o mesmo) e
    código de letras A/C/G/T de quem deixou a marca (tirado do nome de exibição, sempre o mesmo). Nomes não aparecem:
    identifica quem compara com laudos de referência.
  * **Referências**: encha um tubo de ensaio com um líquido conhecido, colete e analise. O papel do laudo traz o
    visualizador (bolinhas coloridas ligadas a um nó, em pixel art), as cores escritas e o DNA; junte os papéis num
    fichário de líquidos. A aparência das bolinhas vem de `data/closelook/lab/visualizer.png` (editável por
    datapack; fonte em `assets_source/textures_src/lab_visualizer_template.png`).
  * **Digitais**: no editor, a digital tem um campo de nome. Só a administração grava uma digital verdadeira (com
    qualquer nome, real ou inventado); a que um jogador desenha é ilustrativa. Com o coletor na mão e a lupa no
    inventário, ligue a lente sobre uma digital verdadeira num papel de lore e clique para coletar a amostra.
  * `/closelook dna <nome>` (administração): grava um DNA falso no copo usado, frasco ou amostra da mão.
* **Máquina de escrever** (3 botões de pedra, 5 ferros e 1 papel): clique com papel ou um documento em branco para
  pôr a folha no rolo; clique vazio para datilografar (abre direto o editor, com uma área de texto pronta e o som
  das teclas, "clec, clec", e o sininho ao pular linha); agachado e vazio tira a folha. O botão "Som das teclas"
  no editor liga e desliga o som (vale só para você e fica salvo na configuração do cliente).
* **Carta** (2 papéis): guarda um papel ou uma foto do Close Look. Com o papel na outra mão, clique na carta para
  guardar; no inventário, botão direito na carta com o papel no cursor guarda e com o cursor vazio tira. Clique
  na carta abre o papel com a cartinha aberta ao lado; o papel continua guardado nela. Agachado, tira o papel.
  Carta + corante = colorida; + pétalas rosa = branquinha com coração rosa; + pó de blaze = branquinha com
  foguinho. Com o carimbo (já desenhado) na outra mão, a carta recebe o carimbo de verdade (aparece na cartinha
  aberta e no ícone, na cor da tinta).
* **Carta no mundo**: agachado, clique num bloco com a carta para deixá-la no chão, na mesa ou na parede, como os
  papéis (mesmo contorno, abrir e retirar). Fechada, mostra o envelope com a cor, o coração/foguinho, o lacre e o
  carimbo, sem revelar o título de dentro; abrir rompe o lacre e ela passa a aparecer aberta.
* **Sinete de lacre** (favo de mel, corante vermelho e graveto): com a carta (com algo dentro) na outra mão,
  lacra com cera vermelha. Abrir ou tirar o papel rompe o lacre, e a carta passa a mostrar o lacre rompido.
* **Objetos na mesa** (copos, louça, garrafas, cinzeiro, caixa...) têm as faces sombreadas como os blocos
  (sem a sombra redonda de entidade embaixo).
* **Louça** (agachado + clique numa mesa, como os copos): prato e pote (brancos), talheres de metal, guardanapo
  (branco, tingível como a armadura de couro), vaso de vidro e de cerâmica (clique com uma flor — as mesmas do vaso do
  Minecraft; mão vazia tira), jarra de suco (bebida enche 4 doses; copo vazio serve uma, na mão ou na mesa).
  * Comida no prato/pote: com a comida na outra mão ou clicando na mesa. Come-se mesmo sem fome; o frasco pequeno
    envenena a comida como as bebidas. Depois de comer o prato fica sujo, com o resto e o DNA de quem comeu.
  * Sentado (cadeira ou qualquer assento), mão vazia: come do prato e bebe do copo direto na mesa; os talheres ao
    lado ficam sujos.
  * Louça suja (copos, pratos, potes, talheres) é lavada clicando na água, num caldeirão com água ou em qualquer
    bloco de qualquer mod com "sink" (ou pia, lavabo, basin, washbasin) no nome.
  * Montar o lugar à mesa: guardanapo embaixo (aparece na cor tingida); agachado, clique no guardanapo com prato,
    talheres ou copo para pôr em cima. Prato, talheres e copo podem ficar encostados. Tirou o guardanapo, descem.
  * Laudo da comida: a comida aparece em quadrados coloridos (os temperos e o DNA continuam bolinhas).
* **Bebidas alcoólicas**: garrafas de vinho tinto e branco, whisky, vodka, rum, gin, cachaça, tequila e cerveja,
  e o copo de whisky. A garrafa tem doses (6 no vinho, 8 nos destilados, 2 na cerveja): com um copo vazio na outra
  mão serve uma dose; segurando o botão bebe no gargalo. Fica de pé na mesa (agachado + clique): clique nela com um
  copo vazio para servir, ou clique num copo na mesa com a garrafa; sentado, mão vazia, bebe da garrafa ali mesmo.
  Por enquanto beber não dá efeito nenhum (os efeitos vão ser ligados a um mod de efeitos em
  `LiquorItem.drink`). Funciona com o frasco de veneno e com o laudo, como as
  outras bebidas. Gerador: `assets_source/tools/liquor_assets.py`.
* **Charuto**: segurar o botão traga (pose de levar à boca, fumaça); depois de 8 tragadas vira bituca. Aceso solta
  fumaça na mão. Na mão o charuto é 3D: em primeira pessoa a mão leva ele até a boca ao tragar; em terceira pessoa usa a
  pose de levar à boca. A fumaça é uma partícula própria, fininha (`particle_assets.py`). Charuto aceso solta fumaça
  também deitado na mesa. A caixa de charutos vem fechada: mão vazia abre; aberta, clicar dentro tira um charuto e
  clicar na tampa (ou na caixa vazia) fecha. Cinzeiro (bitucas; charuto aceso fica apoiado na borda soltando
  fumaça, mão vazia pega de volta) e caixa de charutos (10; mão vazia pega um).
  Gerador: `assets_source/tools/tableware_assets.py`.
* **Laudo**: "LAUDO QUÍMICO"/"GENÉTICO" em preto na faixa timbrada, entre o "LAB" e os pontinhos. Na parede, o
  nome e o código aparecem dentro da faixa azul. A marca d'água não empurra mais as linhas de texto.
* **Quadro**: com vários elementos selecionados (Ctrl + clique), Delete apaga todos com uma confirmação só.
  Ctrl + rodinha gira o elemento sob o mouse (ou os selecionados) de 15 em 15 graus; com Shift, de 5 em 5.
* **Máquina de escrever**: no editor, "Concluir" salva e tira a folha (som do carro e do sininho); "Página nova"
  tira a folha e coloca outra (papel ou documento em branco do inventário; no criativo não gasta), já aberta.
* **Recorte na moldura**: ao pôr uma foto na moldura (do Close Look, Camerapture ou Camera) abre a tela de recorte:
  arraste o retângulo para mover, os cantos mudam o tamanho e a rodinha aproxima; "Aplicar" grava o recorte e a
  foto preenche a janela da moldura. Quem colocou a moldura (ou a administração) clica na foto para recortar de
  novo; os outros abrem a foto. Sem recorte, a foto aparece centralizada preenchendo a janela.
* **Envio de imagens espaçado**: o servidor manda no máximo 2 pedaços de 30 KB por tick para cada jogador; as fotos
  grandes das câmeras (7–8 pedaços) não se perdem mais no caminho.
* **Fundos editáveis das telas**: `textures/gui/button.png` (botão normal / mouse em cima / desativado, 200x20
  cada, borda de 3 px) e `textures/gui/folder.png` (pasta 64x64 com faixa de 24 px no topo; ficha de papel 64x32
  normal e com o mouse em cima). Todas as telas do mod usam essas texturas; edite em pixel art e o jogo estica o meio.
  O gerador `assets_source/tools/ui_assets.py` recria as originais.
* **Tingir a carta** funciona como a armadura de couro: vários corantes juntos (e a cor que ela já tinha) se misturam
  e mudam o tom. Na mesa/chão a carta tem 1 pixel de altura.
* **Marca d'água**: aparece na lista de camadas como "Marca d'água", não é clicável no papel (não pega o
  clique das outras camadas) e é selecionada pela lista para desligar ou remover.
* **Editor**: Ctrl+Z desfaz e Ctrl+Y (ou Ctrl+Shift+Z) refaz, até 100 passos.
* **Páginas**: o que passa da borda do papel é cortado (um carimbo no canto mostra só a parte dentro da folha). Uma
  imagem pode virar **marca d'água**: ocupa a página inteira, bem clara, atrás de tudo.
* **Painel da DM em cards**: objetos de lore e documentos aparecem como cards com ícone ou foto. Papel de lore
  destruído (fogo, lava, vazio) fica com contorno vermelho e o motivo.
* **Lâmpada vintage**: filamento aparente que brilha amarelo (luz 14; a cor da luz do Minecraft é sempre a mesma, o
  amarelo está no vidro e no filamento). Pendura no teto ou fica de pé; clique acende/apaga e redstone acende.
* **Cadeiras giratórias** (escritório, madeira e couro): clique para sentar. Sentado, o tronco fica preso ao encosto
  e a cabeça olha até 100° para cada lado; segurando **Ctrl** (tecla configurável "Girar a cadeira") e mexendo o
  mouse para os lados, a cadeira gira junto com você. Base e assento são modelos separados
  (`block/<cadeira>_base` e `block/<cadeira>_seat`, com `.bbmodel` em `assets_source/blockbench/blocks`): edite os
  dois no Blockbench; o assento gira em torno do centro do bloco e a frente dele aponta para o norte.
* **Fichários**: os antigos "livros" do Close Look (inclusive os importados de outros mods) agora são fichários, com
  capa de argolas.
* **Mesa e quadro vinculados**: uma investigação vinculada à mesa/quadro de um jogador só abre por esses blocos e
  não aparece no bloco de outro jogador até ser desvinculada. Só o dono do bloco ou um administrador o quebra;
  quebrar desvincula.
* **Seletor de fotos**: a tela de importar imagem mostra miniaturas dos PNG de `closelook_images`.

## Livros importados, mesa de trabalho e microscópio

* **Livro em branco**: clique com ele, cole o link de um livro do Project Gutenberg e o servidor baixa texto, capa e
  imagens, cada uma no seu lugar. O livro em 3D usa a capa verdadeira e o corpo na cor dela. O dono do servidor pode
  desligar a importação na configuração.
* **Limite e catálogo**: cada jogador envia até `booksPerPlayer` livros; pegar um exemplar de um livro que o servidor já
  tem não baixa de novo nem conta. Na aba **Livros** do painel da DM ficam todos os livros, com nome de exibição e conta
  de quem enviou; dali se pega um exemplar, exclui o livro, liga ou desliga os envios e muda o limite.
* **Cópia**: livro importado + livro em branco na mesa de trabalho. A cópia tem a mesma capa, os mesmos riscos e as
  mesmas folhas arrancadas; os marcadores de página ficam no original.
* **Na leitura**: caneta e marca-texto riscam o trecho selecionado, o marcador de página fica para fora do livro, a
  lupa amplia e a folha pode ser arrancada (com a tesoura, corte reto). Arrancar também vale para documentos de várias páginas.
* **Estante** (uma de cada madeira): guarda livros importados, fichários, livros do Minecraft e de outros mods (os que faltarem entram pela etiqueta
  de item `closelook:shelf_books`). O livro na mira sai um pouco da fila, com contorno,
  nome e autor na tela; clique para pegar, ou com um livro na mão para guardar.
* **Mesa**: porta-lápis, almofada de carimbo (um carimbo comum e um de assinatura), lupa, porta-copos com encaixe e
  jogo de pratos e talheres. O que está na mesa por perto vale como se estivesse com você.
* **Lâminas e microscópio**: ponha uma amostra na lâmina e a lâmina no microscópio para ver a química (bolinhas na
  mesma cor do laudo), o DNA (mesmas letras) e o vírus montado a partir dela. Outro líquido pingado na lâmina reage com
  o tempo; leite desfaz poções. O botão da câmera transforma o que se vê numa **fotografia** do mod.
* **Tira de teste** (papel + beterraba + corante azul, rende 4): clique num copo, frasco, garrafa, prato, amostra ou lâmina, na
  outra mão ou na mesa. Três quadradinhos acusam **veneno** (vermelho), **álcool** (azul) e **remédio** (verde), sem dizer o nome da
  substância. Uso único; a tira usada fica na mesa ou presa a um laudo. Itens de outros mods entram pelas etiquetas
  `closelook:test_strip/poison`, `alcohol` e `medicine`.
* **Centrífuga**: separa os líquidos misturados de uma amostra e os compostos de um extrato.
* **Laudo com amostra**: a amostra pode ficar presa ao lado do laudo ou de uma carta.

## Química

Cada efeito do jogo, do Minecraft ou de qualquer mod, é um composto com um código de cores próprio e sempre igual.

1. **Tubo de ensaio**: enche com bebida, poção ou comida. O **suporte** guarda os tubos em pé.
2. **Bico de gás**: ferve o tubo; em 10 s sobra o extrato, aos 20 s avisa e aos 28 s queima.
3. **Centrífuga**: separa um extrato de vários efeitos em um tubo para cada.
4. **Conta-gotas**: mistura tubos. Cores opostas se atacam (dá para testar antes na lâmina).
5. **Uso**: o extrato entra numa comida ou bebida, que mantém o que já tinha; vira **comprimido** (com açúcar) ou
   **injeção** (seringa). Leite fervido é a base neutra: com um extrato, faz o **antídoto** dele.

No microscópio, o botão de comparar põe a lâmina ao lado de algo conhecido: fileiras iguais ganham o mesmo número.
Analisador, microscópio e centrífuga não têm receita: só pelo criativo. A **lixeira de resíduos** recebe o que foi gasto.

### Farmácia
Guia completo, com a tabela de cores de todos os efeitos: [docs/quimica.md](docs/quimica.md) ou `docs/quimica.html`.

* **Agitador**: mais um tubo igual sobe uma força (até III); água perde uma força e dobra o tempo (até 10 min); outro produto mistura pela regra das cores. 6 s, um tubo vazio recolhe.
* **Prensa de comprimidos**: tubo + açúcar (+ corante) e clique de mão vazia: 4 comprimidos em 3 s.
* **Frasco laranja** (32), **caixinha** tingível (24) e **vidro de xarope** (8 doses, 4 por tubo). Agachar e clicar no ar abre o rótulo: paciente, remédio, dose, vezes por dia, quem receitou e aviso. Passar das doses do dia dá enjoo. Na mesa, o rótulo e a quantidade aparecem no objeto.
* O coletor e a tira de teste leem o que há dentro, e não o que o rótulo diz.
* **Guia Médico**: livro + tubo de ensaio. Textos em `closelook.med.*`; as páginas são montadas em `MedicalGuideScreen`.
* Modelos e texturas saem de `assets_source/tools/pharmacy_assets.py`.

## Caixas, maletas, prateleira e dinheiro
- **Nome**: caixas, bolsa e maletas têm um campo de nome na tela; ele aparece no item e ao mirar.
- **Bolsa**: abre em duas metades a partir do zíper do meio.
- **Caixas** (cinza, azul, vermelha, laranja, bege): levadas com as duas mãos; cheias, prendem a pessoa até serem postas no chão ou na prateleira. Bolsa, maleta de couro (tingível, com senha) e maleta segura branca.
- **Prateleira de metal**: dois andares, três colunas, dois por coluna (12 lugares). Sem o de baixo, o de cima desce.
- **Dinheiro**: usa as notas, moedas e carteiras do Jack's Economy quando ele está instalado. Montes no chão, maços, notas rasgadas, sujas ou com sangue, dinheiro em envelopes, fichas de cassino e máquina de troca (funil em cima, saída embaixo, redstone segura).
- **Papelzinho de ícones**: desenho de 16×16 para documentos e para a maleta segura. `/closelook icons on|off [jogador]`.
- **Sangue em papéis**: quatro estados, com o nome do dono; o seco precisa da solução amolecedora antes da coleta.

## Modo de interação

A tecla **H** (muda em Controles) liga e desliga. Desligado, que é o padrão a cada entrada no mundo, a mira atravessa os
objetos postos no chão e na mesa: sem contorno e sem clique. Ler vale sempre (papéis na parede e no chão, molduras de
parede e livros). Blocos funcionam nos dois modos. Regra em `world/InteractionMode.java`.

## Bob Effects

Segundo mod, na pasta `bobeffects/`, com jar próprio. Funciona sozinho; com o Close Look, ganha o painel das bebidas.

* **Sintomas** (efeitos `bobeffects:<nome>` e etiquetas de jogador de mesmo nome, com `_2` e `_3` para mais força):
  `myopia`, `fever`, `dizziness`, `pain`, `faintness`, `chills`, `drunk`, `panic`, `calm`, `euphoria` e `hallucination`. Mudam o mundo e as telas de leitura
  (`readingScreens` em `config/bobeffects-client.toml`); inventário e barra de itens continuam nítidos.
* **Óculos**: clique direito põe no rosto e corrige a miopia. Mais de 7 corações de dano de uma vez derruba
  (`glassesFallDamage` em `serverconfig/bobeffects-server.toml`); com linha na bancada nunca cai.
* **Bebedeira**: na aba **Bebidas** do painel se escolhe, para cada bebida, a chance, a força e o que vem junto. A
  etiqueta `alcohol_resistance` deixa a pessoa imune.
* **Erva-da-névoa**: nasce nas florestas, planta-se na grama e cresce em quatro estágios. Folha seca vira fumo; com a
  **seda** numa mão e o fumo na outra, segurar o botão enrola o cigarro. Com o Close Look ele é parente do charuto
  (`JointItem` estende `CigarItem`): deita na mesa, descansa no cinzeiro e deixa bituca.
* **Química** (com o Close Look): folha fervida dá um calmante; o extrato fervido de novo vira o da balinha e, mais uma
  vez, o do cristal. Outro mod acrescenta os seus em `br.com.closelook.api.LabExtras`.
* **Dependência** (`Habits`): costume de 0 a 100 por substância; 50 vicia. `/bobeffects habit <jogador>` mostra e muda;
  a etiqueta `addiction_resistance` deixa imune; `addiction`, `addictionSpeed` e `recoveryPerMinute` ficam em
  `serverconfig/bobeffects-server.toml`. A seringa vazia colhe sangue, e o laboratório acha a causa e faz a cura.
* O desenho dos efeitos é um shader só: `bobeffects/resources/assets/bobeffects/shaders/program/vision.fsh`.

### Doenças
`/bobeffects disease` (ou painel, aba Bebidas, Criar doenças) abre o criador: nome, ícone, até 6 efeitos de qualquer mod, progressiva ou não, passageira, fixa ou incurável, som abafado ou de robô, e qualquer consumível como cura. São 16 por mundo. `/bobeffects disease give|cure <alvos> <número>`.
Cada efeito da doença tem a sua condição (`When`): sempre, chovendo, tomando chuva, raios, na água, manhã, tarde, dia, noite, sol, escuro, frio ou calor. O mesmo efeito pode entrar duas vezes com condições diferentes.
A cura vale pelo produto, e não pela forma: comprimido, xarope, injeção ou frasco do mesmo antídoto curam igual.
Cada doença é um efeito de verdade, então no Close Look o sangue do doente leva ao antídoto pela centrífuga. Com o Sound Physics Remastered instalado, o som não é alterado.

## Editar modelos e texturas e recompilar

1. **Textura**: edite o PNG em `src/main/resources/assets/closelook/textures` (ou
   `bobeffects/resources/assets/bobeffects/textures`), mantendo no máximo 512 px por lado.
2. **Modelo**: abra o `.bbmodel` de `assets_source/blockbench` no Blockbench e exporte (Export → Java Block/Item) por
   cima do JSON de mesmo nome em `models/block` ou `models/item`.
3. **Compile**: `.\gradlew build`. Os dois jars saem em `build/libs`.

Os programas de `assets_source/tools` redesenham tudo do zero: não rode o gerador de algo que você editou à mão.

## Modelos e texturas

* Fontes editáveis do Blockbench: `assets_source/blockbench/{blocks,items}/*.bbmodel` (texturas embutidas e
  ligadas ao PNG do projeto por `relative_path`).
* Runtime: `src/main/resources/assets/closelook/{models,blockstates,textures}`.
* `assets_source/tools/generate_assets.py` gerou a primeira versão de tudo isso. **Depois de editar um modelo no
  Blockbench, exporte pelo próprio Blockbench** (Export → Java Block/Item) e não rode o gerador para esse modelo,
  ou a edição será sobrescrita (use `--only nome` para regenerar apenas modelos específicos).
  `generate_character_assets.py` e `generate_archive_assets.py` geram os recursos das fichas e do Arquivo/pastas.
  `generate_extra_assets.py` gera o carimbo, as mesas e Arquivos por madeira (e os segmentos da pilha do Arquivo),
  os quadros 1x2/2x4 e as fontes `.bbmodel` dos itens planos (placa 16×16; o JSON de runtime continua
  `item/generated`). Rode-o depois de `generate_archive_assets.py`. O gravador, as fitas, a copiadora, o controle,
  o carimbo de assinatura e a lupa vêm de `recorder_assets.py`; molduras, lâmpada, cadeiras e lápis vêm de
  `furniture_assets.py`. Ambos são chamados por ele. Livros, estantes, objetos de mesa, pratos e os aparelhos novos do
  laboratório vêm de `desk_lab_assets.py`; tubos, bico de gás, conta-gotas, seringa, comprimido e lixeira, de
  `chemistry_assets.py`; a mãozinha do modo de interação, de `interface_assets.py`; os óculos e os ícones do Bob Effects, de
  `bobeffects_assets.py`.

## Administração

* Aba **Guia** do painel: todas as etiquetas, comandos, opções e itens explicados por assunto, com busca. Os textos são
  `closelook.guide.*` nos arquivos de idioma; um teste acusa qualquer item novo que fique sem explicação.
* Aba **Provas** do painel: todo carimbo, assinatura e gravação fica registrado com o ID; **Restaurar cópia exata**
  entrega o carimbo com a mesma identidade ou uma fita com cópia do áudio.
* Dados do mod são gravados de forma atômica com a versão anterior em `.bak`; um arquivo corrompido é recuperado
  da cópia anterior ao iniciar o servidor.

* Administrador (DM): op com nível ≥ `adminPermissionLevel` (padrão 2) ou UUID listado em `adminPlayers`
  (`world/serverconfig/closelook-server.toml`).
* `/closelook limit <jogador> [<n>|reset]` consulta ou define o limite individual de investigações.
* A administração do servidor tem acesso total a qualquer investigação e pode convidar mesmo com
  `allowInvites = false`.
