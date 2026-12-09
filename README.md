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
