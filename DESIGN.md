---
name: ERP Danilo Carreira Advogados
description: Sistema visual "Capa de autos" para o ERP, o portal do cliente e o painel editorial.
colors:
  ink-950: "#14130f"
  ink-900: "#1c1a15"
  ink-800: "#2a2720"
  ink-700: "#3a362c"
  ink-text: "#e9e4d8"
  ink-muted: "#a7a092"
  gilt: "#d6b96f"
  paper: "#f1f2ef"
  surface: "#ffffff"
  sunken: "#f7f7f5"
  rule: "#e1e3de"
  rule-strong: "#cbcec8"
  field: "#858c93"
  text: "#191b1d"
  text-2: "#4c535a"
  text-3: "#626970"
  stamp: "#2f3f96"
  stamp-tint: "#eceffa"
  tarja-red: "#b1271f"
  tarja-red-tint: "#fbeae8"
  tarja-red-text: "#8f1d16"
  tarja-amber: "#d99a00"
  tarja-amber-tint: "#fcf2d6"
  tarja-amber-text: "#6a4800"
  tarja-green: "#1e7a4c"
  tarja-green-tint: "#e4f2ea"
  tarja-green-text: "#145a37"
  tarja-blue: "#2458a6"
  tarja-blue-tint: "#e7eef9"
  tarja-blue-text: "#1c4682"
typography:
  headline:
    fontFamily: "Archivo, system-ui, sans-serif"
    fontSize: "1.4375rem"
    fontWeight: 600
    lineHeight: 1.2
    letterSpacing: "-0.018em"
  title:
    fontFamily: "Archivo, system-ui, sans-serif"
    fontSize: "1rem"
    fontWeight: 600
    lineHeight: 1.3
  body:
    fontFamily: "Archivo, system-ui, sans-serif"
    fontSize: "0.875rem"
    fontWeight: 400
    lineHeight: 1.5
  label:
    fontFamily: "Archivo Narrow, Archivo, sans-serif"
    fontSize: "0.75rem"
    fontWeight: 600
    lineHeight: 1.3
    letterSpacing: "0.05em"
  figure:
    fontFamily: "Archivo, system-ui, sans-serif"
    fontSize: "1.4375rem"
    fontWeight: 600
    lineHeight: 1.15
    letterSpacing: "-0.02em"
    fontFeature: "tnum"
rounded:
  tarja: "2px"
  sm: "3px"
  md: "5px"
  lg: "8px"
spacing:
  s1: "4px"
  s2: "8px"
  s3: "12px"
  s4: "16px"
  s5: "20px"
  s6: "24px"
  s8: "32px"
  s10: "40px"
components:
  button-primary:
    backgroundColor: "{colors.ink-900}"
    textColor: "{colors.surface}"
    rounded: "{rounded.md}"
    height: "38px"
    padding: "0 15px"
  button-primary-hover:
    backgroundColor: "{colors.ink-700}"
  button-secondary:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.text}"
    rounded: "{rounded.md}"
    height: "38px"
  button-danger:
    backgroundColor: "{colors.tarja-red}"
    textColor: "{colors.surface}"
    rounded: "{rounded.md}"
  tarja-overdue:
    backgroundColor: "{colors.tarja-red-tint}"
    textColor: "{colors.tarja-red-text}"
    typography: "{typography.label}"
    rounded: "{rounded.tarja}"
  panel:
    backgroundColor: "{colors.surface}"
    rounded: "{rounded.lg}"
  sidebar:
    backgroundColor: "{colors.ink-950}"
    textColor: "{colors.ink-text}"
    width: "240px"
  input:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.text}"
    rounded: "{rounded.md}"
    height: "38px"
---

# Design System: ERP Danilo Carreira Advogados

## Overview

**Creative North Star: "Capa de autos"**

O ERP é a capa do processo físico levada para a tela. Na capa dos autos, a etiqueta de autuação diz o que é aquele processo (número, classe, partes, juízo) e as tarjas coladas dizem com que urgência ele precisa ser tratado. Todo registro do sistema segue a mesma lógica: uma etiqueta com campos rotulados e tarjas de cor fixa para a situação. A moldura (barra lateral, topo do celular, avisos) é o nanquim do logo do escritório, com o monograma dourado; o trabalho acontece em folhas brancas sobre papel-ofício frio.

É uma superfície de operação, usada horas por dia por advogados, secretaria e financeiro. A ambição está na precisão: tabelas densas com filetes finos, numerais tabulares, ações na própria linha, nada de banner de boas-vindas, cartões decorativos ou sombras de enfeite. Rejeitados explicitamente: o SaaS cinza genérico de cartões arredondados, o "creme com serifa" e o preto com dourado aplicado em tudo.

