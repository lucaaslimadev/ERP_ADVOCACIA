# 01 · Mapa do sistema

Data: 12/12/2026 · Commit auditado: `2426104` (branch `main`, igual a `origin/main`, sem alterações locais)

## 1. Stack e arquitetura

| Item | O que é |
|---|---|
| Back-end | Java 21, Spring Boot 3.5.16 (web, security, jdbc, validation, mail), sem JPA: SQL escrito à mão via `JdbcClient` (`Store.java`) |
| Banco | PostgreSQL 17 local / 16 na VPS, migrações Flyway `V1`…`V12` (`src/main/resources/db/migration`) |
| Front-end | SPA em JavaScript puro, sem build: `static/index.html`, `static/app.js` (1.705 linhas), `static/app.css`. O mesmo `app.js` serve o ERP (`/`), o portal do cliente (`/portal/`, PWA) e o painel editorial (`/editorial`) |
| Bibliotecas extras | PDFBox (PDF), BouncyCastle (assinatura com certificado A1), ZXing (QR do 2FA), GreenMail (testes de e-mail) |
| Organização | Um pacote só (`br.com.carreira.erp`), 28 classes, cada uma é controller + regra + SQL do seu assunto |
| Arquivos | Documentos guardados no próprio banco (`document_versions.payload bytea`), limite de 10 MB por upload |

### Módulos (classe → assunto)
- **Acesso e contas:** `Application` (segurança, login), `Access` (sessão, equipe, convite do portal, portal), `Accounts` (minha conta, senha, 2FA, bloqueio por tentativas, recuperação de senha), `Totp`
- **Operação jurídica:** `Operations` (painel `/api/work`, processos, andamentos, tarefas/prazos, recebimentos, despesas), `People` (clientes, partes, conflito de interesses), `Documents`, `Protocol` (PDF do processo, assinatura A1), `Templates` (modelos de peças, dados do escritório), `Search`
- **Prazos e publicações:** `Deadlines` (calendário forense), `Notices` (intimações do DJEN, monitores de OAB, feriados, cálculo de prazo), `Datajud` (andamentos do CNJ), `Inbox` (leitura IMAP de e-mails de tribunais)
- **Financeiro:** `Contracts`, `Billing` (Asaas: boleto/Pix, NFS-e), `Timesheet` (horas, cronômetro, faturamento), `ESign` (ZapSign)
- **Relacionamento:** `Intake` (leads, interações, solicitações do portal), `WhatsApp` (Meta Cloud API), `Mail` (fila de envio, resumo diário), `Site` (leads do site, artigos, conteúdo institucional), `EventQueue` (fila interna de eventos)
- **Suporte:** `Store`, `Errors`, `JsonHttp`, `Pdfs`, `Integrations` (status das integrações)

### Integrações externas
| Integração | Config | Estado no `.env` local | Estado na VPS (segundo o compose) |
|---|---|---|---|
| DJEN (intimações, CNJ) | `DJEN_AGENDADO` | desligado | desligado (VPS fora do Brasil; busca feita pelo navegador da equipe) |
| DataJud (andamentos, CNJ) | `DATAJUD_AGENDADO` | desligado | ligado por padrão |
| SMTP/IMAP | `MAIL_*` | vazio | conforme `.env` da VPS (não visível) |
| Asaas (cobrança, NFS-e) | `ASAAS_*` | vazio (padrão aponta para sandbox) | conforme `.env` da VPS |
| ZapSign (assinatura) | `ZAPSIGN_*` | vazio (sandbox) | conforme `.env` da VPS |
| WhatsApp Cloud API | `WHATSAPP_*` | vazio | conforme `.env` da VPS |
| Site institucional | `SITE_TOKEN` | vazio | obrigatório |

### Autenticação
- Login por formulário (`POST /login`), sessão em cookie `CARREIRA_SESSION` (HttpOnly, SameSite=Lax, 30 min). Senhas com BCrypt, mínimo 12 caracteres.
- CSRF por cookie `XSRF-TOKEN`, desligado só para `/api/site/leads` e `/api/public/webhooks/**`.
- `session_version` invalida sessões ao desativar usuário ou trocar senha. Bloqueio por tentativas e 2FA (TOTP) em `Accounts.LoginGuard`.
- Alias opcional de login para o admin (`ADMIN_LOGIN_ALIAS`). Quando configurado, o e-mail do admin deixa de funcionar no login (`Application.java:52`).

