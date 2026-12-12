# Relatório da auditoria · ERP Danilo Carreira Advogados

Data: 12/12/2026 · Commit: `2426104` · Ambiente: Docker local isolado (`erp-auditoria`, porta 14201, banco próprio com dados fictícios). A VPS e o banco local `carreira-juridico_data` não foram tocados, e nenhum código ou configuração foi alterado.

Detalhes e evidências de cada frente:
- [01-mapa.md](01-mapa.md): arquitetura, Docker, diferenças entre local e VPS, matriz de permissões, build e testes
- [achados-A-fluxos.md](achados-A-fluxos.md): fluxos e prazos
- [achados-B-seguranca.md](achados-B-seguranca.md): segurança e LGPD
- [achados-C-ux.md](achados-C-ux.md): telas, UX e acessibilidade (318 screenshots em `screenshots/`)
- [achados-D-codigo.md](achados-D-codigo.md): código, banco, desempenho e produto
- [achados-F-integracoes.md](achados-F-integracoes.md): integrações de ponta a ponta (DJEN e DataJud reais com a OAB/SP 283008; e-mail, WhatsApp, Asaas e ZapSign com servidores falsos)

---

## Resumo executivo (para quem não programa)

O sistema é bem construído na base. O login é seguro, cada advogado só vê os próprios processos, os dados dos clientes não vazam entre si, não encontramos brechas clássicas de invasão (injeção de SQL, scripts maliciosos em campos) e o cálculo de prazos pelo CPC acertou todos os casos comuns que testamos, inclusive o recesso de fim de ano e os feriados móveis.

Os problemas sérios estão em três pontos.

1. **Um prazo pode sumir da agenda sem ninguém perceber.** Basta um toque em "Concluir" (no celular, um toque acidental) para o prazo sair da agenda, do painel e dos lembretes. Não há confirmação e não há como desfazer. Também somem da tela as intimações mais antigas quando há muitas pendentes, e uma intimação que chega antes de o processo estar cadastrado nunca vira tarefa.
2. **Intimações podem ser manipuladas ou descartadas por quem não deveria.** Um usuário jurídico consegue, pela API, registrar uma intimação falsa, marcar como cancelada uma intimação real de outro advogado ou dar baixa em intimação de processo alheio.
3. **O servidor de produção (VPS) tem pouca memória para o volume que o sistema carrega.** Na simulação com os limites da VPS, o app quebrou com poucas pessoas usando ao mesmo tempo ou baixando documentos. As listas também carregam tudo de uma vez, o que deixa o sistema lento à medida que o escritório cresce.

Nas integrações, testadas depois com a OAB real do Dr. Danilo e com servidores falsos de e-mail, WhatsApp, Asaas e ZapSign, quase tudo funcionou. Quatro pontos sérios apareceram:
- **DataJud parado:** o CNJ trocou a chave pública e o sistema ainda usa a antiga. Na VPS, a atualização de andamentos provavelmente está parada.
- **Cobrança duplicada:** um clique duplo em "Gerar cobrança" cria duas cobranças no Asaas.
- **Nota fiscal errada:** um pagamento parcial dispara nota fiscal pelo valor cheio.
- **Resumo diário enganoso:** os prazos de hoje ficam escondidos no fim do e-mail, e o número de intimações pendentes aparece menor que o real.

Também faltam recursos que um escritório espera para não depender de uma única pessoa: trocar o responsável de um processo (hoje impossível), ter um substituto que veja os prazos nas férias do titular e receber alertas quando a busca de intimações falha. Lembrete importante: na VPS, a busca de intimações só acontece quando alguém da equipe abre o ERP num computador no Brasil.

**Recomendação:** corrigir primeiro os itens 1 a 6 da lista abaixo. Todos são de esforço pequeno ou médio e eliminam o risco de prazo perdido e de manipulação de intimações.

---

## Os 10 problemas mais urgentes

