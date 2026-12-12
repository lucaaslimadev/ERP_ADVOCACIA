# Frente B: segurança e LGPD

Ambiente: somente `http://localhost:14201` (projeto docker `erp-auditoria`). Data: 12/12/2026.
Contas de teste criadas para esta frente: `seg.jura` e `seg.jurb` (JURIDICO), `seg.fin` (FINANCEIRO), `seg.edi` (EDITOR), além de `seg.clientea` e `seg.clienteb` (CLIENTE, ativados por convite). As senhas ficaram fora do repositório. Dados criados: clientes 1009/1010/1011, processos 2006 (A), 2007 (B) e 2014 (cargas XSS), documentos 3 a 6, contratos 1003/1004/1007, monitor de OAB 2 (de `seg.jura`).
Evidências: `auditoria/evidencias/seguranca/` (scripts `*.py` reexecutáveis, saídas `*.txt`, `matrix.json`).

## Resumo por severidade

| # | Achado | Severidade | Status |
|---|---|---|---|
| B1 | Importação de intimações pelo navegador aceita dados forjados pelo cliente: dá para "reservar" o id DJEN (a intimação real é descartada em silêncio), marcar intimações de outros advogados como canceladas e criar intimações falsas em processo alheio | **Crítica** | Confirmado |
| B2 | Um JURIDICO trata ou descarta intimação vinculada a processo de outro advogado e conclui a tarefa "Analisar intimação" dele | **Crítica** | Confirmado |
| B3 | `/api/conflitos` mostra a qualquer JURIDICO os clientes, as partes e o título dos processos de outros advogados | Alta | Confirmado |
| B4 | `POST /api/support/{id}/whatsapp` não confere a quem pertence o atendimento: qualquer JURIDICO responde ao cliente de outro advogado | Alta | Confirmado no código (WhatsApp desligado no ambiente) |
| B5 | `POST /api/assinaturas/{id}/atualizar` não confere a quem pertence o pedido: devolve signatários e `sign_url` de qualquer pedido de assinatura | Alta | Confirmado no código (ZapSign desligado no ambiente) |
| B6 | Enumeração de usuários no login (pelo tempo de resposta e pela mensagem de bloqueio) e bloqueio de contas alheias de propósito | Média | Confirmado |
| B7 | Trilha de auditoria incompleta (feriados, logins, downloads, importações; sem IP, sem antes/depois, apagável) | Média | Confirmado |
| B8 | LGPD: não há exclusão nem anonimização de titular; documentos sem criptografia em repouso; retenção indefinida | Média | Confirmado |
| B9 | Faltam CSP e HSTS; `COOKIE_SECURE` vem `false` por padrão | Baixa | Confirmado |
| B10 | Ativar o 2FA não pede a senha (com a sessão sequestrada dá para prender a conta) | Baixa | Confirmado no código |
| B11 | Senha padrão do banco no `application.properties` (e no histórico do git) | Baixa | Confirmado |
| B12 | Dependências: PDFBox 3.0.4 e BouncyCastle 1.79 desatualizadas | Baixa | Suspeita (não varri CVEs com ferramenta) |
| B13 | Artigos do editorial guardam e devolvem HTML cru na API pública (o risco depende do site que consome) | Baixa | Suspeita |
| B14 | `GET /api/modelos/{id}/gerar` com `contractId` expõe ao JURIDICO valores de contrato do próprio cliente | Baixa | Confirmado no código |

Pontos que **passaram**: autorização por perfil e IDOR em todos os endpoints testados (matriz abaixo), download de documento (só ADMIN, dono do processo ou cliente com processo e documento compartilhados), portal limitado ao próprio `client_id`, CSRF (403 sem token), sem CORS, SQL sempre parametrizado, XSS refletido e armazenado não executou em nenhuma tela testada, upload servido como `application/octet-stream` + `attachment` + `nosniff`, bcrypt, `session_version` (troca de senha derruba as outras sessões), logout invalida a sessão, convite de uso único (o reuso dá 404), token de convite e de reset com 256 bits e só o hash guardado, webhooks do Asaas, da ZapSign e do WhatsApp **fechados** quando o token está vazio, logs sem dados pessoais.