### Jobs agendados
| Job | Quando | Arquivo |
|---|---|---|
| Fila interna de eventos | a cada 2,5 s | `EventQueue.java:28` |
| Envio de e-mails (fila) | a cada 60 s | `Mail.java:101` |
| Resumo diário por e-mail | 7h, seg–sex (America/Sao_Paulo) | `Mail.java:124` |
| Leitura IMAP | a cada 5 min | `Inbox.java:83` |
| DJEN | 7h, 12h e 18h | `Notices.java:185` |
| DataJud | 2h30 | `Datajud.java:104` |
| Envio WhatsApp (fila) | a cada 60 s | `WhatsApp.java:113` |
| Lembretes WhatsApp | 8h | `WhatsApp.java:147` |

### Deploy
- Local: `docker compose -p carreira-juridico up -d --build` (`compose.yaml`).
- VPS: `infra/homologacao/compose.yaml` com imagens de tag fixa (`rp-juridico/erp:homolog-20261209-r2`, `rp-juridico/site:homolog-20261209-r3`), nginx na frente (`infra/homologacao/nginx*.conf`), context path `/rp-juridico`, `infra/Dockerfile.vps`.
- CI (`.github/workflows/build.yml`): só `mvn verify` + `docker build` em push/PR. **Nenhum deploy automático**: push não sobe nada para a VPS.

## 2. Docker

### Local (`compose.yaml`)
| Serviço | Imagem | Volume | Porta | Healthcheck | Restart |
|---|---|---|---|---|---|
| db | postgres:17 | `data` (projeto `carreira-juridico` → `carreira-juridico_data`) | só rede interna | `pg_isready` | não definido |
| app | build local (`Dockerfile`, multi-stage maven → temurin 21 JRE, usuário 10001) | nenhum | `127.0.0.1:4201→8080` | **não tem** | unless-stopped |

Observações:
- Porta só em `127.0.0.1`: bom, não fica exposta na rede.
- `Dockerfile` compila com `-DskipTests`, então os testes não protegem a imagem (só o CI roda).
- O app não tem healthcheck, apesar de existir `/api/health`.
- Banco e JVM do container rodam em **UTC**: conferido com `show timezone` = `Etc/UTC` e `date` no container.

### Banco local atual (`carreira-juridico_data`)
- 39 clientes, 39 processos, 19 documentos, 81 parcelas, 18 intimações, 2 contas. **Todos os e-mails de clientes são fictícios** (`.test`/`example`), o que indica dados de demonstração e não uma cópia da VPS. Mesmo assim, **não foi usado para testes**.
- A tabela `audit` está vazia.

### Ambiente de auditoria criado (isolado)
- Projeto `erp-auditoria`, volume próprio `erp-auditoria_auditoria-data`, porta `127.0.0.1:14201`, integrações forçadas vazias, DJEN/DataJud desligados.
- Arquivos: `auditoria/compose.auditoria.yaml` e `auditoria/.env.auditoria` (credenciais de teste geradas, ignoradas pelo Git via `auditoria/.gitignore`).
- Dados: `scripts/dados-apresentacao.sql` (3 clientes fictícios), mais os dados que cada frente criar.
- Para remover depois: `docker compose -p erp-auditoria -f compose.yaml -f auditoria/compose.auditoria.yaml down` (o volume `erp-auditoria_auditoria-data` só sai com `docker volume rm` explícito; ele não tem dado real).

## 3. Diferenças local × VPS reveladas pelo repositório