| # | ID | Problema | Severidade | Esforço |
|---|---|---|---|---|
| 1 | A-01 (=C-01) | "Concluir" prazo com um clique, sem confirmação e sem como reabrir | Crítica | P |
| 2 | B1 | Importação de intimações aceita conteúdo forjado; dá para cancelar intimação real de outro advogado | Crítica | M |
| 3 | D1 | Lista de intimações para em 300 e esconde as pendentes mais antigas | Crítica | P |
| 4 | A-04 | Intimação que chega antes do cadastro do processo nunca vira tarefa | Alta | P |
| 5 | A-02 / A-03 | Não dá para trocar o responsável do processo nem ter substituto; desativar o advogado "esconde" os prazos dele | Alta | M |
| 6 | B2 / B3 | Jurídico trata intimação de processo alheio; busca de conflito mostra a carteira de outros advogados | Alta | P |
| 7 | D2 | App quebra por falta de memória com os limites da VPS (uso simultâneo e downloads) | Alta | M |
| 8 | C-04 | Apagar feriado/suspensão (muda a contagem de prazos) e parte do processo sem confirmação | Alta | P |
| 9 | F4 | Resumo diário esconde os prazos de hoje e mostra "30" intimações quando há centenas | Alta | P |
| 10 | F1 + A-06 | DataJud parado (chave do CNJ trocada) e nenhuma falha de integração gera alerta | Alta | P |

Logo depois desses: F2 (cobrança duplicada no Asaas), F3 (nota fiscal pelo valor cheio com pagamento parcial), C-03/C-02/D3 (agenda e listas sem filtro).

---

## Tabela de achados

Status: **C** = Confirmado (reproduzido ou provado no código) · **S** = Suspeita. Esforço: P (horas), M (1 a 3 dias), G (mais de 3 dias).