---

## B1. Importação de intimações pelo navegador confia no conteúdo enviado pelo cliente (Crítica, Confirmado)

**Evidência (código):** `Notices.java:160-171` (`/api/intimacoes/monitores/{id}/importacao`) recebe `items` em JSON e chama `importItems` (`Notices.java:246-289`). Esse método:
- grava com `on conflict (djen_id) do update set cancelled = court_notices.cancelled or excluded.cancelled` e, se o id já existe, faz `continue` (`:273`, `:280`). Quem gravar um `djen_id` primeiro fixa o conteúdo (tipo, datas, CNJ, texto). A intimação verdadeira que chegar depois é ignorada, e qualquer lote consegue marcar como cancelada uma intimação já existente, de qualquer monitor;
- vincula automaticamente a **qualquer** processo com o mesmo CNJ (`:282-285`), sem conferir se o processo é de quem importa, e cria andamento, a tarefa "Analisar intimação" e o e-mail ao dono (`attach`, `:292-315`).

**Reprodução (API):** `evidencias/seguranca/squat.py`, `notices.py`, saídas `squat.txt`, `notices.txt` e `court_notices-db.txt`.
1. `seg.jura` (JURIDICO, monitor 2) envia o item `{"id":991234600, "numero_processo":"...", "data_disponibilizacao": hoje-40, "tipoComunicacao":"Edital", "ativo":false}` → `imported:1`.
2. Chega a intimação "real" com o mesmo id (simulada com o ADMIN pelo monitor 1, texto "prazo de 5 dias") → `imported:0`. No banco fica a versão falsa: `Edital | 2026-11-02 | cancelled=t`, sem vínculo. A real nunca entra.
3. `seg.jura` envia `{"id":990000002, "ativo":false}` (intimação 5002, de outro monitor e que ele nem enxerga) → no banco passa a `cancelled=true`, e a tela mostra "Cancelada no DJEN" (`app.js:840`).
4. `seg.jura` envia um item com o CNJ do processo 2007 (de `seg.jurb`) → `linked:1`. O processo de B ganha andamento e tarefa falsos, e A passa a ver a intimação com `case_title` "SEG Processo sigiloso B".

**Impacto:** é o pior cenário possível. Uma intimação verdadeira pode nunca aparecer, ou aparecer com data e tipo errados (prazo calculado errado), ou marcada como cancelada, o que induz a ignorá-la. Basta um advogado mal-intencionado, uma extensão de navegador comprometida ou um XSS futuro. Os ids do DJEN são sequenciais, então dá para adivinhá-los.
**Correção:** não confiar no navegador. O servidor deve consultar o DJEN ele mesmo (ou o navegador manda só os ids e o servidor revalida na API oficial). No conflito de `djen_id`, nunca ignorar em silêncio: comparar o conteúdo e alertar. Aceitar só itens em que a OAB do monitor aparece em `destinatarioadvogados`. O vínculo automático só deve acontecer com processo do dono do monitor (ou ir para fila do ADMIN). Cancelamento só pela fonte oficial. **Esforço:** M.

## B2. JURIDICO trata ou descarta intimação de processo alheio (Crítica, Confirmado)