**Key Characteristics:**
- Moldura em nanquim, folhas brancas, filetes de 1px; sombra só no que flutua (diálogos, menus, paleta, avisos).
- Tarjas: uma cor fixa por situação em todo o sistema (vermelho vencido, âmbar hoje/atenção, verde concluído/quitado, azul audiência/informativo, cinza neutro).
- Etiqueta de autuação como cabeçalho de registros e como faixa de indicadores.
- Uma família tipográfica (Archivo) e sua versão estreita só para legendas.
- Azul-carimbo para foco, links e seleção, nunca para decorar.

## Colors

Paleta contida: neutros frios, nanquim da marca na moldura, uma tinta de carimbo para interação e quatro cores de tarja com papel semântico.

### Primary
- **Nanquim** (#1c1a15, moldura em #14130f): botão principal, barra lateral, topo do celular, avisos flutuantes.
- **Dourado do monograma** (#d6b96f): só sobre nanquim (ícone ativo, monograma, ação do aviso). Nunca sobre fundo claro.

### Secondary
- **Tinta de carimbo** (#2f3f96, fundo #eceffa): contorno de foco, links, item selecionado na paleta, barra de atividade no topo.

### Tertiary (tarjas)
- **Tarja vermelha** (#b1271f / fundo #fbeae8 / texto #8f1d16): vencido, falha, ação destrutiva, contagem de intimações.
- **Tarja âmbar** (#d99a00 / #fcf2d6 / #6a4800): vence hoje, prazo, atenção, parcial, rascunho.
- **Tarja verde** (#1e7a4c / #e4f2ea / #145a37): concluído, quitado, ativo, visível no portal.
- **Tarja azul** (#2458a6 / #e7eef9 / #1c4682): audiência, suspenso, informativo.

### Neutral
- **Papel-ofício** (#f1f2ef): fundo da aplicação.
- **Folha** (#ffffff) e **Folha rebaixada** (#f7f7f5): painéis; cabeçalho de tabela, dias fora do mês, campos somente leitura.
- **Filete** (#e1e3de) e **Filete forte** (#cbcec8): divisões; **Borda de campo** (#858c93, ≥3:1 sobre branco).
- **Texto** (#191b1d), **Texto 2** (#4c535a), **Texto 3** (#626970, 5,6:1): conteúdo, rótulos, metadados.

### Named Rules
**A Regra da Tarja.** Cada situação tem uma cor e só uma, em tabelas, calendário, ficha e cabeçalhos. Cor de tarja nunca é decoração.
**A Regra da Moldura.** Nanquim emoldura; o conteúdo nunca fica sobre nanquim, exceto avisos e o painel de entrada.

## Typography

**Fonte:** Archivo (variável, 100–900), servida em `static/fonts`, com fallback `system-ui`. **Legendas:** Archivo Narrow 600, caixa alta, entrelinha 0,05em: legenda de etiqueta, cabeçalho de tabela, grupo da barra lateral, tarja.

### Hierarchy
- **Headline** (600, 23px, 1,2, -0,018em): título da tela (`h1`). No celular, 19px.
- **Title** (600, 16px, 1,3): título de painel e de diálogo.
- **Body** (400, 14px, 1,5): texto, células e campos.
- **Meta** (400, 13px): datas relativas, descrições secundárias.
- **Label** (Archivo Narrow 600, 12px, caixa alta, 0,05em): legendas e cabeçalhos.
- **Figure** (600, 23px, tabular): valores da faixa-etiqueta.

Escala 1,2 fixa em rem (12 · 13 · 14 · 16 · 19 · 23 · 28). Números sempre tabulares; colunas de valor alinhadas à direita (`'Valor:num'` em `table()`).

## Layout

Barra lateral fixa de 240px (216px entre 761 e 1100px) com grupos Trabalho, Pessoas, Financeiro, Escritório. Topo de 56px, translúcido sobre o papel, com a busca (Ctrl+K) e a central de avisos. Conteúdo com largura máxima de 92rem e respiro lateral `clamp(1rem, 3vw, 2rem)`; intervalo de 20px entre blocos.

Telas de registro e a Visão geral usam duas colunas (conteúdo + lateral de 18–24rem) que viram uma coluna abaixo de 1180px. Abaixo de 760px: topo em nanquim, menu inferior fixo com quatro módulos + Mais, tabelas viram fichas com rótulo por campo, diálogos sobem como folha inferior.

Ritmo de 4px: 4 · 8 · 12 · 16 · 20 · 24 · 32 · 40.

## Elevation & Depth

Plano por padrão: profundidade por tom (papel → folha → folha rebaixada) e filetes. Sombra só no que flutua sobre o trabalho.

**Shadow Vocabulary**
- `0 18px 48px -12px rgb(20 19 15 / .28), 0 2px 6px rgb(20 19 15 / .08)`: diálogos, paleta de comandos, menus suspensos, aviso flutuante.

## Shapes

Cantos retos ou quase: tarja 2px, controles 5px, painéis 8px, diálogos 8px (só cantos superiores na folha do celular). Avatar é o único círculo. Bordas de 1px; nada de barra colorida de um lado só em caixa arredondada.

## Components

**Botões.** Primário em nanquim (38px; 44px em tela de toque), secundário branco com filete forte, perigo em vermelho de tarja. Pequeno (30px) só dentro de tabelas e painéis; no cabeçalho da tela todos têm a mesma altura. Estados: hover escurece/realça a borda, `:active` desce 0,5px, `disabled` 55% com cursor de progresso.

**Tarja (`.tag`).** Retângulo de 2px de raio, fundo claro da cor, quadradinho sólido à esquerda, Archivo Narrow 12px. Variantes `good`, `bad`, `warn`, `info` e neutra.

**Tarjas da capa (`.tarjas`).** Faixas sólidas horizontais acima da etiqueta de autuação, uma por situação de prioridade do registro (compromisso vencido, vence hoje, suspenso, encerrado). Aparecem só quando há o que sinalizar.

**Etiqueta de autuação (`.autuacao`).** Grade de campos com legenda estreita em caixa alta e valor; o número CNJ ocupa duas colunas em 16px tabular. Cabeçalho da ficha do processo.

**Faixa-etiqueta (`.ledger`).** Mesma anatomia da etiqueta, para indicadores. Célula com destino é botão e leva ao módulo.

**Painel.** Folha branca, filete, raio 8px, cabeçalho de 52px com título, contagem opcional e ações à direita.

**Tabela.** Cabeçalho fixo em legenda estreita sobre folha rebaixada, linhas de 1px, hover discreto, coluna de ações compacta à direita; mais de uma ação vai para o menu "…" (`rowActions`).

**Campos.** 38px, borda #858c93, foco com borda azul-carimbo e halo de 3px; `select` com seta própria; erro em texto vermelho de tarja abaixo do formulário.

**Diálogo.** Cabeçalho e rodapé de ações fixos; formulários com mais de 7 campos abrem largos em duas colunas. No celular, folha inferior.

**Paleta de comandos (Ctrl+K ou "/").** Busca no ERP (clientes, processos, documentos, agenda, contratos), atalhos para módulos e ações de criação, navegável por setas.

**Lista do dia (`.day-list`).** Compromissos agrupados em Vencidos, Hoje, Amanhã e dias seguintes, com hora, tarja do tipo, processo e Concluir na linha.

**Barra de atividade.** Linha de 2px em azul-carimbo no topo enquanto há requisição em andamento.

## Do's and Don'ts

### Do:
- **Do** usar as quatro cores de tarja só para situação, sempre com o mesmo significado.
- **Do** alinhar valores à direita com numerais tabulares e marcar a coluna com `:num`.
- **Do** colocar a ação principal da tela como único botão em nanquim no cabeçalho.
- **Do** mostrar data relativa ("hoje", "há 3 dias") ao lado de vencimentos em aberto.
- **Do** escrever estados vazios que digam o próximo passo.

### Don't:
- **Don't** usar dourado sobre fundo claro nem como cor de botão em telas de trabalho.
- **Don't** usar sombras em painéis, gradientes, vidro decorativo ou cantos acima de 8px.
- **Don't** criar banners de boas-vindas, cartões de ícone+título em grade ou rótulos acima de títulos.
- **Don't** usar caracteres (×, ›, emoji) no lugar de ícones; usar os SVGs de traço 1,65 do `iconPaths`.
- **Don't** empilhar mais de uma ação visível por linha de tabela além da principal; o resto vai no menu "…".


## Atualização (dez/2026): paleta viva

- Cor de ação `--accent #2f54eb` (azul-carimbo vivo, 5,5:1 com branco): botão principal, item ativo do menu, foco, links, dia de hoje. `--stamp` aponta para ela.
- Status mais saturados: vermelho `#e02d1f`, âmbar `#f5a000`, verde `#12a05a`, azul `#2f54eb`, violeta `#7a4cf0` (processos, horas). Textos de status escuros mantêm 4,5:1 sobre as tintas.
- Papel frio `#f3f5f9`, réguas `#e3e7ee`, raios 4/7/12px, sombra leve `--shadow-card` em painéis e faixas.
- Indicadores (`.ledger-cell`) ganham barra lateral e ícone na cor do assunto e seta "›" quando abrem uma tela.
- Tarjas (`.tag`) passam a pílula com ponto redondo.
- Entrada: painel nanquim com frase de valor, três benefícios com ícone, focos de luz azul/dourado; formulário com mostrar senha e aviso de Caps Lock.
- Visão geral: saudação pelo nome e resumo em frase ("Você tem N vencidos, N para hoje e N intimações para analisar").