| Item | Local | VPS (`infra/homologacao/compose.yaml`) | Risco |
|---|---|---|---|
| PostgreSQL | 17 | 16-alpine | Backup do 17 não restaura direto no 16; comportamentos podem divergir |
| Fuso do banco | UTC | `timezone=America/Sao_Paulo` | Comparações com `now()`/datas podem dar resultados diferentes entre ambientes (investigado na frente A) |
| Fuso da JVM | UTC | UTC (não definido) | Idem |
| Imagem do app | build do código atual | tag fixa `homolog-20261209-r2` | A VPS pode estar rodando código anterior ao commit `2426104` (de 11/12) |
| Context path | `/` | `/rp-juridico` | Links e cookies diferentes |
| Cookie seguro | false | true | ok |
| DataJud agendado | false | true | ok |
| Memória | sem limite | app 256 MB (`-Xmx112m`), banco 192 MB, `max_connections=24`, pool de 5 | Upload de documentos (bytea) e PDFs podem estourar memória na VPS (investigado na frente D) |
| Banco do site | não existe | mesmo Postgres, base `danilo_carreira` | Site e ERP dividem o mesmo servidor de banco |
| nginx | não existe | headers, limites, auth do site | Cabeçalhos de segurança só existem na VPS |

### Comandos somente de leitura para você rodar na VPS
Ajuste o caminho da pasta do compose se for diferente. Nenhum destes comandos altera nada.

```bash
cd /caminho/do/infra/homologacao && docker compose ps
```
```bash
docker ps --format '{{.Names}}\t{{.Image}}\t{{.Status}}\t{{.CreatedAt}}'
```
```bash
docker image inspect rp-juridico/erp:homolog-20261209-r2 --format '{{.Id}} {{.Created}} {{json .Config.Labels}}'
```
```bash
docker compose exec -T db psql -U postgres -d carreira -Atc "select version,description,installed_on,success from flyway_schema_history order by installed_rank"
```
```bash
docker compose exec -T db psql -U postgres -Atc "select version(); show timezone;"
```
```bash
docker compose exec -T app sh -c 'unzip -p /app/erp.jar META-INF/MANIFEST.MF; ls -la /app'
```
```bash
cd /caminho/do/repositorio/na/vps && git rev-parse HEAD && git status --short
```
```bash
diff <(docker compose config) compose.yaml | head -50
```

O que comparar: se a última migração é `12 horas integracoes`, se a imagem foi criada depois de 11/12/2026, se o `git rev-parse` dá `2426104…` e se há arquivos alterados fora do Git.

## 4. Telas e perfis

Uma página única com menu lateral. Telas encontradas no `app.js`: Visão geral (home), Busca, Processos e tela do processo, Clientes, Contratos, Financeiro, Horas, Intimações, Modelos, Equipe, Minha conta, Atendimentos/solicitações, mais o Portal do cliente (`/portal/`) e o Painel editorial (`/editorial`). A lista completa com screenshots está em `auditoria/screenshots/` (frente C).

Perfis: **ADMIN**, **JURIDICO**, **FINANCEIRO**, **EDITOR**, **CLIENTE**.

### Matriz de permissões segundo o código
Fonte: chamadas `a.require(...)` e `Store.accessibleCase`. A frente B testou cada linha na API (ver `achados-B-seguranca.md`). Onde está "sem checagem visível", o código não chama `require` naquele método e a permissão depende de outra verificação ou não existe.