| ID | Achado | Severidade | Área | Status | Esforço |
|---|---|---|---|---|---|
| A-01 | Concluir prazo é irreversível, um clique, sem confirmação (inclui C-01) | Crítica | Prazos | C | P |
| B1 | Importação de intimações confia em dados do navegador (forjar, cancelar, criar em processo alheio) | Crítica | Segurança/Prazos | C | M |
| D1 | `/api/intimacoes` limita a 300 e esconde as pendentes mais antigas | Crítica | Prazos | C | P |
| A-02 | Sem troca de responsável; usuário desativado "leva" os prazos; aviso de intimação não vai a ninguém | Alta | Prazos | C | M |
| A-03 | Só o dono vê os prazos; não há co-responsável nem substituto | Alta | Prazos | C | M |
| A-04 | Intimação anterior ao cadastro do processo fica órfã | Alta | Prazos | C | P |
| B2 | Jurídico trata ou descarta intimação de processo de outro advogado (rebaixado de Crítica: ver Verificação) | Alta | Segurança | C | P |
| B3 | `/api/conflitos` vaza clientes e processos de outros advogados | Alta | Sigilo | C | P |
| B4 | Resposta por WhatsApp a atendimento de qualquer cliente | Alta | Sigilo | C (código) | P |
| B5 | Atualizar pedido de assinatura de qualquer id devolve signatários e links | Alta | Sigilo | C (código) | P |
| C-02 | Listas sem paginação nem filtro | Alta | UX/Desempenho | C | M |
| C-03 | Calendário mistura concluídos e vencidos, sem limite por dia | Alta | Prazos/UX | C | M |
| C-04 | Exclusão de feriado/suspensão e de parte sem confirmação | Alta | UX/Prazos | C | P |
| C-05 | Falha de rede mostra "Failed to fetch" e tela vazia | Alta | UX | C | P |
| D2 | OutOfMemoryError com os limites da VPS | Alta | Infra | C | M |
| D3 | `/api/work` carrega tudo (9 MB, 1,1 a 1,5 s com volume) | Alta | Desempenho | C | M |
| D4 | View `invoice_balances` lenta sem índice em `receipts.invoice_id` (1065 ms → 31 ms) | Alta | Banco | C | P |
| F1 | DataJud recusa a chave pública do código (o CNJ trocou); compose não repassa `DATAJUD_API_KEY` | Alta | Integração | C (local) / S (VPS) | P |
| F2 | Clique duplo em "Gerar cobrança" cria duas cobranças no Asaas | Alta | Financeiro | C | P |
| F3 | NFS-e automática pelo valor cheio após pagamento parcial | Alta | Financeiro/Fiscal | C | P |
| F4 | Resumo diário: atrasados sem limite antes de "HOJE"; intimações cortadas em 30 sem avisar | Alta | Prazos | C | P |
| A-05 | Dígito verificador do CNJ não é conferido | Média | Dados | C | P |
| A-06 | Falhas de integração não chegam ao usuário | Média | Prazos | C | M |
| A-07 | Calendário sem Quarta de Cinzas (meio expediente) e feriados da Justiça Federal; Carnaval/Corpus fixos | Média | Prazos | C / S | M |
| B6 | Enumeração de usuários e bloqueio proposital de contas | Média | Segurança | C | P |
| B7 | Trilha de auditoria incompleta (feriados, logins, downloads) e apagável | Média | LGPD | C | M |
| B8 | LGPD: sem exclusão/anonimização, sem criptografia de documentos, sem retenção | Média | LGPD | C | G |
| C-06 | Indicadores se sobrepõem e geram rolagem horizontal em 1366 px | Média | Layout | C | P |
| C-07 | Página do processo rola na horizontal no celular | Média | Layout | C | P |
| C-08 | Seleção de processo/cliente em listas com milhares de opções | Média | UX | C | M |
| C-09 | Botões destrutivos iguais ao principal e sem "Cancelar" | Média | UX | C | P |
| C-10 | Baixa em parcela exige 4 passos | Média | UX | C | P |
| C-11 | EDITOR sem "Minha conta" (não troca senha nem ativa 2FA) | Média | UX/Segurança | C | P |
| C-12 | Contraste das bordas de campos 1,6:1 | Média | Acessibilidade | C | P |
| C-13 | Barra inferior do celular cobre conteúdo | Média | Layout | C | P |
| D5 | Webhooks ZapSign/Asaas sem transação | Média | Dados | C (código) | P |
| D6 | Falhas do DataJud em nível FINE e `catch` vazios | Média | Código | C (código) | P |
| D7 | Índices faltando (tasks, updates, documents, receipts, invoices) | Média | Banco | C | P |
| D8 | Sem healthcheck nem alerta de job com falha | Média | Infra | C | P |
| D9 | Testes não cobrem prazos, permissões, webhooks e portal | Média | Qualidade | C | M |
| D10 | Local diferente da VPS (Postgres 17×16, fuso, memória, imagem) | Média | Infra | C | P |
| F5 | Estorno não cancela a nota fiscal | Média | Fiscal | C | P |
| F6 | Webhook da ZapSign baixa arquivo de qualquer URL e marca o contrato como assinado | Média | Segurança | C | P |
| F7 | OAB nova só importa os últimos 15 dias do DJEN (21 de 45 no teste real) | Média | Prazos | C | P |
| F8 | Lembretes de WhatsApp só em datas exatas; perdidos se o app estiver fora às 8h | Média | Integração | C (código) | P |
| A-08 | Intimação cancelada mantém a tarefa de análise aberta | Baixa | Prazos | C | P |
| A-09 | Datas absurdas aceitas (prazo em 1999, recebimento em 2099) | Baixa | Dados | C | P |
| A-10 | Duplo envio duplica processo sem CNJ | Baixa | Dados | C | P |
| A-11 | Feriados locais sem separação por comarca | Baixa | Prazos | C | M |
| B9 | Sem CSP/HSTS no app; `COOKIE_SECURE=false` por padrão | Baixa | Segurança | C | P |
| B10 | Ativar 2FA não pede a senha | Baixa | Segurança | C (código) | P |
| B11 | Senha padrão do banco em `application.properties:3` (também no histórico) | Baixa | Segurança | C | P |
| B12 | PDFBox 3.0.4 e BouncyCastle 1.79 desatualizados | Baixa | Dependências | S | P |
| B13 | Artigos do editorial voltam com HTML cru na API pública | Baixa | Segurança | S | P |
| B14 | Gerar modelo com contrato expõe valores ao jurídico | Baixa | Sigilo | C (código) | P |
| C-14…C-20 | Foco permanente no título, barra lateral curta, cabeçalhos vazios, contraste do calendário, "Vencido"×"Atrasado", jargão técnico, foco inicial dos modais | Baixa | UX/Acessibilidade | C | P |
| D11 | Dockerfile com `-DskipTests`; deploy não ligado a commit | Baixa | Deploy | C | P |
| D12 | `app.js` sem cache e sem compressão | Baixa | Desempenho | C | P |
| D13 | Nenhuma FK com `on delete` | Baixa | Banco | C (código) | P |
| F9 | Variáveis lidas pelo código e não repassadas pelo compose (`DATAJUD_API_KEY`, `MAIL_IMAP_SSL`, `WHATSAPP_URL`, crons) | Baixa | Infra | C | P |
| F10 | Pagamento de cobrança "fantasma" é ignorado em silêncio | Baixa | Financeiro | S | P |

Totais (com A-01 e C-01 contados como um só): **3 Críticas, 18 Altas, 25 Médias, 20 Baixas.**

