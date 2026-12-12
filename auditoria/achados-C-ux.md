# Frente C — Layout, UX e acessibilidade

Ambiente: http://localhost:14201 (auditoria), 12/12/2026. Ferramenta: Playwright (Python, venv fora do repositório) + axe-core 4.10.2 injetado via CDN.
Scripts e dados brutos: `auditoria/evidencias/ux/setup.py` (cria usuários de teste), `captura.py` (telas, modais, estados, teclado, axe), `relatorio-ADMIN-JURIDICO-FINANCEIRO-EDITOR-CLIENTE.json` (medidas de scrollWidth, resultados do axe, sequência de Tab). Credenciais de teste geradas em `auditoria/evidencias/ux/usuarios.json` (só valores de teste deste ambiente).
Screenshots: 318 arquivos em `auditoria/screenshots/` no padrão `<perfil>-<tela>-<largura>.png` e `<perfil>-<tela>-modal-<ação>-<largura>.png` (modais em 1366 e 390). Páginas com mais de 6000 px de altura foram recortadas em 6000 px (o tamanho real está no JSON).
Durante a exploração de modais, toda requisição POST/PUT/DELETE foi abortada via `page.route` para não alterar dados.

Observação: o banco de auditoria tem volume alto (≈2.000 processos, 20.000 compromissos, 12.000 parcelas) criado por outras frentes; vários achados de “lista sem paginação” ficaram evidentes por isso, mas o problema existe no código independentemente do volume.

## Resumo por severidade
- Crítica: 1 (C-01)
- Alta: 4 (C-02 a C-05)
- Média: 8 (C-06 a C-13)
- Baixa: 7 (C-14 a C-20)

---

### C-01 — “Concluir” prazo com um clique, sem confirmação e sem como desfazer
- Severidade: **Crítica** | Status: **Confirmado (código)**
- Evidência: `src/main/resources/static/app.js:476` (botão “Concluir” em cada linha da tabela de compromissos, inclusive na Visão geral) e `app.js:1343-1348` (ação `complete` faz `PUT /api/tasks/{id}/complete` direto, sem diálogo). Não há endpoint nem botão de reabrir: `grep` por `completed_at=null` em `src/main/java` só encontra `Intake.java:207` (atendimentos), nada para `tasks`. `Mail.java:139` filtra `completed_at is null`, ou seja, o prazo concluído por engano deixa de gerar lembrete. Screenshots: `admin-home-1366.png`, `admin-home-390.png` (botão “Concluir” ao lado de cada prazo, encostado no nome do compromisso no celular), `admin-agenda-modal-task-open-1366.png`.
- Reproduzir: Visão geral → clicar “Concluir” em qualquer prazo da lista. O item some de “Próximos compromissos” imediatamente; não há “Desfazer” no aviso nem opção de reabrir.
- Impacto: um toque acidental (no celular o botão fica logo abaixo da linha que se rola) esconde o prazo da agenda, da Visão geral e dos lembretes por e-mail. Prazo perdido.
- Correção: diálogo de confirmação citando título e data do prazo; aviso com “Desfazer” por alguns segundos; endpoint/botão “Reabrir compromisso”; registrar no histórico quem concluiu.
- Esforço: P

### C-02 — Listas sem paginação, filtro ou busca local (Processos, Financeiro, Intimações, Clientes, Contratos, Agenda)
- Severidade: **Alta** | Status: **Confirmado**
- Evidência: medição no JSON — linhas `<tr>` renderizadas em 1366 px: Processos 2.011, Clientes 1.010, Contratos 1.008, Financeiro 12.020, Intimações 314. Código: `app.js:539-545` (Processos renderiza `state.work.cases` inteiro), `app.js:546-551` (agenda). Screenshots `admin-cases-1366.png`, `admin-cases-390.png`, `admin-finance-1366.png`, `admin-notices-1366.png` (todos recortados em 6000 px). O próprio Chromium registrou “tile memory limits exceeded” ao capturar essas telas.
- Impacto: achar um processo ou uma parcela específica exige rolar milhares de linhas ou abrir “Buscar no ERP”; parcelas quitadas ficam misturadas às vencidas; intimação a analisar fica perdida no meio da lista. Lentidão perceptível no celular.
- Correção: paginação ou rolagem virtual; filtros por situação (padrão: “em aberto”/“vencidas”), responsável e período; campo de filtro no topo de cada lista.
- Esforço: M

