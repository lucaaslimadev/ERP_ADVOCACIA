# Plano de melhorias

A ordem segue o roteiro: (1) risco a prazos, dados e segurança, (2) fluxos quebrados, (3) usabilidade e layout, (4) dívida técnica e novas funções. Cada item cita os IDs do [RELATORIO.md](RELATORIO.md). Toda correção deve vir com um teste que falha antes e passa depois, quando for viável. Por isso o item 0 vem primeiro.

## Etapa 0 · Preparação (antes de qualquer correção)
| # | Item | Achados | Depende de | Critério de aceite |
|---|---|---|---|---|
| 0.1 | Criar branch `auditoria/correcoes` e uma base de testes de integração com Postgres (Testcontainers ou o banco do `compose`) e usuários de cada perfil | D9 | — | `mvn verify` roda um teste de exemplo que faz login como JURIDICO e chama a API |
| 0.2 | Testes do calendário forense a partir do harness da auditoria (`evidencias/fluxos/harness/`) | A-07, D9 | 0.1 | Os 16 casos viram testes JUnit; os 13 que passam hoje continuam passando |

## Etapa 1 · Risco a prazos, dados e segurança
| # | Item | Achados | Depende de | Critério de aceite |
|---|---|---|---|---|
| 1.1 | Confirmação ao concluir, "Desfazer" no aviso, endpoint e botão "Reabrir" | A-01 | 0.1 | Concluir pede confirmação com título e data; reabrir devolve o prazo à agenda, ao painel e ao resumo; teste da API para reabrir; a ação fica na auditoria |
| 1.2 | Intimações pendentes sem corte silencioso: ordenar da mais antiga, paginar com total, aviso "X de Y" | D1 | 0.1 | Teste com 400 pendentes devolve todas (ou páginas com total = 400); a mais antiga aparece primeiro |
| 1.3 | Blindar a importação pelo navegador: aceitar só itens da OAB do monitor, não deixar um monitor alterar intimação gravada por outro, cancelamento só pelo servidor ou pelo dono, registrar quem importou | B1 | 0.1 | Os três ataques de `evidencias/seguranca/` passam a ser recusados (403/ignorados) e há teste para cada um. Validação definitiva contra o DJEN fica no 4.6 |
| 1.4 | Após o vínculo, só o responsável do processo (ou o ADMIN) trata ou descarta a intimação | B2 | 1.3 | Jurídico dono do monitor recebe 403 ao tratar intimação de processo alheio; teste |
| 1.5 | Vincular intimações pendentes ao criar ou editar o CNJ de um processo | A-04 | 0.1 | Cadastrar o processo depois da intimação cria o andamento e a tarefa "Analisar intimação"; teste |
| 1.6 | Transferir responsável (individual e em lote); impedir desativar usuário com prazos abertos sem transferir; avisos de intimação para o responsável ativo ou o ADMIN | A-02 | 0.1 | ADMIN troca o dono e o novo dono vê os prazos; desativar com prazos abertos pede transferência; teste |
| 1.7 | Fechar os vazamentos: conflitos sem dados de outros advogados, dono conferido no WhatsApp de atendimento e na atualização de assinatura | B3, B4, B5 | 0.1 | Jurídico B não vê dados do jurídico A em nenhum dos três endpoints; testes |
| 1.8 | Confirmação e auditoria ao remover feriado/suspensão e parte; auditar inclusão de feriado | C-04, B7 | — | Remover pede confirmação; a tabela `audit` registra inclusão e exclusão com o dia |
| 1.9 | Memória da VPS: subir o limite do app (ex.: 512 MB, `-Xmx320m`) até o 2.4 e o 3.1 ficarem prontos | D2 | — | Repetir o teste de `evidencias/codigo/` (5 painéis e 10 downloads simultâneos) sem erro 500 com os novos limites |
| 1.10 | Índices: `receipts(invoice_id)`, `invoices(contract_id)`, `tasks(case_id)`, `tasks(due_on) where completed_at is null`, `updates(case_id)`, `documents(case_id)` | D4, D7 | — | Migração `V13` reversível; EXPLAIN da `invoice_balances` abaixo de 100 ms no volume de teste |
| 1.11 | Intimação cancelada conclui (ou sinaliza) a tarefa de análise | A-08 | 1.3 | Teste: cancelar a intimação muda o estado da tarefa e registra o motivo |
| 1.12 | DataJud: repassar `DATAJUD_API_KEY` nos dois compose e atualizar a chave padrão para a atual do CNJ | F1, F9 | — | `POST /api/cases/{id}/datajud` traz movimentações; a variável aparece em `docker compose config` |
| 1.13 | Resumo diário: "HOJE" primeiro, atrasados limitados com "e mais N", total real de intimações pendentes | F4 | 0.1 | Teste do `digest` com 500 atrasados: "HOJE" aparece antes e o total de intimações é o real |
| 1.14 | Primeira busca de OAB nova com janela de 30 dias e aviso da data inicial | F7 | — | Cadastrar OAB importa as intimações dos últimos 30 dias |
| 1.15 | Cobrança sem duplicar: travar a parcela, procurar por `externalReference` antes de criar, travar o botão | F2, F10 | 0.1 | Duas requisições simultâneas geram uma cobrança só (teste com o servidor falso de `compose.integracoes.yaml`) |
| 1.16 | Nota fiscal só com parcela quitada (ou pelo valor pago); estorno sinaliza ou cancela a nota | F3, F5 | 0.1 | Pagamento de R$ 0,01 não gera nota; estorno muda o estado da nota |