---

## Detalhe dos achados Críticos e Altos

Os achados Médios e Baixos estão descritos com evidência, reprodução e correção nos arquivos de cada frente.

### A-01 · Concluir prazo é irreversível e acontece com um clique
- **O que acontece:** o botão "Concluir" de cada compromisso (painel, agenda, processo) envia `PUT /api/tasks/{id}/complete` sem pedir confirmação. Não existe endpoint nem botão para reabrir, e editar a data não desfaz a conclusão.
- **Impacto:** um toque acidental, comum no celular, tira o prazo da agenda, do painel, do resumo diário e do lembrete de audiência. Prazo perdido.
- **Evidência:** `app.js:476` (botão), `app.js:1343-1348` (ação sem diálogo), `Operations.java:190-200` (conclusão), `Operations.java:176-188` (edição não mexe em `completed_at`), `Mail.java:139` (resumo filtra concluídos). Reproduzido na tarefa 20007 (`evidencias/fluxos/`). Screenshots `admin-home-390.png`, `admin-home-1366.png`.
- **Reproduzir:** Visão geral → "Concluir" em um prazo → o prazo some e não há como trazê-lo de volta.
- **Correção:** confirmação com título e data; aviso com "Desfazer"; endpoint e botão "Reabrir"; registrar quem concluiu e quando (já é auditado) e mostrar no histórico.

### B1 · Importação de intimações confia em dados enviados pelo navegador
- **O que acontece:** na VPS o DJEN é buscado pelo navegador da equipe, que envia os itens para `POST /api/intimacoes/monitores/{id}/importacao`. O servidor grava o que receber. Como `djen_id` é único e o `on conflict` só atualiza `cancelled` (com OU), quem chega primeiro define o conteúdo, e qualquer envio com `ativo:false` cancela a intimação para todos.
- **Impacto:** um usuário jurídico (ou um navegador comprometido) pode criar intimação falsa, com andamento e tarefa, em processo de outro advogado; fazer a intimação real ser descartada em silêncio; ou marcar como cancelada uma intimação real de outro monitor. Todos esses caminhos levam a prazo perdido.
- **Evidência:** `Notices.java:160-171` e `Notices.java:246-289` (sobretudo o `on conflict … cancelled = court_notices.cancelled or excluded.cancelled`). Reproduzido na API, intimação 5002 (`evidencias/seguranca/`).
- **Correção:** o servidor deve conferir cada item com o DJEN antes de gravar (proxy a partir de um IP do Brasil, ou validar pelo `hash`/link oficial). Enquanto isso: aceitar só itens cuja OAB de destino é a do monitor, nunca deixar um monitor alterar intimação gravada por outro, e registrar quem importou.

### D1 · Lista de intimações para em 300 e esconde as mais antigas
- **O que acontece:** `GET /api/intimacoes` ordena as pendentes da mais nova para a mais antiga e corta em 300 (`limit 300`).
- **Impacto:** com acúmulo de pendências (férias, volume alto), as intimações mais antigas, justamente as de prazo mais próximo, deixam de aparecer. A tela não avisa que a lista está incompleta.
- **Evidência:** `Notices.java:91-100`. Reproduzido com 400 pendentes: só 300 voltaram (`evidencias/codigo/`).
- **Correção:** pendentes sem limite, ou paginação com total, ordenadas pela mais antiga e pelo início do prazo; aviso "mostrando X de Y".

### A-02 / A-03 · Responsável único e intransferível
- **O que acontece:** `PUT /api/cases/{id}` ignora `ownerId` (`Operations.java:118`). Jurídico só vê processos com `owner_id` = ele (`Store.java:75`). Se o advogado for desativado, ninguém além do ADMIN vê os prazos dele, e o aviso de nova intimação vai para a conta desativada (`Notices.java:308`).
- **Impacto:** férias, saída ou licença de um advogado deixam prazos sem ninguém olhando.
- **Evidência:** reproduzido com o usuário "QA Jurídico A" desativado (`evidencias/fluxos/`).
- **Correção:** permitir que o ADMIN transfira processos (individual e em lote); impedir desativar quem tem prazos abertos sem antes transferir; campo de co-responsável/substituto com acesso de leitura e alertas.