### C-03 — Calendário da agenda sem limite por dia: prazos vencidos se perdem entre concluídos
- Severidade: **Alta** | Status: **Confirmado**
- Evidência: `admin-agenda-1366.png` (cada dia mostra dezenas de itens em sequência, concluídos riscados em verde misturados a atrasados em vermelho; a primeira semana sozinha ocupa ~2.800 px). Não há filtro “ocultar concluídos” nem “+N mais”.
- Impacto: na visão padrão (calendário), o advogado não consegue ver de relance o que está pendente no dia. Risco de prazo não visto.
- Correção: no calendário, mostrar só pendentes por padrão (concluídos opcionais), limitar a 3–4 itens por dia com “+N”, ordenar prazos fatais primeiro.
- Esforço: M

### C-04 — Exclusões sem confirmação: feriado/suspensão e parte do processo
- Severidade: **Alta** | Status: **Confirmado (código)**
- Evidência: `app.js:1231-1235` (`holiday-remove` chama `DELETE /api/feriados/{dia}` direto) e `app.js:1297-1300` (`party-remove` chama `DELETE /api/parties/{id}` direto). Botão “Remover” visível em `admin-case-1366.png` (seção Partes). Em contraste, horas, modelos e cobrança pedem confirmação (`app.js:1141`, `1146`, `1273`, `1508`).
- Impacto: remover um feriado/suspensão por engano altera a contagem de prazos em dias úteis (prazo calculado para antes do correto). Remover parte apaga dados do processo sem aviso.
- Correção: usar o mesmo `formDialog` de confirmação das outras exclusões; para feriado, avisar que prazos já calculados não são recalculados (ou recalcular).
- Esforço: P

### C-05 — Erro de carregamento mostra “Failed to fetch” em inglês e tela vazia
- Severidade: **Alta** | Status: **Confirmado**
- Evidência: `admin-estado-erro-api-work-1366.png` (requisição `/api/work` abortada com `page.route`): a tela inteira vira “Failed to fetch Voltar à entrada”. Código `app.js:161-163` exibe `error.message` cru.
- Impacto: qualquer oscilação de rede/servidor derruba toda a interface sem explicação nem botão “Tentar novamente”; o usuário não sabe se perdeu dados.
- Correção: mensagem em português (“Não foi possível conectar ao servidor. Verifique a internet e tente de novo.”), botão “Tentar novamente” e manter o layout/menu.
- Esforço: P

### C-06 — Valores dos indicadores se sobrepõem e geram rolagem horizontal (1366 px)
- Severidade: Média | Status: Confirmado
- Evidência: `admin-home-1366.png` — “R$ 8.006.700,00” e “R$ 4.001.300,00” se sobrepõem; `document.scrollWidth` = 1371 > 1366. Em 390 px o valor quebra no meio (“8.006.700,0 / 0”) — `admin-home-390.png`. Em `admin-finance-1366.png` os valores encostam na borda.
- Correção: `font-size: clamp(...)`, `overflow-wrap:anywhere` desativado para números, `min-width:0` e quebra de grade quando não couber.
- Esforço: P

### C-07 — Página do processo com rolagem horizontal no celular
- Severidade: Média | Status: Confirmado
- Evidência: `admin-case-390.png` — scrollWidth 420 > 390 (medido). Título longo/sem espaços não quebra.
- Correção: `overflow-wrap:anywhere` em `h1` e `.meta` da ficha; testar com CNJ e títulos longos.
- Esforço: P

### C-08 — Seleção de processo/cliente em `<select>` com milhares de opções
- Severidade: Média | Status: Confirmado
- Evidência: `admin-agenda-modal-task-1366.png` / `-390.png` (Novo compromisso: “Processo” é um select nativo com todos os processos); igual em `admin-hours-modal-hours-new-*.png`, `admin-hours-modal-timer-start-*.png`. Código `app.js:1123-1124` (`caseOptions()`, `clientOptions()`).
- Impacto: registrar prazo fora da tela do processo exige rolar uma lista de ~2.000 itens. Tarefa mais frequente do escritório.
- Correção: campo com autocompletar (busca por nome/CNJ/cliente).
- Esforço: M