| Área | Endpoints | ADMIN | JURIDICO | FINANCEIRO | EDITOR | CLIENTE |
|---|---|---|---|---|---|---|
| Painel | `GET /api/work` | ✔ | ✔ | ✔ | ✘ | ✘ |
| Processos | `POST/PUT/GET /api/cases…`, andamentos | ✔ todos | ✔ só os seus (`owner_id`) | ✘ | ✘ | ✘ (portal: só compartilhados) |
| Tarefas/prazos | `/api/tasks…` | ✔ | ✔ | ✘ | ✘ | ✘ |
| Documentos | upload/versão/compartilhar | ✔ | ✔ | ✘ | ✘ | ✘ |
| Download de documento | `GET /api/documents/{id}/download` | ✔ | ✔ | ✘ | ✘ | ✔ (compartilhados) |
| Clientes | criar/editar | ✔ | ✔ | ✔ | ✘ | ✘ |
| Ficha do cliente | `GET /api/clients/{id}` | ✔ | ✔ | ✔ | ✘ | ✘ |
| Convite/revogar portal | `/api/clients/{id}/invite|revoke` | ✔ | ✘ | ✘ | ✘ | ✘ |
| Equipe | `/api/team…` | ✔ | ✘ | ✘ | ✘ | ✘ |
| Contratos | ativar/publicar | ✔ | ✘ | ✘ (criar: ver B) | ✘ | ✘ |
| Cobrança Asaas / NFS-e | `/api/invoices/{id}/cobranca|nota` | ✔ | ✘ | ✔ | ✘ | ✘ |
| Recebimentos, estornos, despesas | `Operations.java:206-275` | sem checagem visível em parte dos métodos | ? | ✔ | ? | ? |
| Horas | lançar/cronômetro | sem checagem visível | ? | ? | ? | ? |
| Faturar horas | `/api/horas/faturar` | ✔ | ✘ | ✔ | ✘ | ✘ |
| Intimações | listar/tratar/vincular/prazo | sem checagem visível em parte dos métodos | ? | ? | ? | ? |
| Monitores OAB, feriados | `/api/intimacoes/monitores`, `/api/feriados` | ✔ | ✘ | ✘ | ✘ | ✘ |
| Modelos | `/api/modelos…` | ✔ | ✔ (ver B) | ? | ? | ? |
| Leads/atendimento | `/api/leads…`, `/api/support/{id}` | ✔ | ✔ | ✘ | ✘ | ✘ |
| Editorial | `/api/editorial/…` | ✔ | ✘ | ✘ | ✔ | ✘ |
| Portal | `GET /api/portal`, `/api/portal/requests` | ✘ | ✘ | ✘ | ✘ | ✔ |
| Públicos | `/api/public/**`, `/api/site/leads`, `/api/activate`, `/api/health` | sem login | | | | |

## 5. Fluxos principais encontrados
1. **Entrada de cliente:** lead (site ou manual) → interações → conversão em cliente → convite para o portal.
2. **Processo:** cliente → processo (com número CNJ opcional e único) → partes → andamentos (internos ou visíveis no portal) → tarefas/prazos/audiências → conclusão → status do processo.
3. **Prazos:** monitor de OAB → DJEN traz a intimação → vínculo automático pelo CNJ (ou manual) → andamento + tarefa "Analisar intimação" → advogado informa o prazo (úteis/corridos) → vencimento calculado vai para a agenda → resumo diário por e-mail e avisos.
4. **Documentos:** upload no processo → versões → compartilhar com o cliente → download no portal; geração por modelo; PDF do processo; assinatura A1.
5. **Financeiro:** contrato → assinatura (ZapSign ou manual) → ativação → parcelas → cobrança (Asaas ou link) → baixa manual ou por webhook → estorno justificado → NFS-e; despesas e custas; horas → faturamento.
6. **Portal do cliente:** convite → ativação com senha → ver processos/andamentos/documentos compartilhados, parcelas e recibos → abrir solicitação.
7. **Editorial:** artigos e conteúdo institucional publicados num feed consumido pelo site.

## 6. Build, testes, lint e dependências (resultado real)

| Verificação | Resultado | Evidência |
|---|---|---|
| `mvn -B verify` (container maven:3.9-temurin-21) | **BUILD SUCCESS** | `auditoria/evidencias/mvn-verify.log` |
| Testes | **12 testes, 0 falhas** (SegurancaTest 3, MailTest 5, IntegracoesTest 4) | idem |
| Cobertura dos fluxos críticos | **Nenhum teste** de prazos (`Deadlines`), permissões, financeiro, documentos ou portal | `src/test/java` |
| Lint / formatação | Não há ferramenta configurada (nem Checkstyle/SpotBugs no Java, nem ESLint no `app.js`) | `pom.xml` |
| Verificação de dependências | Não há plugin de análise (OWASP Dependency-Check etc.). Versões analisadas pela frente B | `pom.xml` |
| Subida do ambiente de auditoria | ok: `/api/health` → `{"status":"ok"}`, Flyway aplicou V1–V12 | `auditoria/evidencias/compose-up.log` |
