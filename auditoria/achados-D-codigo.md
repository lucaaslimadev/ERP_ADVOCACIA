# Auditoria – Frente D (Código, dados e desempenho) e E (Produto)

Data: 2026-12-12. Ambiente: somente `erp-auditoria` (http://localhost:14201, banco `erp-auditoria-db-1`).
Evidências: `auditoria/evidencias/codigo/`.

## Volume fictício gerado (AVISO)

Os dados ficaram no banco `erp-auditoria` (descartável), marcados com prefixo `VOL-`:
- `volume.sql`: 1.000 clientes, 2.000 processos, 20.000 tarefas (70% concluídas), 20.000 andamentos, 1.000 contratos, 12.000 parcelas, 4.000 recebimentos.
- `volume-intimacoes.sql`: 5.000 intimações (`djen_id` negativos), 400 pendentes.
- 1 documento de 10 MB (bytes aleatórios) no processo 1500.

Para reproduzir a VPS foi criado um contêiner **temporário** `erp-auditoria-vpssim` (mesma imagem, mesmo banco de auditoria, `-m 256m`, `JAVA_TOOL_OPTIONS` idêntico ao de `infra/homologacao/compose.yaml`, DJEN/DataJud agendados desligados). Ele foi removido ao final. O stack `carreira-juridico` não foi tocado.

## Resumo por severidade

| # | Achado | Sev. | Status |
|---|---|---|---|
| D1 | Tela de intimações corta em 300 e esconde as pendentes **mais antigas** | Crítica | Confirmado |
| D2 | Download/upload de documento + `/api/work` derrubam o app com OutOfMemoryError na configuração da VPS | Alta | Confirmado |
| D3 | `/api/work` sem paginação: 9 MB por carregamento, sem gzip, ~1,1–1,5 s | Alta | Confirmado |
| D4 | View `invoice_balances` com subconsulta por linha e sem índice em `receipts.invoice_id` (1,06 s → 31 ms com índice) | Alta | Confirmado |
| D5 | Webhook ZapSign: escritas múltiplas sem transação; falha no meio perde o PDF assinado sem novo processamento | Média | Confirmado (código) |
| D6 | Falhas do DataJud agendado logadas em nível FINE (invisíveis) | Média | Confirmado (código) |
| D7 | Índices faltando em FKs usadas nas consultas reais | Média | Confirmado |
| D8 | Sem healthcheck/monitoramento do app; sem actuator | Média | Confirmado |
| D9 | Testes não cobrem fluxos críticos (permissões, prazos de intimação, `/api/work`, webhooks) | Média | Confirmado |
| D10 | Diferenças local × VPS (Postgres 17×16, timezone, memória, context path) | Média | Confirmado |
| D11 | Dockerfile com `-DskipTests`; CI não publica nem testa a imagem da VPS | Baixa | Confirmado |
| D12 | `app.js` servido com `no-store` e sem compressão | Baixa | Confirmado |
| D13 | FKs sem `on delete`; exclusões manuais em cascata espalhadas | Baixa | Confirmado (código) |

---

## D1 – Intimações pendentes mais antigas somem da lista (Crítica, Confirmado)

**Evidência:** `src/main/java/br/com/carreira/erp/Notices.java:91-100` – `order by (n.status='Pendente') desc, n.made_available_on desc, n.id desc limit 300`. O front (`static/app.js` não pagina) só mostra o que vem.

**Reprodução:** `volume-intimacoes.sql` (400 pendentes) e depois `GET /api/intimacoes`:
```
notices 300 pendentes devolvidas 300 mais antiga devolvida 2026-11-12
banco: pend=400, min(made_available_on)=2026-11-02
```
As 100 pendentes **mais antigas** (justamente as de prazo mais próximo de vencer) não aparecem. O painel mostra "400 intimações aguardando análise" (`app.js:531-535`), mas a lista tem 300, sem aviso.

**Impacto:** prazo perdido. Um acúmulo (férias, DJEN reimportando janela de 30 dias para várias OABs) basta para esconder intimações.
**Correção:** paginar as pendentes ordenando por `made_available_on asc` (mais antigas primeiro), nunca truncar pendentes; mostrar "exibindo X de Y". Esforço P.

## D2 – OutOfMemoryError na configuração da VPS (Alta, Confirmado)

**Evidência:** documentos ficam inteiros em `bytea` e são carregados em `byte[]` (`Documents.java:34,39,79-89,92-94`; `ESign.java:93,220`; `contracts.signed_pdf` em V12). VPS: `mem_limit: 256m`, `-Xmx112m` (`infra/homologacao/compose.yaml`).

**Reprodução** (`evidencias/codigo/simulacao-vps-256m.txt`), no contêiner simulado:
- ocioso já usa 234,8 MiB de 256 MiB;
- 5 `GET /api/work` simultâneos (com o volume acima): 4 × HTTP 500, `java.lang.OutOfMemoryError: Java heap space`;
- 10 downloads simultâneos do documento de 10 MB: 8 × HTTP 500, 2 × 200; 20 OOMs no log.
O processo não morreu (OOMKilled=false), mas cada OOM pode deixar o app em estado instável.
No ambiente local sem limite, 10 downloads subiram o app de 583 → 825 MiB (`download-concorrente.txt`).

Observação: com 10 MB por arquivo e versões ilimitadas, o banco cresce rápido; `scripts/backup.mjs:49` faz `pg_dump` de tudo junto (backups grandes e lentos; restauração de um arquivo exige restaurar o banco).

**Impacto:** usuários recebem erro ao abrir processos/baixar peças em horário de pico; risco de queda do sistema inteiro.
**Correção:** streaming (`InputStream`/`StreamingResponseBody` + `getBinaryStream`) ou mover arquivos para disco/objeto (S3 compatível) com hash; limitar concorrência de downloads; reavaliar `-Xmx`. Esforço M/G.

## D3 – `/api/work` carrega tudo (Alta, Confirmado)

**Evidência:** `Operations.java:22-80` devolve **todos** os processos, **todas** as tarefas (inclusive concluídas), clientes, parcelas, despesas, leads e atendimentos, sem limite. Não há `server.compression` em `application.properties`.

**Medição** (curl -w, admin, volume acima):
```
/api/work 200 9031072B 1.255s / 1.067s / 1.074s   (gzip pedido: 9031072B – sem compressão)
listas: tasks 20003, invoices 12005, cases 2003, clients 1004
```
Busca (`/api/search`) 28 ms e detalhe do processo 6 ms: ok (têm limite).
**Impacto:** lentidão crescente no celular/4G (9 MB a cada recarga), e é o gatilho do OOM de D2.
**Correção:** endpoints por tela com paginação/filtro (tarefas abertas + janela de datas; parcelas em aberto), ativar `server.compression.enabled=true`. Esforço M.

## D4 – `invoice_balances` lenta (Alta, Confirmado)

**Evidência:** `V12__horas_integracoes.sql:101-105` – subconsulta `select sum(...) from receipts where invoice_id=i.id` por linha; não existe índice em `receipts(invoice_id)` (`indices-antes.txt`).
**EXPLAIN** (`explain.txt`): `Seq Scan on receipts ... loops=12005`, **Execution Time 1064,979 ms**. Com `create index on receipts(invoice_id)` em transação revertida (`explain-com-indice.txt`): **31,008 ms**. É ~85% do tempo de `/api/work` e também afeta o portal (`Access.java:186-197`).
**Correção:** criar o índice (migração V13); idealmente `left join` agregado. Esforço P.

## D5 – Webhook ZapSign sem transação (Média, Confirmado por código)

`ESign.java:208-233`: primeiro marca `status='Assinado', signed_at=now()` (condicional `signed_at is null`), depois grava `contracts.signed_pdf`, cria documento e versão em comandos separados, sem `@Transactional`. Se qualquer escrita posterior falhar (ex.: OOM de D2 com PDF grande), o reenvio do webhook retorna na linha 208 e o PDF assinado nunca é gravado. O mesmo padrão aparece em `ESign.java:93-121` (cria documento, chama API externa, apaga em caso de erro) e no webhook Asaas (`Billing.java:237-266`, update + insert + audit + emissão de nota com chamada HTTP no mesmo fluxo).
**Correção:** baixar o PDF fora e gravar tudo numa `TransactionTemplate`; nunca chamar HTTP dentro de transação. Esforço P.

## D6 – Falhas do DataJud invisíveis (Média, Confirmado por código)

`Datajud.java:119-121`: `catch (RuntimeException)` → `LOG.log(Level.FINE, ...)` (não aparece no nível padrão INFO). `Datajud.java:230-239`: quatro `catch (RuntimeException ignored) {}` no parse de datas, retornando `null` silenciosamente (movimentação sem data). Os demais jobs (Notices:202, Inbox:94, Mail:113, WhatsApp:135, EventQueue:37) logam WARNING e gravam `last_error` – adequado, mas nenhum alerta ativo é emitido (ver D8).
**Correção:** WARNING + gravação de `datajud_error` por processo; contador de falhas exibido na tela. Esforço P.

## D7 – Índices faltando (Média, Confirmado)

`indices-antes.txt`: não há índice em `tasks(case_id)`, `tasks(due_on)` / parcial `where completed_at is null`, `updates(case_id)`, `documents(case_id)`, `receipts(invoice_id)`, `invoices(contract_id)`, `document_versions` já tem unique (document_id,version). Hoje com 20 mil linhas ainda são ~1 ms (Seq Scan, `explain.txt`), mas crescem linearmente e afetam detalhe do processo (`Operations.java:138-144`), portal e o resumo diário de prazos.
**Correção:** migração com esses índices. Esforço P.

## D8 – Sem healthcheck e monitoramento (Média, Confirmado)

Nenhum `healthcheck` no serviço `app` em `compose.yaml` nem em `infra/homologacao/compose.yaml`; `spring-boot-starter-actuator` ausente (`/actuator/health` → 401, rota inexistente protegida). `restart: unless-stopped` não reinicia um app travado em OOM (processo vivo). Não há alerta quando um job agendado falha seguidamente nem quando o resumo diário não sai.
**Correção:** actuator `health` (com DB) + healthcheck no compose + monitor externo (uptime) + `-XX:+ExitOnOutOfMemoryError`. Esforço P.

## D9 – Cobertura de testes (Média, Confirmado)

12 testes (`src/test/...`): TOTP, CPF/CNPJ, PDF, assinatura A1, telefones, horas, CNJ, leitura IMAP, SMTP, cálculo de prazo (1 caso), tribunal pelo CNJ. Não há teste de: permissões por perfil/`accessibleCase`, importação/vinculação de intimação e criação de prazo, `/api/work`, webhooks Asaas/ZapSign, migrações Flyway contra Postgres real (Testcontainers), portal do cliente.
**Correção:** testes de integração com Testcontainers para os fluxos de prazo e permissão. Esforço M.

## D10 – Diferenças local × VPS (Média, Confirmado)

| Item | `compose.yaml` (local/auditoria) | `infra/homologacao/compose.yaml` |
|---|---|---|
| Postgres | 17 | 16-alpine |
| Timezone do banco | UTC (`show timezone` = Etc/UTC) | America/Sao_Paulo |
| Memória app | sem limite | 256m, `-Xmx112m`, pool 5 |
| Context path | `/` | `/rp-juridico` |
| DJEN agendado | true | false (VPS fora do Brasil) |
| Imagem | build local | tag fixa `homolog-20261209-r2` (sem vínculo com commit) |

Os problemas de D2 só aparecem na VPS. O código usa `Notices.today()` com zona fixa na maior parte (bom), mas `People.java:81` usa `LocalDate.now()` (fuso da JVM, UTC). **Correção:** igualar versões e um perfil de teste com os mesmos limites; tag de imagem = SHA do commit. Esforço P.

## D11 – Build/deploy (Baixa, Confirmado)

`Dockerfile:5` `mvn -B package -DskipTests` (a imagem pode ser gerada sem testes); `.github/workflows/build.yml` roda `mvn verify` e `docker build`, mas não publica imagem nem há deploy rastreável para a VPS.

## D12 – Front sem cache e sem compressão (Baixa, Confirmado)

`app.js` 115 KB e `app.css` 18 KB servidos com `Cache-Control: no-cache, no-store` e sem `Content-Encoding` (curl -I). Baixado inteiro a cada abertura. **Correção:** compressão + cache com hash no nome. P.

## D13 – Integridade referencial (Baixa, Confirmado por código)

Nenhuma FK tem `on delete` (V1..V12); exclusões fazem cascata manual (`ESign.java:112-115`). `audit`, `updates`, `tasks` não podem ser apagados com o processo — aceitável para histórico, mas não há exclusão lógica/arquivamento documentado. Checks existem nos campos de domínio (bom).

## Não testado / limitações
- Portal do cliente sob volume: não criei conta CLIENTE; analisado por EXPLAIN (afetado por D4).
- Restauração de backup e tamanho real de produção: sem acesso à VPS (proibido).
- Consumo de memória do Postgres 16 com `shared_buffers=24MB` sob carga: não simulado.

---

# E. Produto – lacunas (não são defeitos)

1. **Responsável por tarefa/prazo**: `tasks` não tem coluna de responsável nem de revisor (`\d tasks`); o prazo herda o dono do processo. Não há delegação, nem **dupla checagem** (quem calculou × quem conferiu), nem estado "protocolado".
2. **Alertas de prazo**: única notificação é o resumo diário por e-mail (`Mail.java:124-133`), que só existe com SMTP configurado (vazio na VPS). Sem alerta D-3/D-1/no dia, sem push/WhatsApp para a equipe, sem escalonamento se ninguém tratar.
3. **Gestão de publicações**: DJEN depende do navegador na VPS; não há fila por responsável, SLA de tratamento, nem relatório de intimações não tratadas por advogado.
4. **Agenda compartilhada**: há visão de calendário (`app.js:480`), mas sem filtro por pessoa, sem integração com Google/Outlook (ICS), sem audiências de toda a equipe para o sócio.
5. **Permissões finas por processo**: só dono do processo (JURIDICO) ou ADMIN; sem equipe por processo, sigilo, ou acesso de estagiário/correspondente.
6. **Relatórios**: sem relatórios de produtividade, prazos cumpridos/vencidos, carteira por área, inadimplência, fluxo de caixa exportável (CSV/PDF).
7. **Integração com tribunais**: só consulta DataJud (atrasado) e DJEN; não há PJe/e-SAJ/Eproc (push de andamentos, protocolo).
8. **Documentos**: sem busca no conteúdo (OCR), sem pastas/etiquetas, sem limite de versões.
9. **Financeiro**: sem rateio de honorários entre advogados, sem honorários de êxito vinculados a sentença, sem conciliação bancária.
10. **Operação**: sem trilha de auditoria filtrável na tela (só 100 últimos itens em `/api/work`), sem LGPD (exportar/anonimizar dados do cliente).