**Evidência:** `Notices.java:415-425`. O filtro é `m.account_id=? or c.owner_id=?`, ou seja, basta a intimação ter vindo do monitor do usuário, mesmo vinculada a processo de outro advogado. `handle` (`:340-367`) conclui a `review_task_id` (tarefa no processo do outro) e muda o status para Descartada/Tratada.
**Reprodução:** `notices.txt`. Depois do passo 4 de B1, `seg.jura` chama `PUT /api/intimacoes/5005/tratamento {"action":"descartar"}` → 200. A tarefa "Analisar intimação do DJEN" do processo 2007 (de B) fica concluída (`completed_at` preenchido), e `pending_notices` de B não conta mais essa intimação.
**Impacto:** a intimação some do contador e da agenda do advogado responsável. Isso também acontece sem má-fé: quando a OAB de um colega aparece na intimação de um processo de outro, o colega pode "dar ciência" e esconder o prazo do responsável.
**Correção:** descartar ou tratar intimação vinculada exige ser dono do processo (ou ADMIN). Avisar o responsável quando outro usuário tratar. Nunca concluir automaticamente a tarefa de outro dono. **Esforço:** P.

## B3. Busca de conflito vaza a carteira de outros advogados (Alta, Confirmado)

**Evidência:** `People.java:152-191` faz consultas sem filtro de dono. `addParty` também devolve `clientMatches` globais (`:193-198`).
**Reprodução:** `seg.jura`: `GET /api/conflitos?termo=SEG Parte` devolve `{"relation":"Parte contrária","case_id":2007,"case_title":"SEG Processo sigiloso B","detail":"Cliente do processo: SEG Cliente B"}`. `termo=SEG Cliente` devolve o cliente de B. `termo=SEG Lead` devolve o lead de B (veja `notices.txt` e a saída do script).
**Impacto:** quebra o sigilo entre advogados (quem é cliente de quem, contra quem litiga, título do processo), que é justamente a regra que `accessibleCase` protege no resto do sistema.
**Correção:** para quem não é ADMIN, devolver só "há ocorrência" e a relação (cliente ou parte contrária), sem `case_title`, nome do cliente nem ids. Registrar a consulta na auditoria. **Esforço:** P.

## B4. Resposta por WhatsApp a atendimento de qualquer cliente (Alta, Confirmado no código)

**Evidência:** `WhatsApp.java:218-238` só faz `require("ADMIN","JURIDICO")`, sem `requireClient` (compare com `Intake.java:195-200`, que confere). A mensagem vai ao telefone do cliente e marca a solicitação como "Respondida".
**Não testado na API:** o WhatsApp está desligado no ambiente (a chamada para em "O WhatsApp ainda não foi configurado"). Não configurei, conforme as regras.
**Impacto:** um advogado fala em nome do escritório com o cliente de outro e encerra o atendimento dele.
**Correção:** chamar a mesma checagem de `Intake.requireClient` com o `client_id` da solicitação. **Esforço:** P.

## B5. Atualizar pedido de assinatura de qualquer id (Alta, Confirmado no código)

**Evidência:** `ESign.java:147-155`. `require("ADMIN","JURIDICO","FINANCEIRO")` e depois `request(id)` devolve `signers` com `sign_url`, e-mail e nome. Não há filtro por processo, contrato ou dono.
**Não testado:** ZapSign desligada (a chamada para em "Envio sem identificação").
**Impacto:** com o `sign_url`, o usuário consegue abrir o link de assinatura do cliente de outro advogado (o modo `assinaturaTela` não autentica). Isso vaza dados de contratos para o perfil JURIDICO.
**Correção:** contrato → só ADMIN/FINANCEIRO. Documento → `accessibleCase` do processo do documento. Não devolver `sign_url` a quem não criou o pedido. **Esforço:** P.

## B6. Enumeração de usuários e bloqueio de contas alheias (Média, Confirmado)

**Evidência:** `Accounts.java:227-249`. Conta inexistente sai antes do bcrypt. A mensagem "Acesso bloqueado" só aparece para contas que existem (`:237`). `fail()` bloqueia por e-mail, sem limite por IP.
**Reprodução (`auth.txt`):** tempo de resposta de 0,004 s (inexistente) contra 0,063 s (existente). Depois de 6 erros, `seg.jurb` recebe "Acesso bloqueado por 15 minutos", até com a senha certa. Um e-mail inexistente continua recebendo "Confira o usuário e a senha".
**Impacto:** dá para descobrir quais e-mails são da equipe ou de clientes e travar um advogado às vésperas de um prazo, repetindo isso a cada 15 minutos. O `ADMIN_LOGIN_ALIAS` atenua só para o admin.
**Correção:** rodar bcrypt contra um hash fictício quando a conta não existir, usar a mesma mensagem genérica no bloqueio, limitar tentativas por IP (Bucket4j ou no nginx) e usar atraso progressivo em vez de bloqueio rígido, ou desbloquear por e-mail. **Esforço:** P/M.

