---
version: 1
slug: "src-main-resources-static-app-css"
primary_target: "src/main/resources/static/app.css"
related_targets: ["src/main/resources/static/app.js"]
---

# ERP — superfície de trabalho (Operate)

Escopo: ERP interno, portal do cliente e painel editorial (mesmo app.js/app.css). Modo: operate. Público e tarefas: ver PRODUCT.md.

## Direction contract

- **THESIS:** O ERP é a capa do processo físico levada para a tela: cada registro tem etiqueta de autuação e tarjas de situação. Recusa o SaaS cinza com cards arredondados e banner escuro de boas-vindas.
- **OWN-WORLD:** Barra lateral em nanquim (preto do logo) com monograma dourado; fundo papel-ofício frio; painéis brancos com filetes finos, raio 4–6px, sem sombra; tarjas de cor fixa (vermelha vencido, âmbar hoje/atenção, verde concluído, azul audiência, cinza neutro); azul-carimbo para foco, links e seleção; Archivo para tudo, Archivo Narrow em legendas de etiqueta e cabeçalhos de tabela; numerais tabulares.
- **STORY:** A pessoa abre, vê o que vence hoje e o que venceu, age em um clique (concluir, dar baixa, analisar) e encontra qualquer processo ou cliente pela paleta Ctrl+K.
- **FIRST VIEWPORT:** Barra lateral agrupada (Trabalho, Pessoas, Financeiro, Escritório) com contagem de intimações; topo com busca Ctrl+K; Visão geral com título e data por extenso, faixa-etiqueta de indicadores clicáveis, compromissos agrupados por dia (Vencidos, Hoje, Amanhã…) com ação Concluir na linha.
- **FORM:** Capa de autos (escolha do usuário entre 3 cartões; kind pick). seed:0bd14fdfd78bc2a8
- **FINISH:** "unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance"
