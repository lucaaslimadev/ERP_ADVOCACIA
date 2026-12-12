# Frente A: fluxos de ponta a ponta, com foco em prazos

Data: 12/12/2026. Ambiente: somente `erp-auditoria` (http://localhost:14201). Nenhum código, configuração ou git foi alterado.
Evidências em `auditoria/evidencias/fluxos/`:

| Arquivo | Conteúdo |
|---|---|
| `harness/br/com/carreira/erp/PrazoHarness.java` + `harness/saida.txt` | Chama `Deadlines.Calendar` real (`target/classes`) com 16 casos do CPC |
| `lib.sh` | Funções de login e chamada da API usadas nos testes (lê credenciais do `.env.auditoria`, sem copiá-las) |
| `01-usuario-cliente.txt` … `09-fuso.txt` | Saída bruta de cada fluxo executado |

## Resumo por severidade

| Sev. | # | Achado | Status |
|---|---|---|---|
| Crítica | A-01 | Um clique em "Concluir" tira o prazo da agenda pendente, do resumo diário e dos lembretes. Não pede confirmação nem pode ser desfeito | Confirmado |
| Alta | A-02 | Não é possível transferir o responsável do processo. Se o advogado for desativado, seus prazos só aparecem para o ADMIN e o aviso de nova intimação não vai para ninguém | Confirmado |
| Alta | A-03 | Prazos de um processo só aparecem para o dono (JURÍDICO). Não há substituto nem equipe, então nas férias ou ausência do dono os colegas não veem nada | Confirmado |
| Alta | A-04 | Intimação que chega antes de o processo ser cadastrado nunca é vinculada sozinha: não gera tarefa de análise na agenda nem andamento | Confirmado |
| Média | A-05 | O dígito verificador do CNJ não é conferido. Com um número digitado errado, o DJEN não casa com o processo, ou casa com o processo errado | Confirmado |
| Média | A-06 | Falha do DJEN agendado, do DataJud ou do SMTP só aparece na tela de Intimações ou de Integrações. Não há alerta ativo nem linha no resumo, e o resumo nem é gerado sem SMTP | Confirmado |
| Média | A-07 | O calendário não prevê a Quarta-feira de Cinzas com expediente reduzido (CPC 224 §1º) nem os feriados forenses federais (8/12, quarta e quinta santas) | Confirmado (o erro joga o prazo para antes, o lado seguro) |
| Baixa | A-08 | Intimação cancelada no DJEN deixa aberta a tarefa "Analisar intimação" | Confirmado |
| Baixa | A-09 | Datas absurdas são aceitas: prazo em 1999, recebimento em 2099 | Confirmado |
| Baixa | A-10 | Duplo envio cria dois processos iguais quando não há CNJ | Confirmado |
| Baixa | A-11 | Feriados locais ficam numa tabela única do escritório, sem separar por comarca ou tribunal | Confirmado (limitação de projeto) |

Pontos verificados **sem defeito**:
- Regras centrais do CPC: o harness comparou 13 casos clássicos, todos iguais ao esperado.
- Fuso horário.
- Duplo envio em tratamento de intimação, conclusão, ativação de contrato, recebimento, estorno e faturamento de horas.
- Arredondamento 1000/3.
- Validação de CPF e CNPJ.
- Bloqueio de login e logout.

---

## A-01: concluir um prazo é irreversível e acontece com um clique (Crítica, Confirmado)

**Evidência**
- `static/app.js:476` e `:1330`: o botão "Concluir" chama a ação `complete`.
- `app.js:1343-1346`: a ação faz `PUT /api/tasks/{id}/complete` direto, sem `confirm`.
- `Operations.java:197`: grava `completed_at=now()`.
- `Operations.java:184` (editar): não mexe em `completed_at`.
- Não existe `DELETE` nem rota de reabrir: a tentativa deu `405`, em `03-tarefas.txt`.
- O resumo diário filtra `t.completed_at is null` (`Mail.java:139`), assim como o lembrete de audiência (`WhatsApp.java:154`) e a lista de pendentes (`app.js:468`).

**Reprodução** (`03-tarefas.txt`)
1. Criar o prazo "Contestação QA" para 15/12.
2. `PUT /api/tasks/20007/complete`.
3. `PUT /api/tasks/20007` remarcando para 16/12.
4. Resultado: a data muda, mas `completed_at` continua preenchido. O prazo não volta para os pendentes nem para o resumo.

**Impacto**: num toque errado no celular, o prazo some de todos os alertas. Para recuperar, só alterando o banco.

**Correção**: pedir confirmação ao concluir prazo ou audiência. Criar a rota "reabrir" (`completed_at=null`, com registro em auditoria). Opcionalmente, permitir desfazer por alguns segundos.

**Esforço**: P.

## A-02: não há como transferir o responsável; usuário desativado "leva" os prazos (Alta, Confirmado)

**Evidência**
- `Operations.java:118`: o `editCase` não atualiza `owner_id`. O `ownerId` só é usado na criação (`:95`).
- `Access.java:95`: desativar o usuário não redistribui os processos dele.
- `Notices.java:308-309`: o e-mail de nova intimação exige `a.enabled`. Com o dono desativado, ninguém recebe esse aviso imediato.
- `Mail.java:139`: o resumo só vai para o dono ou para o ADMIN.

**Reprodução** (`05-responsavel-desativado.txt`)
1. Desativar o usuário 10, dono dos processos 2008 a 2013.
2. O advogado B vê 0 processos e 0 tarefas.
3. O ADMIN envia `PUT /api/cases/2009` com `ownerId` de B: a resposta é 200, mas `owner_id` continua 10.

**Impacto**: quando um advogado sai do escritório, os prazos dele dependem só de o ADMIN ler o resumo geral. A intimação nova não gera aviso para ninguém.

**Correção**: tela e rota para transferir o responsável, em um processo ou em lote, e exigir isso antes de desativar alguém. Enquanto isso, mandar o aviso de intimação ao ADMIN quando o dono estiver inativo.

**Esforço**: M.

## A-03: só o dono vê os prazos do processo (Alta, Confirmado)

**Evidência**: `Operations.java:36` filtra `(? or c.owner_id=?)`, e o mesmo filtro aparece em `Mail.java:139` e `Store.accessibleCase`. Não existe co-responsável. No teste, B não viu nada dos processos de A (`05-…txt`).

**Impacto**: num escritório pequeno os advogados se cobrem. Nas férias ou num afastamento do titular, o prazo só aparece para o ADMIN.

**Correção**: campo "advogados do processo" (N:N), ou um substituto por período, considerado na agenda, no resumo e nos avisos.

**Esforço**: M.

## A-04: intimação anterior ao cadastro do processo fica órfã (Alta, Confirmado)

**Evidência**: o vínculo automático acontece só na importação (`Notices.java:275-279`). `createCase` (`Operations.java:105`) e `editCase` não procuram intimações pendentes com o mesmo CNJ.

**Reprodução** (`04-djen.txt`)
1. Importar duas intimações. A 5002, do CNJ `…456…`, chega sem processo.
2. Cadastrar o processo com esse CNJ (id 2013).
3. Resultado: a 5002 continua com `case_id` nulo, sem tarefa de análise e sem andamento.

Ela só aparece na lista de Intimações e no contador `pending_notices`. Não vai para a agenda, e o prazo depende de alguém vincular manualmente.

**Correção**: ao criar ou alterar o CNJ de um processo, chamar `attach` para as intimações pendentes daquele CNJ.

**Esforço**: P.

## A-05: CNJ sem conferência do dígito verificador (Média, Confirmado)

**Evidência**: `Operations.java:123-129` só confere 20 dígitos. No teste, `1000999-00.2026.8.26.0100` foi aceito (processo 2008, `02-processo.txt`).

**Impacto**: com um erro de digitação, o DJEN e o DataJud não casam e o vínculo automático falha em silêncio. Pior: o número errado pode ser o de outro processo real, e as intimações desse outro processo passam a cair neste.

**Correção**: validar o DV pelo módulo 97 (Res. CNJ 65/2008), no back e no front.

**Esforço**: P.

## A-06: falhas de integração não chegam ao usuário (Média, Confirmado)

**Evidência**
- DJEN agendado: grava `oab_monitors.last_error` (`Notices.java:203-206`), que só aparece na tela de Intimações (`app.js:577`).
- DataJud: grava `cases.datajud_error`, que só aparece no processo (`app.js:822`).
- E-mail: desiste após 6 tentativas (`Mail.java:106`), e a falha só aparece no painel (`app.js:1022`).
- O resumo diário (`Mail.java:136-160`) não informa falha do DJEN nem há quanto tempo foi a última sincronização.
- Sem SMTP, `dailyDigest` retorna sem fazer nada (`Mail.java:126`). O aviso de nova intimação também não é enfileirado (`Mail.java:85`).

**Ponto de atenção**: o DJEN recusa servidor fora do Brasil com HTTP 403 (`Notices.java:220-222`). Nesse caso, só a importação pelo navegador funciona, e ela depende de alguém abrir a tela. Em homologação está `DJEN_AGENDADO: "false"` (`infra/homologacao/compose.yaml:36`).

**Teste**: recuperação de senha sem SMTP responde 503 com mensagem clara (`06-autenticacao.txt`). Esse fluxo está correto.

**Correção**:
- Faixa de alerta global na `/work` quando houver monitor com erro, sincronização com mais de 24 h ou e-mail falhado.
- Incluir essas falhas no resumo.

**Esforço**: P/M.

## A-07: lacunas do calendário forense (Média, Confirmado; o erro antecipa o prazo)

**Evidência**: `Deadlines.java:21-23` e `:50-51`. Saída do harness em `harness/saida.txt`:

| Caso | Resultado | Situação |
|---|---|---|
| Sexta antes do recesso | 15 úteis vencendo em 04/02/2027 | OK |
| Início no recesso com Carnaval no meio | 12/02/2027 | OK |
| Disponibilização no recesso | Início em 22/01 | OK |
| Sexta Santa + Tiradentes | 27/04/2026 | OK |
| 20/11, Corpus Christi, Finados, virada de ano, sábado, corridos | — | OK |
| Prazo terminando na Quarta de Cinzas 10/02/2027 | Sistema 10/02; esperado 11/02 | Diverge (expediente só à tarde: CPC 224 §1º) |
| Justiça Federal com 8/12 e quarta/quinta santas (Lei 5.010/66, art. 62) | Sistema conta esses dias como úteis | Diverge |

As divergências deixam o prazo **mais cedo** que o real, o que é conservador e não causa perda de prazo. Por outro lado, Carnaval e Corpus Christi entram fixos como dias não úteis em todos os tribunais. Se algum tribunal tiver expediente normal nesses dias, o prazo calculado fica mais tarde que o real. Isso é **Suspeita**: depende do tribunal e não foi verificado por órgão.

**Correção**:
- Tabela de feriados por tribunal ou ramo.
- Tratar a Quarta de Cinzas como "prorroga se for o último dia".
- Deixar visível que o prazo é uma estimativa. Isso já consta do Javadoc, mas convém mostrar na tela também.

**Esforço**: M.

## A-08: intimação cancelada mantém a tarefa de análise aberta (Baixa, Confirmado)

**Evidência**: `Notices.java:270` só faz `on conflict … set cancelled`. A tarefa de análise continua aberta (`04-djen.txt`: `t|Pendente|t`).

**Correção**: ao marcar como cancelada, destacar isso na agenda e na lista.

**Esforço**: P.

## A-09: datas sem limite de razoabilidade (Baixa, Confirmado)

**Evidência**
- Tarefa com `dueOn` 1999-01-01 aceita (`03-tarefas.txt`, `Operations.java:169`). Ela entra como "atrasada" para sempre.
- Recebimento com `paidOn` 2099-01-01 aceito (`07-financeiro.txt`, `Operations.java:216`).

**Correção**: limitar faixas, por exemplo prazo entre hoje−1 ano e hoje+5 anos, e recebimento nunca no futuro.

**Esforço**: P.

## A-10: duplo envio duplica processo sem CNJ (Baixa, Confirmado)

**Evidência**: duas requisições simultâneas criaram os processos 2011 e 2012, idênticos (`02-processo.txt`). Com CNJ preenchido, o índice único `cases_cnj_idx` impede a duplicação (409).

**Correção**: desabilitar o botão durante o envio, ou usar chave de idempotência.

**Esforço**: P.

## A-11: feriados locais sem separação por comarca (Baixa, Confirmado)

**Evidência**: a tabela `holidays` é única e global (`Deadlines.java:35`, `Notices.java:385-392`). Um feriado municipal cadastrado vale para todos os processos.

**Correção**: associar o feriado a um tribunal ou comarca.

**Esforço**: M.

---

## Fuso horário: sem defeito que afete prazo

**Datas do dia**
- No Java, as datas do dia usam `Notices.today()` (`LocalDate.now(America/Sao_Paulo)`, `Notices.java:74-75`).
- No front, `today()` usa `Intl` com America/Sao_Paulo (`app.js:43`).
- A grade da agenda trabalha em UTC de forma consistente (`app.js:492`, `:1339`).

**Comparações no banco**: as comparações com `now()` no SQL são entre `timestamptz`, então não dependem do fuso da sessão. A única conversão para data faz `at time zone 'America/Sao_Paulo'` explícito (`EventQueue.java:61,68`). Não foi encontrado nenhum `current_date` nem cast `timestamptz::date` sem fuso.

**Simulação às 23h30 BRT** (`09-fuso.txt`): um cast direto daria o dia seguinte com sessão em UTC, mas o código não usa esse padrão. Por isso tarefas não aparecem nem somem entre 21h e 24h.

**Resíduo**: `People.java:81` usa `LocalDate.now()` sem zona, só para validar data de nascimento futura. É irrelevante.

**Agendamentos**: os `@Scheduled` com cron declaram `zone = "America/Sao_Paulo"`.

## Fluxos executados pela API (resultado)

| Fluxo | Resultado | Evidência |
|---|---|---|
| Login, logout, reuso do cookie após logout | 204, depois 401 | 06 |
| Bloqueio por senha errada | Após as tentativas, nem a senha correta entra | 06 |
| Recuperação de senha sem SMTP | 503 com mensagem clara; token inválido dá 400 | 06 |
| Sessão de usuário desativado | Invalidada (`/api/session` sem papel) | 05 |
| CPF e CNPJ inválidos, duplicado, campos vazios | Rejeitados com mensagem | 01 |
| CNJ com 19 dígitos / duplicado / DV errado | 400 / 409 / **aceito (A-05)** | 02 |
| Tarefa sem data, sem título, tipo inválido | 400 | 03 |
| Conclusão dupla simultânea | Idempotente | 03 |
| Processo encerrado | Tarefas pendentes continuam visíveis; DJEN continua vinculando | 03, 04 |
| DJEN: disponibilização na sexta 11/12 | Publicação 14/12, início 15/12, 15 úteis em 04/02/2027 | 04 |
| DJEN: dias=0 / tratamento duplo simultâneo | 400 / o segundo recebe "já foi tratada" | 04 |
| Contrato 1000 em 3 parcelas, com 1º vencimento em 31/01 | 333,33 + 333,33 + 333,34, vencendo 31/01, 28/02 e 31/03 | 07 |
| Contrato: 0 parcelas, 0,02/3, total negativo | Rejeitados | 07 |
| Ativação de contrato simultânea | Gerou só 3 parcelas | 07 |
| Recebimento: acima do saldo, zero, sem data | Rejeitados | 07 |
| Dois recebimentos simultâneos de 200 com saldo 333,33 | Um aceito, outro rejeitado | 07 |
| Estorno sem motivo / estorno duplo | 400 / o segundo rejeitado | 07 |
| Despesa negativa ou com 3 casas decimais | Rejeitada | 07 |
| Horas: 0 min, data futura, mais de 24 h | Rejeitados | 08 |
| Faturamento de horas simultâneo | Um contrato de R$ 116,67; o outro "não há horas" | 08 |
| Documentos: upload, versão, download da versão atual/v1/inexistente, compartilhar, arquivo vazio | OK / OK / 404 / OK / 400 | 08 |
| Upload de `.exe` | Aceito (fica para a frente de segurança) | 08 |
| Listas vazias | Usuário novo recebe `/work` com 0 itens, sem erro | 05 |

**Exclusão com vínculos**: não há rota `DELETE` para cliente, processo, tarefa ou contrato, então não existe esse risco. Em compensação, também não há como corrigir um lançamento errado. Isso é o que agrava o A-01.

## Não testado (e por quê)

- **2FA (TOTP)**: exige configurar um segredo e gerar códigos. Foi revisado apenas no código (`Accounts.java:76-105`, `:250-256`), sem execução.
- **Expiração de sessão por tempo**: não houve espera prolongada.
- **Envio real**: e-mail, WhatsApp, DJEN e DataJud agendados e integrações estão desligados no ambiente de auditoria, por regra. O DJEN foi exercitado pelo endpoint de importação do navegador, com dados fictícios.
- **Postgres da VPS** (timezone America/Sao_Paulo): não foi acessado, por regra. A análise de fuso foi feita no código e por simulação de sessão.

**Dados criados no banco de auditoria**:
- Usuários QA Jurídico A (desativado) e B.
- Clientes 1007 e 1008.
- Processos 2008 a 2013.
- Monitor OAB fictício 999001/SP.
- Intimações fictícias com djen_id 99000000x.
- Contratos 1005 e 1006.
