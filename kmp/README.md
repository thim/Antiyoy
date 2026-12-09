# Antiyoy — port Kotlin Multiplatform (KorGE)

Port do Antiyoy (libGDX/Java, pasta `core/` na raiz do repositório) para Kotlin Multiplatform,
com renderização em [KorGE](https://korge.org) e saída para web (JS e WebAssembly) e JVM.
Além das regras do original, traz peças e regras novas, o modo arquipélago, névoa de guerra e um editor de mapas.
Tudo o que é novo pode ser desligado no menu ("Novidades: não"), voltando ao jogo clássico.

## Estrutura

| Módulo | Conteúdo |
| --- | --- |
| `core/` | Lógica pura em `commonMain`, sem dependência de renderização: campo hexagonal, províncias, economia, unidades, combate, turnos, gerador de mapas (continente e arquipélago), IA (fácil, normal, difícil, especialista, balanceador), névoa, desfazer, salvamento e editor de mapas. |
| `src/` | App KorGE: menu, tela do jogo e do editor, câmera (arrastar/zoom/pinça), HUD, sons. |
| `art/` | Arte "Ilhas de brinquedo" em SVG gerado por código: `sprites.py` (peças e terreno do original), `sprites_extra.py` (peças novas, porto, barco, especiais das ilhas), `editor_icons.py` (ícones do editor) e o exportador `export.py` (usa `rsvg-convert`). |
| `resources/` | PNGs exportados de `art/` (`tiles/` hexágonos, `fe/` sprites, `ui/` ícones), mais fonte, sons e o ícone de fim de turno do jogo original. |
| `web/` | `index.html` usado em todos os builds web: meta tags de celular e bloqueio do zoom/rolagem do navegador (o jogo trata pinça e arrastar). |

Mapeamento das classes originais:

| Original (Java) | Port (Kotlin) |
| --- | --- |
| `Hex`, `Unit`, `Province`, `Obj`, `GameRules` | `Hex`, `GameUnit`, `Province`, `Obj`, `Rules` |
| `FieldManager` + `GameController` + `RulesetGeneric` | `Game` (+ `Field` para a geometria) |
| `MapGenerator` + `MapGeneratorGeneric` | `MapGeneratorGeneric` |
| `MoveZoneDetection` | `MoveZoneDetection` |
| `SelectionManager` | `PlayerController` |
| `SnapshotManager` | `Snapshot` |
| `ai/*GenericRules`, `AiEasy` | `ai/AiLevels.kt` |

Arquivos sem equivalente no original: `Fog.kt` (névoa), `SaveGame.kt` (salvamento em texto), `Stats.kt` (resumo dos
reinos), `MapEditor.kt` (editor), `ai/DefensePlanner.kt` (defesa da IA com as peças novas).

## Comandos

```bash
./gradlew :core:jvmTest                 # testes da lógica
./gradlew jsBrowserDistribution         # web (JS)    -> build/dist/js/productionExecutable
./gradlew wasmJsBrowserDistribution     # web (Wasm)  -> build/dist/wasmJs/productionExecutable
./gradlew runJvm                        # desktop
```

Os diretórios de distribuição são estáticos: sirva com qualquer servidor HTTP
(ex.: `python3 -m http.server` dentro da pasta).

## Deploy no Cloudflare Pages

O `Makefile` compila, prepara a pasta estática (sem os source maps) e publica com o `wrangler`:

```bash
make project               # uma vez: cria o projeto "antiyoy" no Cloudflare Pages
make deploy                # testes + build JS + publica em produção
make deploy TARGET=wasm    # o mesmo com a versão WebAssembly
make preview               # publica uma prévia, com URL própria, sem mexer em produção
make serve                 # serve localmente exatamente o que seria publicado
```

Antes, autentique o `wrangler` com `npx wrangler login`, ou defina `CLOUDFLARE_API_TOKEN` (permissão
"Cloudflare Pages: Edit") e `CLOUDFLARE_ACCOUNT_ID`. O nome do projeto e o branch de produção mudam com
`PROJECT=...` e `BRANCH=...`.

## Entrada (toque e mouse)

`src/PointerInput.kt` lê os eventos brutos de toque e mouse no stage e faz hit-test, tolerância de toque, arrastar e
pinça com dois dedos. Os botões se registram nele com `onTap`; não use `onClick` do KorGE, que no toque só dispara se
o dedo se mexer antes de soltar.

- Um toque numa peça pronta já a seleciona, junto com a província dela.
- Segurar um botão de construção (ou clicar com o botão direito) abre um painel com custo, manutenção e regra da peça.
- A linha de dicas abaixo do topo explica o que fazer a seguir (e, num barco, por que ele pode ou não navegar).

## Arte

Para mudar a arte, edite os scripts em `art/` e rode `python3 art/export.py` (e `python3 art/editor_icons.py` para os
ícones do editor); os PNGs em `resources/` são regenerados. A proposta visual completa (paleta, regras de luz, antes e
depois) está no canvas de design do projeto.

## O que veio do original

- Regras "genéricas" do Antiyoy completas: renda, impostos, fazendas, torres, torre forte, árvores que se espalham,
  túmulos, falência, unidades isoladas, fusão de unidades, divisão e união de províncias.
- Gerador de mapas aleatório (4 tamanhos, 2 a 7 cores).
- IA nos 5 níveis.
- Hotseat (vários humanos no mesmo aparelho) e modo só IA.
- Desfazer jogadas dentro do turno.
- Névoa de guerra.

## Menu

| Opção | Valores |
| --- | --- |
| Mapa | Pequeno, Médio, Grande, Enorme |
| Terreno | continente ou arquipélago (novo) |
| Cores | 2 a 7 reinos |
| Humanos | 0 (só IA, para assistir) até o número de cores |
| IA | Fácil, Normal, Difícil, Especialista, Balanceador |
| Novidades | sim: peças e regras novas; não: modo clássico, só o que existe no original (a IA também não usa as novas) |
| Névoa de guerra | sim/não |
| Som | sim/não |
| Editor de mapas | abre o editor (botão roxo) |

As opções ficam salvas. A partida é salva no navegador (localStorage) a cada jogada humana; ao reabrir, o menu mostra
**Continuar** e **Novo jogo**. O formato é texto (`core/.../SaveGame.kt`): a configuração, cuja semente regenera o mapa,
mais um `Snapshot` do estado (inclusive pontes, carga e barcos no mar). Mapas desenhados no editor guardam as casas de
terra em vez da semente (`GameConfig.customMap`).

**Resumo dos reinos:** o botão de gráfico na coluna lateral abre uma tabela com cada reino, do maior para o menor:
ataque (força somada das unidades que conquistam e a mais forte), defesa média das casas e fortificações, dinheiro,
renda, manutenção e saldo por turno (`core/.../Stats.kt`).

## Névoa de guerra

Como no original, cada casa sua ilumina o que está a 1 casa; uma unidade, a 2; uma torre, a 3; o castelo, a 4; uma torre
forte, a 5 (`core/.../Fog.kt`). A névoa cobre também o mar, com o mesmo tom da terra escondida, então ilhas e costas fora
de vista não aparecem. O que fica sob a névoa não é desenhado (nem selos de defesa e ataque), e o resumo dos reinos
esconde os números dos outros. Com vários humanos, o mapa segue quem está jogando. A IA continua vendo tudo, como no
original.

## Modo arquipélago (novo)

Cada reino começa sozinho numa ilha (`MapGeneratorGeneric.generateArchipelago`), com ilhas neutras entre elas. Ilhas
vizinhas a até 4 casas são ligadas por **rasos** (água clara). Peças navais, só nesse modo:

- **Ponte** (20): vira um raso vizinho em terra sua; soldados passam a pé.
- **Porto** (15, manutenção 1): numa casa da costa; enxerga 3 casas.
- **Barco** (15, manutenção 2): atraca ao lado de um porto.
  - Com um soldado a bordo (que segue pagando a manutenção), navega até 6 casas de mar por turno e pode parar no mar
    entre os turnos. O mar ao alcance fica destacado. A província de origem paga; se ela falir, o barco afunda.
  - Ao alcançar qualquer terra, de qualquer cor, o soldado desembarca atacando, ou funda uma **colônia** numa ilha livre
    (até 10 de ouro do reino; castelo ao chegar a 2 casas com uma livre).
  - Se o soldado ficou sem vizinho da sua cor, o barco **ancora** ao lado e o sustenta (ele não morre isolado); o barco
    ancorado não se mexe mais e some quando não sobra terra da sua cor encostada nele. Senão, o barco volta ao cais de
    onde saiu (ou a outro cais livre do reino; sem nenhum, é desmontado).
  - No inverno o mar congela: barcos não navegam (os que estão no mar esperam o degelo). Barcos no mar enxergam 2 casas.
- Ilhas neutras com **tesouro** (+20 uma vez para quem tomar), **farol** (enxerga 6 casas), **ruína** (defesa 1 para o
  dono) e **pesca** (com um porto no reino, +1 por casa de costa da ilha).

Como quase tudo é costa, as palmeiras se espalham com 10% de chance por rodada (30% no continente), e uma ilha com mais
de um terço de mata para de ganhar árvores novas (túmulos ainda viram árvore). A IA, em todos os níveis, constrói
pontes, porto e barco quando a ilha acaba, embarca soldados parados, desembarca no melhor alvo ao alcance (tesouro,
castelo inimigo, ilha nova) e, sem alvo, navega em direção à terra mais próxima que valha a pena tomar.

## Editor de mapas (novo)

Inspirado no editor do original. Abre o último mapa editado (fica salvo no navegador) ou, na primeira vez, um mapa
aleatório com o tamanho, as cores e o terreno do menu. Um toque aplica a ferramenta na casa:

- **Terreno:** terra neutra, mar, raso (arquipélago), uma cor por reino e borracha.
- **Construções:** árvore, castelo (um por reino), torre, torre forte, fazenda, muro, túmulo e porto.
- **Unidades:** todas as do jogo, inclusive o barco no arquipélago.
- **Especiais** (arquipélago): tesouro, farol, ruína e pesca.

Tem desfazer. O menu do editor joga o mapa, gera um novo aleatório, limpa tudo ou volta ao menu. "Jogar este mapa"
exige um reino de 2+ casas por cor (e mostra quais cores faltam); ao começar, cada reino ganha castelo (se não tiver) e
10 de ouro, e casas soltas viram neutras. Humanos, IA e névoa vêm do menu. O núcleo fica em `core/.../MapEditor.kt`.

## Regras novas

Ligadas junto com as peças novas pela opção **Novidades**; o modo clássico desliga tudo.

| Regra | Como funciona |
| --- | --- |
| Saque da capital | Quem toma o castelo inimigo leva metade do dinheiro daquela província. Aparece um "Saque! +N" dourado sobre a casa. |
| Inverno | A cada 8 rodadas, as 2 últimas são inverno: fazendas rendem +2 em vez de +4, as árvores não se espalham e o mar congela. O mapa fica esbranquiçado e um floco de neve aparece no topo; um turno antes, o aviso "O inverno chega no próximo turno". |
| Império | Um reino com mais de 40% da terra vira império: as casas além dos 40% rendem metade (a perda se divide entre as províncias dele, e a linha de dicas avisa) e as IAs rivais passam a preferir atacá-lo. |

## Peças novas

| Peça | Custo | Manutenção | Regra |
| --- | --- | --- | --- |
| Muralha | 8 | 0 | Defesa 2 só no próprio hexágono; não protege os vizinhos. |
| Arqueiro | 15 | 1 | Força 1. Não conquista nem se funde. Soma +1 à defesa do próprio hexágono e dos vizinhos da mesma cor (não acumula). |
| Batedor | 15 | 2 | Força 1. Anda até 7 casas e toma só terra neutra (não ataca reinos); não se funde. |
| Mercenário | 25 | 0 | Força 3. Conquista, não se funde e vai embora no início do 4º turno do dono (fica 3 turnos; o contador aparece no boneco). Sai sem deixar túmulo. |
| Monge | 15 | 2 | Força 0 (qualquer inimigo toma a casa dele). Não conquista nem se funde. Uma vez por turno converte uma unidade inimiga vizinha de força 1: a unidade e a casa dela passam para o seu lado (a convertida só se mexe no turno seguinte). Gasta a jogada do monge. |
| Catapulta | 30 | 6 | Força 0, anda 2 casas. Um turno sim, outro não (o relógio mostra a recarga), em vez de andar, destrói uma unidade (vira túmulo), torre, torre forte ou muralha inimiga a 2 a 4 casas. Não acerta as casas vizinhas, então quem chega perto a toma sem risco. |
| Escudeiro | 15 | 2 | Força 1, nunca ataca. A casa dele e as vizinhas da mesma cor ficam protegidas de tiros de catapulta; dois escudeiros não ampliam a área. |

As peças navais (ponte, porto, barco) estão no [modo arquipélago](#modo-arquipélago-novo).

## Balanceamento

Medido em partidas só entre IAs (24 partidas, 4 reinos, mapa médio, níveis Difícil e Especialista, peças novas
ligadas), comparando antes e depois de cada ajuste:

| Ajuste | Antes | Depois |
| --- | --- | --- |
| Batedor só toma terra neutra | 18,2 conquistas por 100 de ouro (o camponês faz 7 a 8) | 8,2 |
| Catapulta atira um turno sim, outro não | 8,6 tiros na vida de cada catapulta | 4,7 |
| Arqueiro: manutenção 3 → 1 | a torre dava a mesma proteção por 1 | — |
| Império | o líder fechava o jogo 47 rodadas depois de chegar a 40% da terra | 63 rodadas |
| Árvores no arquipélago (palmeira 10%, teto por ilha) | 48% das ilhas neutras com mata após 40 rodadas | 17% |

O império deixa o crescimento mais lento, mas não vira partidas: quem chega a 50% da terra ainda vence em cerca de 80%
das vezes.

## IA com as peças novas

A IA usa muralha e arqueiro na defesa (`core/.../ai/DefensePlanner.kt`): calcula a ameaça de cada hexágono (a maior
unidade inimiga a até 2 casas), constrói muralhas onde camponês ou lanceiro passariam e contrata arqueiros onde eles
bloqueiam ataques em vários hexágonos ao mesmo tempo. Fácil não usa; Normal só usa muralha; Difícil, Especialista e
Balanceador usam as duas.

A IA compra as outras peças novas quando a situação pede (`tryToHireSpecialists` e `tryToHireScout`):

| Peça | Quando a IA compra | Níveis |
| --- | --- | --- |
| Batedor | Há 4 ou mais casas neutras livres na fronteira; um por província; antes das torres e fazendas | Normal+ |
| Mercenário | Direto sobre um alvo de defesa 2 (que um lanceiro não toma) ou sobre um castelo com 20+ moedas para saquear | Normal+ |
| Catapulta | Província com 10+ casas, renda de sobra e alvos valiosos ao alcance (torres, unidades fortes), num lugar sem inimigo vizinho; atira no mesmo turno | Difícil+ |
| Escudeiro | Uma catapulta inimiga tem torres ou unidades fortes da província ao alcance; vai para onde cobre mais delas | Difícil+ |
| Monge | Converte na hora um soldado inimigo a partir de uma casa com defesa 2 ou mais, com dinheiro de sobra | Difícil+ |

Contra a IA original (3 reinos, 120 partidas por nível, a IA nova revezando de posição; empate seria 33%), taxa de
vitórias, medida antes dos ajustes de balanceamento acima:

| Nível | Só muralha e arqueiro | Com todas as peças novas |
| --- | --- | --- |
| Normal | 40,5% | 61,9% |
| Difícil | 46,6% | 60,0% |
| Especialista | 37,5% | 45,8% |
| Balanceador | 36,6% | 41,6% |

Quase todo o ganho vem do mercenário. O monge ficou neutro (sem ele: Difícil 61,6%, Balanceador 40,0%, dentro do
ruído). Ver `AiDefenseTest`.

## Ainda não portado

Regras Slay, diplomacia, campanha, compartilhar fases de usuário (o editor existe, mas guarda só um mapa), replays,
tutorial, vários saves (hoje só a partida em andamento é salva), idiomas (a interface está em pt-BR), nomes de cidades.
Android e iOS: basta habilitar `targetAndroid()`/`targetIos()` em `build.gradle.kts` numa máquina com os SDKs.

O jogo original não permite uso comercial; este port herda a mesma restrição.