### A-04 · Intimação que chega antes do processo fica órfã
- **O que acontece:** o vínculo pelo CNJ só é tentado na importação (`Notices.java:279-283`). Cadastrar o processo depois não procura intimações pendentes com aquele CNJ.
- **Impacto:** a intimação nunca gera a tarefa "Analisar intimação" e fica na fila de "aguardando vínculo", que tem o limite do D1.
- **Evidência:** intimação 5002 e processo 2013 (`evidencias/fluxos/`).
- **Correção:** ao criar ou editar o CNJ de um processo, vincular as intimações pendentes com aquele número (mesma rotina `attach`).

### B2 · Jurídico trata intimação de processo de outro advogado
- **O que acontece:** o acesso à intimação vale para o dono do monitor da OAB **ou** para o dono do processo (`Notices.java:415-425`). O dono do monitor consegue tratar ou descartar a intimação mesmo quando ela está ligada a processo de outro advogado, e isso conclui a tarefa do responsável (`Notices.java:340-367`).
- **Impacto:** a tarefa some da agenda do responsável real.
- **Evidência:** reproduzido na API (`evidencias/seguranca/`).
- **Nota da verificação:** o dono do monitor costuma ser destinatário legítimo da intimação, então ler é razoável. O problema é **tratar/descartar** sem ser o responsável do processo. Por isso foi rebaixado de Crítica para Alta.
- **Correção:** depois do vínculo, só o responsável do processo (ou o ADMIN) trata ou descarta; o dono do monitor só lê.

### B3 / B4 / B5 · Vazamentos entre advogados
- **B3:** `GET /api/conflitos` devolve clientes, partes contrárias e títulos de processos de toda a carteira para qualquer jurídico (`People.java:152+`). Reproduzido. Correção: devolver só "há conflito com processo de outro advogado: fale com X", sem os dados.
- **B4:** `POST /api/support/{id}/whatsapp` não confere a quem pertence o atendimento (`WhatsApp.java:218-238`). Correção: aplicar a regra de acesso do cliente/processo.
- **B5:** `POST /api/assinaturas/{id}/atualizar` aceita qualquer id e devolve signatários e links (`ESign.java:147-155`). Correção: conferir o dono do contrato/documento.
- B4 e B5 foram confirmados só no código, porque WhatsApp e ZapSign estão desligados no ambiente de teste.

### C-02 / C-03 / D3 · Listas e agenda sem filtro nem paginação
- **O que acontece:** o painel (`/api/work`) entrega todos os processos, compromissos e parcelas de uma vez, e as telas renderizam tudo: 2.011 linhas em Processos e 12.020 no Financeiro no volume de teste. O calendário mostra concluídos e vencidos misturados, sem limite por dia.
- **Impacto:** prazos vencidos se perdem no meio de itens concluídos; lentidão crescente (9 MB e 1,1 a 1,5 s por carregamento com volume).
- **Evidência:** `app.js:539-551`, `Operations.java:22-90`; screenshots `admin-agenda-1366.png`, `admin-cases-1366.png`, `admin-finance-1366.png`; medições em `evidencias/codigo/`.
- **Correção:** filtros padrão "pendentes/vencidos", paginação no servidor, calendário só com pendentes e "+N".

### C-04 · Exclusões sem confirmação
- **O que acontece:** remover feriado/suspensão (`app.js:1231`) e remover parte do processo (`app.js:1297`) apagam na hora.
- **Impacto:** apagar uma suspensão por engano encurta a contagem de prazos lançados depois; a exclusão do feriado nem é auditada (B7).
- **Correção:** confirmação com o nome do item, auditoria e, para feriados, aviso de que prazos já calculados não são recalculados.

### C-05 · Falha de rede mostra "Failed to fetch"
- Tela vazia com mensagem em inglês e sem "Tentar novamente" (`screenshots/*erro*`). Correção: mensagem em português, botão de tentar de novo e manter os dados já carregados.

### D2 · Falta de memória com os limites da VPS
- **O que acontece:** com 256 MB e `-Xmx112m` (como na VPS), o app ocioso usa 235 MB. 5 aberturas simultâneas do painel deram 4 erros 500 (OutOfMemoryError); 10 downloads simultâneos de um documento de 10 MB deram 8 erros 500.
- **Causa:** documentos em `bytea` carregados inteiros na memória, e o painel carrega tudo.
- **Evidência:** contêiner temporário com a mesma imagem e os mesmos limites, já removido (`evidencias/codigo/`).
- **Correção:** aumentar a memória da VPS no curto prazo; servir documentos em streaming e paginar o painel.

