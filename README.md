# Transmutação Universal

Mod 1.3.0 para **Minecraft Java 1.19.2**, **Forge 43.5.0** e **Java 17**.

## Instalação e uso

Coloque `tmu-1.3.0.jar` em `mods/` no cliente e no servidor Forge. O ProjectE é opcional e não é consultado em tempo de execução.

Monte o TMU com quatro blocos de obsidiana, duas barras de ouro, dois pós de redstone e um fragmento de ametista na seguinte configuração.

```text
ouro       ametista    ouro
redstone   obsidiana   redstone
obsidiana  obsidiana   obsidiana
```

Clique com o botão direito no bloco. Insira uma pilha no slot esquerdo ou use Shift + clique no inventário ou na hotbar para descobrir o item e creditar seu valor. Clique no cartão central para abrir o catálogo. Clique no item desejado e confirme em **Selecionar**. Use **Voltar** para manter a escolha anterior. Clique com o botão direito no catálogo para favoritar ou desfavoritar um item. Cada TMU guarda seus favoritos, que aparecem primeiro em qualquer ordenação. Na tela principal, escolha 1, 5, 10, 25, 50 ou **Tudo**. A barra dourada completa um ciclo a cada 1.000 TMU e o número mostra seu saldo total. A produção preenche primeiro as pilhas compatíveis nas cinco saídas. O saldo, o catálogo, a seleção confirmada e as saídas seguem no item do bloco ao quebrá-lo. Funis não movem itens diretamente para dentro ou para fora do TMU.

A Fragmentita custa 50 TMU e aparece na aba criativa Transmutação Universal. Ela é um colecionável sem efeitos ou receita própria.

## Economia provisória

- A [tabela local](src/main/resources/tmu/emc.json) usa as referências vanilla de `defaults.json` e `metals.json` do [ProjectE para 1.19.x](https://github.com/sinkillerj/ProjectE/tree/97d51a5a675d46c2106682de21c3a364d14e6a6c/src/datagen/generated/data/projecte/pe_custom_conversions), sob a [licença MIT](src/main/resources/tmu/PROJECTE-LICENSE.txt).
- Para os demais itens vanilla, o servidor pode derivar preços de receitas comuns de bancada, forno ou cortador de pedra com ingredientes precificados e sem recipientes retornáveis. O valor é dividido pelo rendimento antes do arredondamento. Valores a partir de 10 usam o múltiplo de cinco mais próximo, com empate para cima. Valores menores que 10 são exatos quando representáveis em quartos de TMU e ficam indisponíveis caso contrário. A varredura em `run-gametest/economia-tmu.tsv` testa o depósito de cada item com preço.

- O preço unitário aparece no tooltip. Para ferramentas com desgaste, o retorno é proporcional à durabilidade restante e arredondado para baixo ao quarto de TMU. Itens com encantamentos, dados personalizados ou capacidades Forge serializadas permanecem na pilha. Baldes cheios são recusados para preservar seu conteúdo.
- O Bloco de Grama usa a conversão do ProjectE de duas Terras. O Ferro Bruto usa a equivalência de sua receita vanilla de fundição, uma unidade para uma barra, sem o custo do combustível.
- Itens produzidos custam 100% e devolvem 75%. A marca acompanha as pilhas. Para evitar que o item perca a marca, a regra conservadora bloqueia colocação, uso pelo botão direito, receitas, combustíveis de fornalha, poções, alterações em estações vanilla, trocas com aldeões e escambo com piglins. Dispensadores ejetam pilhas marcadas como itens. A proteção foi desenvolvida para o Minecraft/Forge especificado. Máquinas de outros mods que manipulem NBT ou contornem os mecanismos vanilla precisam de integração específica.

## Preços personalizados

Um datapack pode substituir valores individuais em `data/tmu/prices.json` com um objeto JSON como `{"minecraft:iron_ingot": 300, "minecraft:diamond": 0}`. Os valores passam pelo arredondamento normal. Zero desabilita o item e Fragmentita continua valendo 50 TMU. Use `/reload` para atualizar o servidor e os tooltips dos jogadores conectados.

## Desenvolvimento

Use o checkout existente e execute com Java 17.

```sh
./gradlew build
./gradlew runGameTestServer
./gradlew runClient
```

O JAR reobfuscado fica em `build/libs/tmu-1.3.0.jar`. O workflow do GitHub Actions compila, roda os GameTests e publica o JAR como artefato do commit.