## Etapa 2 · Fluxos quebrados ou incompletos
| # | Item | Achados | Depende de | Critério de aceite |
|---|---|---|---|---|
| 2.1 | Co-responsável/substituto por processo, com acesso e alertas | A-03 | 1.6 | Substituto vê os prazos e recebe o resumo; teste de permissão |
| 2.2 | Alerta de falha de integração: faixa no painel e linha no resumo quando DJEN, DataJud, IMAP ou SMTP falham ou ficam sem rodar há mais de X horas | A-06, D6, D8 | — | Simular falha mostra o alerta para ADMIN e responsáveis; DataJud registra em WARN |
| 2.3 | Validar o dígito verificador do CNJ (módulo 97) e datas razoáveis | A-05, A-09 | — | CNJ inválido e datas fora da janela recusados com mensagem clara; testes |
| 2.4 | Documentos em streaming (sem carregar o `bytea` inteiro) ou migrar para armazenamento em arquivo | D2 | 1.9 | 10 downloads simultâneos de 10 MB com `-Xmx112m` sem erro |
| 2.5 | Transação nos webhooks ZapSign/Asaas | D5 | 0.1 | Falha no meio desfaz tudo e o reenvio grava; teste |
| 2.6 | Evitar processo duplicado no duplo envio sem CNJ (chave de idempotência ou botão travado) | A-10 | — | Duas requisições simultâneas criam um processo só |
| 2.7 | EDITOR com "Minha conta" (senha e 2FA); ativar 2FA pede a senha | C-11, B10 | — | EDITOR troca a própria senha; ativar 2FA exige a senha atual |
| 2.8 | Webhook da ZapSign busca o PDF pela API da ZapSign (ignora o `signed_file` do aviso), com limite de tamanho e verificação de PDF | F6 | 0.1 | Aviso com URL interna não altera o contrato; teste |
| 2.9 | Lembretes de WhatsApp que recuperam os dias perdidos (marcar o que já foi enviado) | F8 | — | App fora às 8h: o lembrete sai na próxima execução |

## Etapa 3 · Usabilidade e layout
| # | Item | Achados | Depende de | Critério de aceite |
|---|---|---|---|---|
| 3.1 | Paginação e filtros no servidor para processos, financeiro, clientes, contratos e intimações; painel enxuto | C-02, D3 | 1.10 | `/api/work` abaixo de 500 KB e 300 ms no volume de teste; filtros padrão "em aberto/vencidos" |
| 3.2 | Agenda: pendentes por padrão, até 4 itens por dia com "+N", prazos fatais primeiro, "Vencido" padronizado | C-03, C-18 | 3.1 | Screenshot do calendário com volume mostra só pendentes; concluídos aparecem com um filtro |
| 3.3 | Erros de rede em português com "Tentar novamente" | C-05 | — | Derrubar a API mostra a mensagem nova e mantém os dados carregados |
| 3.4 | Campos de busca no lugar dos selects gigantes; baixa de parcela em 2 passos | C-08, C-10 | 3.1 | Achar um cliente digitando 3 letras; baixa a partir da linha da parcela |
| 3.5 | Layout: indicadores sem sobreposição em 1366, processo sem rolagem horizontal em 390, barra inferior sem cobrir conteúdo, barra lateral inteira | C-06, C-07, C-13, C-15 | — | Novos screenshots nas 4 larguras sem `scrollWidth > innerWidth` |
| 3.6 | Botões destrutivos com estilo próprio e "Cancelar"; foco inicial no primeiro campo | C-09, C-20 | — | Revisão visual dos modais |
| 3.7 | Acessibilidade: contraste das bordas (≥ 3:1) e do calendário, cabeçalhos de ação com nome, foco do título só ao navegar | C-12, C-14, C-16, C-17 | — | axe sem violações sérias nas telas principais |
| 3.8 | Textos: jargão técnico em Integrações | C-19 | — | Revisão de texto |