### D4 · `invoice_balances` lenta
- A view soma recebimentos por parcela sem índice em `receipts.invoice_id`. EXPLAIN: 1065 ms; com o índice (testado numa transação desfeita), 31 ms. Correção: migração criando o índice e os demais do D7.

---

## Verificação (fase 3)

Revisei os achados Críticos e Altos tentando refutá-los:
- **D1, A-01, B1:** confirmados de novo pela leitura do código (`Notices.java:91-100`, `Operations.java:176-200` + `app.js:1343`, `Notices.java:246-289`).
- **B2:** mantido, mas rebaixado para Alta (ver nota acima).
- **C-01:** é o mesmo defeito que A-01; contado uma vez só.
- **Suspeita de CORS no DJEN (levantada na frente C): refutada.** A API do DJEN responde com `Access-Control-Allow-Origin: *` para a origem da VPS e para a local (testado com `curl -H Origin`). O bloqueio visto no navegador automatizado veio do ambiente de teste. Continua valendo a dependência descrita em A-06: na VPS, a busca só acontece quando alguém abre o ERP no Brasil.
- **Fuso horário:** investigado e **sem defeito** (Java e front usam America/Sao_Paulo; comparações com `now()` independem do fuso do banco; simulação às 23h30 em `evidencias/fluxos/09-fuso.txt`).

---

## O que está bom e deve ser preservado
- Cálculo de prazos pelo CPC: 13 de 13 casos clássicos corretos (recesso, feriados móveis, virada de ano, disponibilização na sexta ou véspera de feriado), com a regra documentada no código.
- Controle de acesso por dono do processo, portal do cliente e downloads: cerca de 33 endpoints testados com cinco perfis sem acesso indevido fora dos achados acima.
- SQL sempre parametrizado; nenhum XSS executou em cerca de 20 campos testados; CSRF e CORS corretos; upload servido como anexo com `nosniff`.
- Senhas com bcrypt, mínimo de 12 caracteres, bloqueio por tentativas, 2FA, invalidação de sessões na troca de senha, convite de uso único.
- Webhooks recusam chamadas quando o token não está configurado.
- Proteção contra duplo envio em tratamento de intimação, conclusão, ativação de contrato, recebimento, estorno e faturamento.
- Parcelamento sem perda de centavos (1000/3 = 333,33 + 333,33 + 333,34); CPF e CNPJ validados.
- Logs sem dados pessoais; backup cifrado (AES-GCM).
- Telas em pt-BR, ordem de teclado lógica, campos com rótulo, mensagens de lista vazia claras.
- Porta do app presa a `127.0.0.1`; contêiner roda como usuário sem privilégio; CI não faz deploy sozinho.

---

## O que não foi auditado
- **VPS:** nada foi acessado, por regra. As diferenças vieram só do repositório; os comandos de leitura para você conferir estão em `01-mapa.md`, seção 3.
- **Integrações:** DJEN e DataJud foram testados de verdade, só com leitura e com a OAB autorizada. E-mail, WhatsApp, Asaas e ZapSign foram testados de ponta a ponta com servidores falsos (frente F). Ficaram de fora o sandbox oficial do Asaas e da ZapSign (exigem as chaves de teste do escritório), a Meta real (modelos aprovados), o provedor de e-mail real e a NFS-e na prefeitura. B4 e B5 continuam confirmados só no código.
- **2FA na prática e expiração de sessão por tempo:** só lidos no código.
- **Site institucional** (outro repositório) e o consumo do HTML cru dos artigos (B13).
- **Varredura automática de CVEs:** não rodada; B12 é suspeita por versão.
- **Restauração de backup:** não testada.
- **Leitor de tela real** (VoiceOver/NVDA): só axe e inspeção do DOM.
- **Mensagens de sucesso na tela:** as gravações foram abortadas de propósito durante a captura dos modais.

## Dados de teste deixados no banco de auditoria
O banco `erp-auditoria` (descartável, sem dado real) ficou com volume fictício (prefixo `VOL-`: 1.000 clientes, 2.000 processos, 20 mil tarefas, 12 mil parcelas, 5 mil intimações) e usuários de teste (`seg.*`, "QA Jurídico A/B", usuários de UX). As senhas de teste estão em `evidencias/ux/usuarios.json` e `.env.auditoria`, ambos fora do Git. Para descartar tudo:

```bash
docker compose -p erp-auditoria -f compose.yaml -f auditoria/compose.auditoria.yaml down
```
```bash
docker volume rm erp-auditoria_auditoria-data
```
