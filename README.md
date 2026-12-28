# Transmutação Universal

Mod 1.21.11-neoforge-1.0.4 para **Minecraft Java 1.21.11**, **NeoForge 21.11.48** e **Java 21**. As versões Forge estão disponíveis para [1.19.2](https://github.com/PetrickFaria/TMU/releases/tag/v1.9.0), [1.21.11](https://github.com/PetrickFaria/TMU/releases/tag/v1.21.11-1.0.0) e [26.4.1](https://github.com/PetrickFaria/TMU/releases/tag/v26.4.1-1.1.0).

## Instalação e uso

Coloque `tmu-1.21.11-neoforge-1.0.4.jar` em `mods/` no cliente e no servidor NeoForge. O ProjectE é opcional. Quando instalado no servidor, o TMU também usa o EMC de itens registrados que ainda precisam de uma referência.

Monte o TMU com quatro blocos de obsidiana, duas barras de ouro, dois pós de redstone e um fragmento de ametista na seguinte configuração.

```text
ouro       ametista    ouro
redstone   obsidiana   redstone
obsidiana  obsidiana   obsidiana
```

Clique com o botão direito no bloco. Insira uma pilha no slot esquerdo ou use Shift + clique no inventário ou na hotbar para creditar o valor dos itens. Clique no cartão central para abrir o catálogo. Clique no item desejado e confirme em **Selecionar**. Use **Voltar** para manter a escolha anterior. Clique com o botão direito no catálogo para favoritar ou desfavoritar um item. Seus favoritos aparecem primeiro em qualquer ordenação. Saldo, seleção, descobertas, favoritos, ordenação e as cinco saídas acompanham seu jogador em qualquer terminal, inclusive entre dimensões. Na tela principal, escolha 1, 5, 10, 25, 50 ou **Tudo**. A barra dourada completa um ciclo a cada 1.000 TMU e o número mostra seu saldo total. A produção preenche primeiro as pilhas compatíveis nas cinco saídas. Funis não movem itens diretamente para dentro ou para fora do TMU.

Na engrenagem do catálogo, escolha **Descoberta por Itens** ou **Desbloqueio por TMU**. Por padrão, o catálogo abre em **Desbloqueio por TMU**, com os itens comercializáveis ainda bloqueados esmaecidos. Em **Descoberta por Itens**, apenas os itens liberados aparecem. Clicar em **Desbloquear** cobra o preço normal de uma unidade e entrega essa unidade nas saídas, com a marca de procedência. O botão exige saldo e espaço para a entrega. Depois do desbloqueio, use **Selecionar** para escolher o item para novas gerações.

Os dois modos compartilham o mesmo registro de itens liberados. Em **Desbloqueio por TMU**, depósitos creditam saldo e o item fica bloqueado até a confirmação no catálogo. Trocar de modo preserva a seleção, a ordem de descoberta e os favoritos. As preferências explícitas de modo e ordenação são salvas na conta por UUID do jogador. A ordenação padrão, **Descoberta ↑**, mostra os favoritos desbloqueados primeiro, seguidos pelos demais desbloqueados, todos do mais recente ao mais antigo dentro de cada grupo. Os itens bloqueados vêm por último, em ordem alfabética. Navegue com a roda do mouse ou use a barra de rolagem do catálogo.

A Fragmentita custa 50 TMU e aparece na aba criativa Transmutação Universal. Ela é um colecionável sem efeitos ou receita própria.

O cristal permanece amarelo vivo com qualquer saldo. Com saldo zero, fica imóvel e sem partículas. A rotação e a quantidade de partículas evoluem suavemente pelas cinco faixas de 200.000 TMU e atingem o máximo a partir de 1.000.000 TMU, com até 900° de rotação por segundo. Cada cliente calcula a animação com o saldo enviado pelo servidor e respeita sua configuração de partículas.

## Golem Arcano

Coloque manualmente uma abóbora esculpida ou uma lanterna de abóbora sobre a estrutura de ferro do golem. O servidor pode transformá-lo em Golem Arcano quando a distância tridimensional entre o centro físico da criatura e o centro do bloco TMU for de até 7 blocos. Cada transformação bem-sucedida consome **1.000.000 TMU** do jogador que colocou a abóbora. A rotação e as partículas do cristal passam a refletir o saldo restante. Golems de aldeias, de dispensadores ou sem criador registrado continuam como Golems de Ferro.

A transformação preserva o nome, a posição, a orientação e o criador. A descarga dourada é um efeito visual acompanhado de um trovão do Minecraft. O Golem Arcano tem 500 pontos de vida, usa o comportamento de proteção do Golem de Ferro e causa duas vezes o dano de cada golpe antes das reduções do alvo. Ao carregar um Golem Arcano com a vida máxima de 1.000 da versão 1.7.0, o jogo reduz a vida máxima para 500 e preserva o percentual de vida atual.

O Golem Arcano usa a camada de modelo do Golem de Ferro com suas próprias texturas douradas e runas. No cliente, o Fresh Animations pode aplicar suas animações a essa camada por meio do Entity Model Features e do Entity Texture Features. Ambos são opcionais.

## Atualização de mundos anteriores

O primeiro jogador a abrir um TMU antigo recebe o saldo, as descobertas, os favoritos e as saídas desse bloco. A seleção antiga é adotada se a conta ainda não tiver uma seleção. Blocos anteriores à 1.4.0 não identificam quem fez os depósitos. Em servidores compartilhados, deixe a primeira abertura para quem deve receber o conteúdo.

A conta e o registro de cada transferência ficam juntos no arquivo `data/tmu/tmu_players.dat` do mundo principal, indexados pelo UUID do jogador. Reabrir ou mover um bloco registrado não gera novo crédito. Se o saldo ou as cinco saídas não comportarem os dados antigos, a transferência fica pendente até haver espaço e o bloco ser reaberto.

## Economia provisória

- A [tabela de referência inicial](src/main/resources/tmu/emc.json) usa `defaults.json` e `metals.json` do [ProjectE para Minecraft 1.19.2](https://github.com/sinkillerj/ProjectE/tree/97d51a5a675d46c2106682de21c3a364d14e6a6c/src/datagen/generated/data/projecte/pe_custom_conversions). A [tabela complementar](src/main/resources/tmu/projecte-vanilla.json) registra o EMC dos itens vanilla na API do [ProjectE PE1.1.0 para Forge 1.19.2](https://www.curseforge.com/minecraft/mc-mods/projecte/files/4860858), com a [licença MIT](src/main/resources/tmu/PROJECTE-LICENSE.txt).
- A ordem de prioridade é preço administrativo, preço especial do TMU, tabela de referência e preço por receita. A referência inclui o ProjectE instalado, as tags comuns `c:` do NeoForge e a tabela complementar vanilla.
- O TMU calcula preços de receitas de qualquer namespace. Soma os custos dos ingredientes consumidos, divide pela quantidade produzida e usa a receita válida mais barata. Em cada ingrediente alternativo, usa a opção precificada mais barata e ignora as opções sem preço.
- A precisão é mantida no cálculo em cadeia. O preço final é inteiro abaixo de 10 TMU e, a partir de 10, usa o múltiplo de 5 mais próximo, com empate para cima. Quando esse arredondamento permitiria recuperar mais TMU do que custam os insumos, o TMU usa o maior preço permitido que cubra essa conversão sem lucro. Se não houver valor positivo seguro, a receita fica sem preço. Os preços de referência em quartos de TMU são preservados.
- São aceitas receitas padrão de bancada, forno, alto-forno, defumador, fogueira e cortador de pedra. Receitas de máquinas personalizadas podem fornecer um custo determinístico por meio de `io.github.petrickfaria.tmu.RecipeCostProvider`. Receitas de consumo incerto, com recipientes retornáveis, coprodutos ou saídas variáveis não são usadas.
- O arquivo `tmu-recipe-prices.tsv` no diretório do servidor lista o estado de cada receita, o preço da saída quando disponível e os itens elegíveis que ficaram sem cotação. O GameTest gera a planilha `run-neoforge/game-test/economia-tmu.tsv` para conferir preços, tooltips e depósitos.

- O tooltip mostra o preço unitário e, a partir de duas unidades, o valor total da pilha. Para ferramentas com desgaste, o retorno é proporcional à durabilidade restante e arredondado para baixo ao quarto de TMU. Itens com encantamentos, dados personalizados ou capacidades de armazenamento do NeoForge permanecem na pilha. Baldes cheios e mapas preenchidos mantêm a proteção contra perda de conteúdo. O preço-base é vinculado ao ID do item.
- O Bloco de Grama usa a conversão do ProjectE de duas Terras. O Ferro Bruto usa a equivalência de sua receita vanilla de fundição, uma unidade para uma barra, sem o custo do combustível.
- Itens produzidos custam 100% e devolvem 75% quando a pilha marcada é depositada no TMU. O retorno exato da pilha entra no saldo acumulado e o total é arredondado ao inteiro mais próximo, com empate para cima. Quatro itens de 10 TMU devolvem 30 TMU em uma pilha ou em depósitos separados. O tooltip mostra também o retorno unitário e o retorno total da pilha marcada. A conta guarda o saldo exato em dezesseis avos de TMU, inclusive ao reiniciar o mundo, e aplica o preço exato às compras. Os valores-base da planilha de auditoria continuam exatos.
- A marca de procedência persiste em cópias, ao dividir pilhas e ao salvar o inventário. Itens marcados podem ser usados nas mesmas interações e receitas dos equivalentes vanilla. Quando o jogo consome a pilha e cria outra, como ao fabricar ou recolher um bloco quebrado, a marca não é transferida ao novo item.

## Preços personalizados

Segure o item na mão principal para consultar ou ajustar o preço por unidade.

- `/tmu get` consulta o preço vigente. Qualquer jogador pode usar.
- `/tmu set <valor>` define um preço inteiro positivo e informa o valor aplicado após arredondar. Requer operador de nível 2.
- `/tmu reset` remove o preço personalizado e restaura a referência vigente, se houver. Requer operador de nível 2.

O servidor salva os ajustes por ID de registro nos dados do mundo e atualiza o catálogo e os tooltips dos jogadores conectados. Os ajustes têm prioridade sobre os valores automáticos e podem substituir os 50 TMU padrão da Fragmentita. O TMU recalcula as receitas dependentes após esses comandos e aplica mudanças de receitas e preços de datapacks quando o servidor executa `/reload`.

Um datapack ainda pode substituir referências em `data/tmu/prices.json` com um objeto como `{"minecraft:iron_ingot": 300, "minecraft:diamond": 0}`. Zero desabilita a referência do item. Use `/reload` para atualizar a tabela e conservar os ajustes administrativos.

## Levar dados da versão 1.19.2

Abra uma cópia do mundo Forge da 1.19.2 ou da 1.21.11 no NeoForge 21.11.48 para testar a atualização. O TMU mantém os IDs de registro e lê as contas e os preços personalizados em `data/tmu_players.dat` e `data/tmu_prices.dat`. O conversor do Minecraft atualiza os itens guardados nos slots de saída e a chave `tmu_generated` passa a integrar o componente `minecraft:custom_data`. Em um mundo 1.21.11, o TMU também pode importar arquivos com os mesmos nomes a partir de `data/tmu/` caso ainda não existam os dados locais. Essa importação cobre os dados do mod. O downgrade de um mundo inteiro criado no Minecraft 26.4.1 não é suportado.

## Desenvolvimento

Use o checkout existente e execute com Java 21.

```sh
./gradlew build
./gradlew runGameTestServer
./gradlew runClient
```

O JAR fica em `build/libs/tmu-1.21.11-neoforge-1.0.0.jar`. O workflow do GitHub Actions compila, roda os GameTests e publica o JAR como artefato do commit e como download direto na release da tag.