## B7. Trilha de auditoria incompleta (Média, Confirmado)

**Evidência:** `Store.java:67-70` grava só ator, ação, entidade e id. As ações registradas no ambiente estão em `audit-acoes.txt`. Ficam **sem** registro: inclusão e exclusão de feriado (`Notices.java:385-401`, que **altera o cálculo de prazos**), importação e falha de intimações, login com sucesso ou falha, bloqueio, download e visualização de documentos e processos (`Documents.java:72`, `Operations.java:133`), consultas de conflito e de busca, alteração de avisos, início do 2FA. Não há IP, user-agent nem valores antes/depois (por exemplo, a data antiga de um prazo remarcado em `Operations.java:176-188`). O usuário do banco da aplicação consegue apagar linhas de `audit`.
**Impacto:** se um prazo for perdido, não dá para provar quem mudou um feriado, uma data ou descartou uma intimação, nem quem acessou um documento sigiloso (LGPD, art. 37: registro das operações).
**Correção:** auditar as ações acima com IP e diff. Tabela `audit` só com INSERT para o papel da aplicação (REVOKE UPDATE/DELETE) e cópia periódica para fora do banco. **Esforço:** M.

## B8. LGPD: exclusão, retenção e criptografia (Média, Confirmado)

- Não há endpoint nem rotina para excluir ou anonimizar cliente, lead ou mensagem de WhatsApp (nenhuma ocorrência de `delete from clients`/anonimização em `src/main`). Leads do site e do WhatsApp (`WhatsApp.java:312-322`) ficam para sempre. `consent_at` só existe para leads do site (`Site.java:43`).
- Os anexos ficam em `document_versions.payload` (bytea) sem criptografia na aplicação. O backup (`scripts/backup.mjs`) cifra o dump com AES-GCM e chave externa, o que é bom, mas não há rotação ou retenção automática nem teste periódico de restauração agendado (o `conferir` existe, mas é manual).
- O CPF, o RG e o endereço do cliente aparecem para o FINANCEIRO e para o JURIDICO responsável (aceitável por necessidade), mas não há registro de quem consultou (veja B7).
**Correção:** função de anonimização (mantendo o que a guarda legal exige: processos e notas fiscais), política de retenção para leads não convertidos (por exemplo, 12 meses), criptografia do volume ou do bytea (pgcrypto ou criptografia do disco do VPS), retenção e restauração de backup agendadas e documentadas. **Esforço:** M/G.

## B9. Cabeçalhos e cookie (Baixa, Confirmado)

`GET /` devolve `X-Content-Type-Options`, `X-Frame-Options: DENY` e `Cache-Control`, mas **não** traz `Content-Security-Policy` nem `Strict-Transport-Security` (`auth.txt`). `infra/homologacao/nginx-headers.conf` também não adiciona esses cabeçalhos. `application.properties`: `cookie.secure=${COOKIE_SECURE:false}`, SameSite=Lax e HttpOnly (bons). O cookie `XSRF-TOKEN` é legível por JS por projeto.
**Correção:** CSP restritiva (`default-src 'self'; img-src 'self' data:; object-src 'none'; frame-ancestors 'none'`), HSTS no nginx e `COOKIE_SECURE=true` como padrão de produção. **Esforço:** P.

## B10. Ativar 2FA sem reautenticação (Baixa, Confirmado no código)

