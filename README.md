# ERP Danilo Carreira Advogados

Aplicação dedicada ao escritório, com painel operacional, área do cliente instalável e painel editorial independente. Java 21, Spring Boot, PostgreSQL, Flyway e Docker Compose.

Este repositório contém o ERP e pode ser executado sozinho. O site institucional fica no repositório [Site_DaniloCarreira](https://github.com/lucaaslimadev/Site_DaniloCarreira).

## Executar

1. Copie `.env.example` para `.env`, informe o e-mail inicial e defina senhas fortes para o banco e a administração. A senha administrativa precisa ter 12 caracteres ou mais, com limite de 72 bytes.
2. Execute `docker compose -p carreira-juridico up -d --build`.
3. Abra [ERP](http://localhost:4201) e entre com a conta administrativa configurada. Abra [portal do cliente](http://localhost:4201/portal/) ou [painel editorial](http://localhost:4201/editorial) conforme o perfil.

O primeiro admin é criado no banco inicial. Configure `ADMIN_LOGIN_ALIAS` se quiser usar um nome de usuário em vez do e-mail no login administrativo. Alterar o arquivo `.env` depois da criação do usuário não redefine a conta. Projetos Compose com nomes diferentes usam volumes separados.

### Preparar a apresentação

Use um banco vazio e descartável. Rode somente depois de a aplicação inicializar:

```sh
docker compose -p carreira-juridico exec -T db psql -v ON_ERROR_STOP=1 -U carreira -d carreira < scripts/dados-apresentacao.sql
```

1. Em **Visão geral**, abra os compromissos. Em **Processos**, abra *Revisão de contrato de locação* e registre um andamento para o portal.
2. Em **Financeiro**, abra uma parcela de Marina de Almeida e registre uma baixa parcial por Pix. O histórico admite estorno justificado.
3. Em **Contratos**, abra os honorários de Marina e confira a visibilidade do contrato. Em **Clientes**, gere o convite de Marina e abra em uma janela privada ou em outro navegador. Crie uma senha e confira o processo e o saldo. No celular, abra a URL HTTPS da instância e adicione o portal à tela inicial.
4. No **Painel editorial**, edite o artigo em rascunho e publique no feed. O site atual ainda precisa consumir esse feed.

## Site institucional local

Para rodar o site localmente, use um checkout de [Site_DaniloCarreira](https://github.com/lucaaslimadev/Site_DaniloCarreira) que inclua a integração com o ERP. O site Next.js normalmente roda em [localhost:4203](http://localhost:4203) e usa um banco separado.

1. No checkout do site, configure seu PostgreSQL e preencha o `.env` com `DATABASE_URL`, `NEXTAUTH_SECRET`, `NEXTAUTH_URL`, `NEXT_PUBLIC_SITE_URL`, `ERP_API_URL=http://localhost:4201` e `ERP_PORTAL_URL=http://localhost:4201/portal/`.
2. Configure `ERP_SITE_TOKEN` no site e `SITE_TOKEN` no ERP com o mesmo segredo de no mínimo 32 caracteres. Os segredos ficam no servidor.
3. No checkout institucional, rode `npm ci`, `npx prisma migrate deploy` e `npm run dev -- --hostname 127.0.0.1 --port 4203`. No ERP, rode `docker compose -p carreira-juridico up -d --build`.
4. Para validar a comunicação em banco de desenvolvimento, execute `node scripts/verificar-integracao.mjs --dados-de-teste` na pasta do ERP. O teste cria dados fictícios e restaura o conteúdo institucional ao terminar.

### Contratos da integração

- `POST /api/site/leads` recebe `externalId`, `name`, `email`, `phone`, `source`, `area`, `message`, `requestedService` e `consent`. O site valida o formulário e o ERP registra oportunidade e evento na mesma transação.
- `GET /api/public/articles` e `GET /api/public/articles/{slug}` expõem somente conteúdo publicado. `GET /api/public/site` expõe os campos institucionais selecionados. O site exibe o texto como texto simples.
- A rota `/portal` do site aponta ao portal autenticado do ERP. Convites do ERP não migraram contas nem dados do portal legado. O código legado de consultas DataJud fica inativo por padrão. A migração exige liberar expressamente os contratos já cadastrados para que suas parcelas voltem a aparecer no portal.
- A equipe registra pagamentos no ERP ou configura uma instrução/link externo. Integrações bancárias, judiciais e de assinatura de terceiros estão fora desta etapa.

## Intimações do DJEN

O menu **Intimações** monitora o DJEN (Diário de Justiça Eletrônico Nacional, API pública e gratuita do CNJ) pelas OABs cadastradas. Cada comunicação nova é gravada uma única vez. Quando o número CNJ coincide com um processo do ERP, o sistema registra um andamento interno e cria a tarefa "Analisar intimação" na agenda. As demais aguardam vínculo manual.

- **Datas:** publicação no 1º dia útil após a disponibilização; o prazo começa no 1º dia útil seguinte (Lei 11.419/2006, art. 4º). Ao tratar a intimação, o advogado informa o prazo em dias úteis ou corridos e o ERP lança o vencimento na agenda. O cálculo desconta fins de semana, feriados nacionais, Carnaval, Sexta-feira Santa, Corpus Christi, o recesso de 20/12 a 20/01 (CPC art. 220) e os feriados cadastrados na tela. A Quarta-feira de Cinzas, de expediente reduzido, conta no meio do prazo mas não é usada como primeiro nem último dia (CPC art. 224 §1º). É uma estimativa: a conferência é do advogado.
- **Busca:** o servidor consulta às 7h, 12h e 18h (`DJEN_AGENDADO`, `DJEN_CRON`). O DJEN só atende IPs do Brasil, por isso o navegador da equipe também busca ao abrir o ERP (no máximo a cada 3 horas) e pelo botão **Buscar agora**. Em servidor fora do país, use `DJEN_AGENDADO=false`.

## Andamentos pelo DataJud

Cada processo com número CNJ é consultado na API pública do DataJud (CNJ) toda madrugada (`DATAJUD_AGENDADO`, `DATAJUD_CRON`, lote de `DATAJUD_LOTE` processos) e pelo botão **Atualizar pelo DataJud** na tela do processo. As movimentações novas viram um andamento interno. A base do CNJ atrasa de dias a semanas e às vezes responde com lentidão (HTTP 429/504): serve como histórico; os prazos vêm do DJEN. A chave pública padrão pode ser trocada por `DATAJUD_API_KEY`.

## E-mail do escritório

Com `MAIL_SMTP_*` configurado, o ERP envia de segunda a sexta às 7h (`MAIL_RESUMO_CRON`) um resumo com compromissos atrasados, de hoje e dos próximos dias, intimações pendentes, andamentos do DataJud e e-mails de tribunais. Também avisa o responsável quando chega intimação nova e manda o link de nova senha. Os envios passam por uma fila com novas tentativas (`mail_outbox`). Cada pessoa liga ou desliga os avisos em **Minha conta**.

Com `MAIL_IMAP_*` configurado, o ERP lê a caixa a cada 5 minutos em modo somente leitura (não apaga nem marca como lido). E-mails com número CNJ válido aparecem em **Intimações → E-mails dos tribunais**; se o número bate com um processo, viram andamento e, quando o assunto indica intimação, citação ou audiência, uma tarefa de conferência. A primeira leitura cobre os últimos 7 dias.

Para testar no PC sem servidor real (cópia local, pasta dev ao lado de erp): `dev\servidor-email-teste.ps1` sobe SMTP 3525 e IMAP 3643 locais e `dev\email.env` aponta o ERP para eles.

## Cadastro, partes e conflito de interesses

O cliente tem cadastro de pessoa física ou jurídica, com CPF/CNPJ validado, RG, nascimento, estado civil, profissão, representante legal e endereço (o CEP preenche a rua pelo ViaCEP). O processo registra as partes (parte contrária, terceiros, testemunhas). **Clientes → Verificar conflito** procura nome ou CPF/CNPJ entre clientes, partes e interessados e avisa quando a pessoa já é parte contrária. Cadastrar como parte contrária alguém que já é cliente também gera alerta.

## Modelos de documentos

**Modelos** guarda procuração, contrato de honorários, declaração de hipossuficiência e outros textos com campos `{{cliente.qualificacao}}`, `{{processo.numero}}`, `{{advogado.oab}}` etc. Na ficha do cliente ou no processo, **Gerar documento** preenche o modelo, mostra o texto para revisão e permite imprimir/salvar PDF, baixar em Word ou salvar no processo. Campos sem dado aparecem como `[PREENCHER]`. A OAB vem do cadastro de OABs monitoradas e os dados do escritório ficam na mesma tela.

## Agenda

**Prazos e agenda** abre em calendário mensal (prazo, audiência, tarefa, atrasado e concluído com cores próprias) ou em lista. Os compromissos têm horário e local ou link e podem ser remarcados.

## Segurança de acesso

- Depois de 5 senhas erradas a conta fica bloqueada por 15 minutos; a administração pode desbloquear em **Equipe e acessos**.
- **Minha conta** permite trocar a senha e ativar a verificação em duas etapas (código de 6 dígitos do Google Authenticator, Microsoft Authenticator ou Authy). Se alguém perder o celular, a administração usa **Redefinir 2 etapas**.
- **Esqueci minha senha** na entrada envia um link de uso único, válido por 1 hora (precisa do e-mail configurado). Trocar ou redefinir a senha encerra as sessões abertas.

## Controle de horas

- **Controle de horas** no menu: cronômetro (aparece no topo da tela enquanto roda, um por pessoa) e lançamento manual por processo ou cliente, com indicação de faturável.
- A administração define o **valor da hora** de cada pessoa em **Equipe e acessos**. O valor vale para os lançamentos ainda não cobrados.
- **Faturar** (administração e financeiro) junta as horas faturáveis de um cliente num contrato de horas já aprovado, com uma parcela no financeiro, que pode virar boleto/Pix.

## Boleto, Pix e nota fiscal (Asaas)

- Com `ASAAS_API_KEY`, a parcela ganha **Gerar boleto e Pix** (e o contrato, **Gerar boletos e Pix das parcelas**). Uma cobrança só serve para boleto e Pix; o cliente escolhe. O link aparece no portal do cliente.
- O webhook `/api/public/webhooks/asaas` (cabeçalho `asaas-access-token` igual a `ASAAS_WEBHOOK_TOKEN`; eventos de cobrança e de nota fiscal) dá baixa automática, sem duplicar, e registra estornos.
- **Emitir nota fiscal** gera a NFS-e pelo Asaas com `NFSE_SERVICO_CODIGO` (código do serviço na prefeitura de Botucatu, cadastrada no painel do Asaas). `NFSE_AUTOMATICA=true` emite sozinho ao receber.
- O cliente precisa ter CPF ou CNPJ cadastrado.

## Assinatura eletrônica (ZapSign)

- Com `ZAPSIGN_API_TOKEN`, o contrato em rascunho tem **Enviar para assinatura eletrônica**, e todo documento gerado pelos modelos dentro de um processo também. O texto vira PDF e vai para o cliente (e-mail e link para copiar e mandar no WhatsApp), com a assinatura do advogado opcional.
- Webhook `/api/public/webhooks/zapsign` com o cabeçalho `X-Webhook-Token` igual a `ZAPSIGN_WEBHOOK_TOKEN` (configure o cabeçalho no painel da ZapSign). Quando todos assinam, o contrato passa a **Assinado** e o PDF assinado fica no contrato e no processo. **Atualizar situação** consulta a ZapSign se o aviso não chegar.

## WhatsApp (API oficial da Meta)

- Só envia a clientes com **Ativar avisos no WhatsApp** na ficha (autorização exigida pela Meta e pela LGPD).
- Avisos automáticos com modelos aprovados na Meta (categoria utilidade, idioma pt_BR):
  - `lembrete_audiencia`: {{1}} nome, {{2}} data, {{3}} horário, {{4}} local. Enviado às 8h do dia anterior.
  - `lembrete_parcela`: {{1}} nome, {{2}} valor, {{3}} vencimento, {{4}} link de pagamento. Três dias antes e no dia.
  - `novidade_processo`: {{1}} nome, {{2}} processo. Quando a equipe compartilha um andamento (no máximo um por processo por dia).
- Mensagens recebidas (webhook `/api/public/webhooks/whatsapp`, verificado com `WHATSAPP_APP_SECRET`) viram atendimento do cliente ou oportunidade em **Interessados**. Dentro de 24 horas da última mensagem, **Responder pelo WhatsApp** envia texto livre.

## Protocolo e assinatura com certificado

- **Salvar como PDF no processo** transforma a peça gerada pelo modelo em PDF. **Assinar com certificado** assina o PDF com o certificado A1 (.pfx) do advogado, no padrão ICP-Brasil (PAdES), como nova versão. O certificado e a senha não ficam guardados.
- **Protocolar** (no processo com número CNJ) abre o portal certo (e-SAJ do TJSP, PJe dos TRTs, TRFs e TJMG), copia o número e lista os PDFs. O protocolo é feito no portal: os tribunais não oferecem API aberta para isso. Token A3 assina no próprio portal.

## Testar as integrações sem contas reais

`java dev\SimuladorIntegracoes.java` sobe na porta 3700 um simulador do Asaas, da ZapSign e da Meta, com painel em http://localhost:3700/ para pagar cobranças, assinar documentos e mandar mensagens de WhatsApp ao ERP. O `dev\integracoes.env` (carregado pelo `rodar.ps1`) aponta o ERP para ele.

## Backup e verificação

Os anexos são armazenados em PostgreSQL e acompanham o dump. Defina `ERP_BACKUP_KEY_FILE` com um caminho para a chave de 32 bytes em hexadecimal, fora do Git e do destino de cópias. Gere a chave uma única vez, com acesso restrito, e conserve uma cópia segura separada.

```sh
node scripts/backup.mjs backup /caminho/para/destino
node scripts/backup.mjs conferir /caminho/para/arquivo.dump.gcm
```

O primeiro comando gera um dump PostgreSQL comprimido com criptografia autenticada. O segundo confere a autenticação e restaura em um banco temporário independente do banco da aplicação. Em produção, configure agenda e retenção no host, mantenha cópias em destino externo e teste periodicamente a recuperação em ambiente separado.

## Implantação

Para homologação no VPS, use um projeto Compose e volume exclusivos. Publique pelo proxy HTTPS e ajuste `COOKIE_SECURE=true` e `PUBLIC_BASE_URL`. Configure também as URLs e o segredo no site. A instalação local não publica nada nos repositórios GitHub, VPS ou domínio de produção.

Os critérios, decisões e pendências detalhadas estão no [plano técnico](docs/PLANO-TECNICO.md) e na [matriz de acompanhamento](docs/ACOMPANHAMENTO.md).

## Referências de mercado

Astrea guiou o convite do portal e a separação entre honorários e permissões. Projuris ADV guiou o compartilhamento seletivo. ADVBOX e CPJ-3C serviram de referência para tarefas, distribuição de trabalho e controladoria. Legal One Firm e AdvPlan ajudaram a mapear cobrança integrada e conciliação. A amostra foi complementada por EasyJur e Themis.

[Astrea Portal](https://astrea.aurum.com.br/pt-BR/articles/8704725-conheca-o-app-portal-do-cliente-do-astrea) · [Astrea Financeiro](https://www.aurum.com.br/astrea/gestao-financeira/) · [Projuris ADV](https://www.projuris.com.br/blog/area-do-cliente-projuris-adv-software-juridico/) · [ADVBOX](https://advbox.com.br/software-juridico) · [CPJ-3C](https://preambulo.com.br/cpj-3c/) · [Legal One Firm](https://www.thomsonreuters.com.br/pt/produtos/legal-one-firm.html) · [AdvPlan](https://advplan.com.br/sobre) · [EasyJur](https://easyjur.com/easyjur-os/) · [Themis](https://www.aurum.com.br/themis/)

## Homologação no VPS da RP Caconde

Endereços, carga fictícia, resultados de validação e operação da implantação estão em [HOMOLOGACAO-VPS.md](docs/HOMOLOGACAO-VPS.md).