### C-09 — Botões destrutivos com o mesmo estilo do botão principal e sem “Cancelar”
- Severidade: Média | Status: Confirmado
- Evidência: `admin-hours-modal-hours-remove-1366.png` (“Remover” preto, igual a “Salvar”, sem botão Cancelar, foco inicial no “×”); idem `admin-clients-modal-revoke-1366.png`, `admin-notices-modal-monitor-toggle-1366.png`. “Estornar” aparece como botão comum numa tabela (`admin-finance-modal-invoice-1366.png`).
- Correção: variante vermelha para ações destrutivas, botão “Cancelar” explícito, texto que cite o que será afetado (valor, cliente).
- Esforço: P

### C-10 — Dar baixa em parcela exige 4 passos e lista não filtra pendentes
- Severidade: Média | Status: Confirmado
- Evidência: fluxo Financeiro → “Abrir parcela” → “Registrar baixa manual” (`app.js:1059`) → preencher → “Registrar baixa” (`app.js:1523`). Lista com quitadas misturadas (`admin-finance-1366.png`).
- Correção: ação “Dar baixa” direto na linha de parcelas em aberto, com valor do saldo pré-preenchido; filtro padrão “a receber”.
- Esforço: P

### C-11 — Perfil EDITOR sem “Minha conta” (não consegue trocar senha nem ativar 2 etapas)
- Severidade: Média | Status: Confirmado
- Evidência: `editor-editorial-1366.png` (cabeçalho só tem “Sair”).
- Correção: incluir “Minha conta” no cabeçalho do painel editorial.
- Esforço: P

### C-12 — Bordas de campos com contraste insuficiente (WCAG 1.4.11)
- Severidade: Média | Status: Confirmado (cálculo)
- Evidência: `app.css:85` borda `#c4cdd5` sobre branco ≈ 1,6:1 (mínimo 3:1); linhas `--line #dce1e4` = 1,32:1. Visível em `erp-login-390.png`.
- Correção: borda de campo ≥ `#8a96a3` (≈3:1).
- Esforço: P

### C-13 — Barra de navegação inferior (celular) cobre conteúdo e botões de ação
- Severidade: Média | Status: Confirmado
- Evidência: `admin-home-390.png`, `admin-case-390.png`, `admin-cases-390.png` — a “ilha” fixa fica sobre a linha do prazo e sobre botões “Concluir”; ao final da página não há espaço inferior suficiente em todas as telas.
- Correção: `padding-bottom` no `main` igual à altura da ilha + safe-area; evitar ações perigosas sob a ilha.
- Esforço: P

### C-14 — Contorno de foco permanente no título de cada tela
- Severidade: Baixa | Status: Confirmado
- Evidência: todas as telas (`admin-home-1366.png`, `juridico-home-1366.png`, `admin-agenda-1366.png`): caixa dourada ao redor do `h1`. Causa `app.js:1174-1176` (foco programático no `h1` com `tabindex=-1`) + `:focus-visible` em `app.css:29`. Parece erro visual.
- Correção: `h1[tabindex="-1"]:focus{outline:none}` (manter foco para leitor de tela).
- Esforço: P

### C-15 — Barra lateral escura termina na altura da janela
- Severidade: Baixa | Status: Confirmado
- Evidência: `admin-home-1366.png`, `admin-case-1366.png`, `admin-team-1366.png` — fundo da `aside` acaba em ~900 px e o resto fica cinza ao rolar.
- Correção: `position:sticky; top:0; height:100dvh` na sidebar ou `min-height` no layout.
- Esforço: P

### C-16 — Cabeçalhos de tabela vazios (coluna de ações)
- Severidade: Baixa | Status: Confirmado (axe `empty-table-header`, 18 telas)
- Evidência: JSON, chave `axe` (ex.: ADMIN-home `th:nth-child(5)`).
- Correção: `<th><span class="sr-only">Ações</span></th>`.
- Esforço: P