`Accounts.java:76-98`: `inicio` e `ativar` não pedem a senha (só a desativação pede). Quem tiver a sessão sequestrada ativa o 2FA com o próprio aplicativo e o dono perde o acesso até o ADMIN redefinir. Não há proteção contra reuso do código TOTP dentro da janela. **Correção:** pedir a senha atual em `inicio` e guardar o último passo TOTP usado. **Esforço:** P.

## B11. Segredos no repositório (Baixa, Confirmado)

- Não há `.env` versionado (`.gitignore` cobre `/.env` e `/.env.*`). `.env.example` só tem nomes. Nenhum token real no `git log -p` (3 commits).
- `src/main/resources/application.properties:3` tem um valor padrão para a senha do banco (também no histórico). É usado se `DATABASE_PASSWORD` não for definido. O compose exige a variável, mas um `java -jar` sem ela usa a senha padrão. **Correção:** remover o padrão e falhar ao iniciar.
- `Datajud.java:58` tem uma chave padrão da API pública do CNJ (divulgada publicamente: não é segredo, só registro).
- `SegurancaTest.java:10` usa o vetor de teste da RFC (não é segredo).
**Esforço:** P.

## B12. Dependências (Baixa, Suspeita)

`pom.xml`: Spring Boot 3.5.16 (recente), `pdfbox 3.0.4`, `bcpkix-jdk18on 1.79`, `zxing 3.5.3`. O PDFBox e o BouncyCastle têm versões mais novas com correções de segurança (o BouncyCastle teve avisos de consumo excessivo de recursos em 2025). Não rodei OWASP Dependency-Check nem `mvn dependency:tree` (fiquei sem tempo nesta frente), então não afirmo que alguma CVE se aplica. **Correção:** atualizar para as versões atuais e colocar `dependency-check`/Dependabot no CI. **Esforço:** P.

## B13. HTML cru nos artigos (Baixa, Suspeita)

`Site.java:62-121` guarda `body` sem sanitizar e `/api/public/articles/{slug}` devolve esse HTML. No ERP, o editor mostra o texto escapado (testado: `<script>` não executou). Se o site público renderizar o `body` como HTML, um EDITOR (ou uma conta EDITOR invadida) injeta script no site. O site não está neste repositório e não foi testado. **Correção:** sanitizar no servidor (lista branca) ou deixar claro que o consumidor deve sanitizar. **Esforço:** P.

## B14. Gerar modelo com `contractId` (Baixa, Confirmado no código)

`Templates.java:110-115` busca o contrato só por `client_id`, então o JURIDICO responsável pelo cliente lê valores e parcelas que, no resto do sistema, só ADMIN/FINANCEIRO veem. **Correção:** exigir ADMIN/FINANCEIRO quando `contractId` vier preenchido, ou aceitar como regra de negócio. **Esforço:** P.

---

## Matriz perfil × endpoint (IDOR: recursos do advogado B / cliente B)

Saída completa: `evidencias/seguranca/matrix.txt` e `matrix.json` (script `matrix.py`). "jura" = outro JURIDICO (A) tentando os recursos de B. "cli" = cliente A tentando os de B. 404 = negado sem revelar a existência.