## Etapa 4 · Dívida técnica e novas funções
| # | Item | Achados | Depende de | Critério de aceite |
|---|---|---|---|---|
| 4.1 | Healthcheck do app no compose; monitoramento externo do `/api/health` | D8 | — | `docker compose ps` mostra o app healthy; alerta quando cai |
| 4.2 | Igualar local e VPS (Postgres 16 ou 17 nos dois, fuso, limites), imagem com tag ligada ao commit, Dockerfile rodando os testes | D10, D11 | — | Mesma versão de Postgres; label da imagem com o hash do commit |
| 4.3 | Cabeçalhos CSP/HSTS no app, `COOKIE_SECURE=true` por padrão, remover a senha padrão do `application.properties` | B9, B11 | — | Resposta com CSP; app não sobe sem `DATABASE_PASSWORD` |
| 4.4 | Bloqueio de login por IP e resposta de tempo constante | B6 | — | Mesmo tempo para e-mail existente e inexistente; limite por IP |
| 4.5 | Atualizar PDFBox e BouncyCastle; plugin OWASP Dependency-Check no CI | B12 | — | CI falha com CVE alto |
| 4.6 | Conferência das intimações pelo servidor (proxy no Brasil) para eliminar a dependência do navegador | B1, A-06 | 1.3 | Intimações importadas sem ninguém abrir o ERP; itens forjados recusados |
| 4.7 | Calendário por tribunal/comarca (Justiça Federal, Quarta de Cinzas, feriados locais) | A-07, A-11 | 0.2 | Testes por tribunal |
| 4.8 | LGPD: anonimização de titular, política de retenção, trilha de auditoria completa e protegida (IP, antes/depois, sem permissão de apagar), criptografia de documentos | B7, B8 | — | Procedimento documentado e testado de exclusão de titular |
| 4.9 | Sanitizar HTML dos artigos na API pública; não expor valores de contrato ao jurídico na geração de modelos | B13, B14 | — | Teste com HTML malicioso devolve texto seguro |
| 4.10 | Gzip e cache com versão para `app.js`/`app.css`; `on delete` explícito nas FKs | D12, D13 | — | `app.js` servido comprimido e com hash |
| 4.11 | Funções de produto (não são defeitos): dupla checagem de prazos, agenda por pessoa e exportação ICS, relatórios, fila de publicações por responsável, pastas e OCR em documentos, rateio de honorários, tela de auditoria | Frente E | 1.x, 2.x | Definir com o escritório antes de implementar |

## Dependências principais
- **0.1 → quase tudo:** sem a base de testes, não dá para provar as correções.
- **1.3 → 1.4, 1.11 e 4.6:** a importação precisa ser confiável antes das regras que dependem dela.
- **1.6 → 2.1:** o substituto usa a mesma estrutura da transferência.
- **1.10 → 3.1:** a paginação precisa dos índices para ser rápida.
- **1.9 é paliativo** até o 2.4 e o 3.1 reduzirem o uso de memória.

## Sugestão de lotes para aprovar
1. **Lote 1 (prazos, 1 a 2 dias):** 0.1, 1.1, 1.2, 1.5, 1.8, 1.10, 1.12, 1.13, 1.14
2. **Lote 2 (intimações e permissões, 2 a 3 dias):** 1.3, 1.4, 1.6, 1.7, 1.11
3. **Lote 3 (financeiro, 1 dia):** 1.15, 1.16, 2.8
4. **Lote 4 (VPS e alertas):** 1.9, 2.2, 2.4, 4.1
5. **Lotes seguintes:** etapas 2, 3 e 4 na ordem acima