### C-17 — Números de dias de outro mês com contraste 2,45:1
- Severidade: Baixa | Status: Confirmado (axe `color-contrast`)
- Evidência: `.other.day .day-number` `#9aa3ab` sobre `#fafaf8` (ADMIN-agenda, JURIDICO-agenda). `admin-agenda-1366.png`.
- Correção: cor ≥ `#6b7480`.
- Esforço: P

### C-18 — Rótulos inconsistentes: “Vencido” x “Atrasado”
- Severidade: Baixa | Status: Confirmado
- Evidência: `app.js:475` (“Vencido”) e `app.js:1327` (“Atrasado”); a legenda do calendário usa “Atrasado” (`admin-agenda-1366.png`).
- Correção: um único termo (“Vencido”).
- Esforço: P

### C-19 — Jargão técnico para o usuário do escritório
- Severidade: Baixa | Status: Confirmado
- Evidência: `admin-team-390.png` (Integrações: “Conta SMTP/IMAP”, nomes de modelos “lembrete_audiencia, novidade_processo”); `admin-finance-modal-invoice-1366.png` (“configure a conta do Asaas na implantação”); no Painel editorial aparece o slug técnico sob o título (`editor-editorial-1366.png`).
- Correção: textos orientados a tarefa (“Peça ao suporte para configurar o envio de e-mails”), ocultar identificadores técnicos.
- Esforço: P

### C-20 — Foco inicial dos diálogos no botão “Fechar”
- Severidade: Baixa | Status: Confirmado
- Evidência: em todos os modais medidos, `document.activeElement` = `#close-dialog` (JSON, `modal_a11y`). Ex.: `admin-agenda-modal-task-390.png`.
- Impacto: para registrar prazo/andamento pelo teclado é preciso um Tab extra; Enter fecha o formulário.
- Correção: focar o primeiro campo do formulário (atributo `autofocus`).
- Esforço: P

---

## Pontos verificados sem problema
- `lang="pt-BR"` em `index.html:2`.
- Navegação por teclado: 30 Tabs na Visão geral percorrem menu, busca, ações e linhas na ordem lógica; foco visível com contorno de 3 px `#ad7938` (3,45:1 sobre o fundo claro, 4,87:1 sobre a barra escura) — `admin-foco-teclado-tab3-1366.png`, `admin-foco-teclado-tab9-1366.png`.
- Nenhum campo sem rótulo e nenhum botão sem nome acessível encontrado nas telas e modais (verificação própria + axe). O “×” tem `aria-label="Fechar"`.
- Textos com HTML malicioso cadastrados por outra frente aparecem escapados (`admin-case-1366.png`, `editor-editorial-1366.png`).
- Estados vazios claros e em português para JURIDICO sem processos (`juridico-home-1366.png`) e para o cliente sem dados (`cliente-portal-390.png`).
- Cores de texto principais passam AA (texto secundário `#576574` 5,46:1; botão dourado 10,3:1).
- Login ERP e portal sem problemas de layout nas 4 larguras (`erp-login-*.png`, `portal-login-*.png`).

## Não testado / limitações
- Estado “carregando”: capturado (`admin-estado-carregando-1366.png`), mas é só o texto “Carregando ambiente…”; não analisei estados de carregamento por ação (botões ficam `disabled` durante a ação, `app.js:1695`).
- Mensagens de sucesso não foram vistas em tela porque as gravações foram abortadas de propósito; só lidas no código (`notify(...)`).
- Leitor de tela real (VoiceOver/NVDA) não usado; só axe e inspeção do DOM.
- Formato de data dos campos `type=date` apareceu como mm/dd/aaaa no Chromium headless; depende do idioma do navegador, não confirmei em navegador em português.
- Console do ADMIN mostrou chamadas do navegador a `comunicaapi.pje.jus.br` bloqueadas por CORS ao abrir Intimações (JSON, chave `console`); é **Suspeita** que a busca manual do DJEN pelo navegador falhe para o usuário — repassar à frente de integrações.
- Agenda: os botões de mês (‹ Anterior / Próximo ›) não foram abertos pelo script (erro registrado em `errs`), sem impacto nos achados.