| Endpoint | JURIDICO A | FINANCEIRO | EDITOR | CLIENTE A | anônimo | Esperado |
|---|---|---|---|---|---|---|
| GET /api/work | 200 (só os dele) | 200 | 403 | 403 | 401 | ok |
| GET/PUT /api/cases/{B} | 404 | 403 | 403 | 403/404 | 401 | ok |
| POST /cases/{B}/updates, /tasks, /tasks/{B}/complete | 404 | 403 | 403 | 403 | 401 | ok |
| GET /documents/{B interno ou publicado}/download | 404 | 403 | 403 | 404 | 401 | ok |
| PUT /documents/{B}/sharing | 404 | 403 | 403 | 403 | 401 | ok |
| GET /clients/{B}, PUT /clients/{B}/whatsapp | 404 | 200 | 403 | 403 | 401 | ok (FIN vê todos por projeto) |
| POST /clients/{B}/interactions | 404 | 403 | 403 | 403 | 401 | ok |
| GET /leads/{B}, PUT /support/{B} | 404 | 403 | 403 | 403 | 401 | ok |
| receipts, link, cobranca, expenses, contracts/send | 403 | 200/400 | 403 | 403 | 401 | ok |
| GET /api/horas, PUT /horas/{B} | 200 (só os dele) / 400 | 200 / 403 | 403 | 403 | 401 | ok |
| GET /intimacoes, /modelos | 200 | 403 | 403 | 403 | 401 | ok |
| POST /modelos/1/gerar (cliente ou processo B) | 404 | 403 | 403 | 403 | 401 | ok |
| GET /search?q= | 200 (só os dele) | 200 | 403 | 403 | 401 | ok |
| **GET /conflitos** | **200 com dados de B** | 403 | 403 | 403 | 401 | **falha (B3)** |
| **PUT /intimacoes/{id}/tratamento (processo de B)** | **200** | 403 | 403 | 403 | 401 | **falha (B2)** |
| **POST /intimacoes/monitores/{próprio}/importacao** | **afeta B e qualquer intimação** | 403 | 403 | 403 | 401 | **falha (B1)** |
| GET /assinaturas?caseId=B | 404 | 403 | 403 | 403 | 401 | ok |
| POST /assinaturas/{id}/atualizar | (código: permitido para qualquer id) | idem | 403 | 403 | 401 | **falha (B5)** |
| POST /support/{id}/whatsapp | (código: permitido para qualquer id) | 403 | 403 | 403 | 401 | **falha (B4)** |
| GET /portal | 403 | 403 | 403 | 200 (só os dele) | 401 | ok |
| GET /editorial/articles | 403 | 403 | 200 | 403 | 401 | ok |
| GET /whatsapp/mensagens, POST /team | 403 | 403 | 403 | 403 | 401 | ok |

XSS: gravei cargas `"><img src=x onerror=...>` em nome, telefone e observações de cliente, título e notas de processo, andamento, tarefa, parte, atendimento, lead, horas, contrato, despesa, artigo, solicitação do portal, nome de arquivo e campos de intimação (tribunal, órgão, texto, destinatário, `link: javascript:`). Abri todas as telas como JURIDICO, FINANCEIRO, EDITOR e CLIENTE no navegador. Nenhuma carga executou (`window.__xss` vazio), todas apareceram como texto escapado (`app.js:39`, função `e`), e o `link` com `javascript:` foi descartado (`Notices.java:457-460`). Script: `xss.py`. Não cobri o painel da equipe do ADMIN nem os modais de cobrança (tabela `table()` em `app.js:57` insere células cruas, então o escape depende de cada chamada: risco de regressão).

## O que não foi testado e por quê
- WhatsApp, ZapSign, Asaas e e-mail desligados: B4 e B5 e o reset de senha (devolve 503 sem SMTP) ficaram só na análise de código. Os webhooks com token vazio devolvem 401 (`Billing.java:219`, `ESign.java:171`, `WhatsApp.java:254`). Com o token configurado, o ZapSign baixa `signed_file` de qualquer URL sem restringir o host (`JsonHttp.java:44-56`, SSRF possível só para quem tiver o token, Baixa).
- Scanner de dependências e `mvn dependency:tree`: não rodados.
- Site público (consumidor de `/api/public/*` e `/api/site/leads`): fora do repositório.

## Dados criados no banco de auditoria
Usuários `seg.*`, clientes 1009-1011, processos 2006, 2007 e 2014, contratos 1003, 1004 e 1007, monitor de OAB 2, intimações com djen_id 991234571, 991234599 e 991234600. Também ficou alterada a intimação 5002 (`cancelled=true`) e foram gravados um recebimento de teste (parcela 12008) e um link de cobrança (parcela 12009) pelo FINANCEIRO na matriz.
