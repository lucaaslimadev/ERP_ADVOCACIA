# Plano técnico do ERP jurídico RP Caconde

## Arquitetura e decisões

O código inicial já usa Java 21, Spring Boot, Spring Security, JDBC, PostgreSQL, Flyway e Docker Compose. O ERP é um monólito com banco exclusivo por escritório. Em cada implantação, as credenciais, volumes, domínio e identidade são próprios. As migrações existentes e os dados do escritório piloto serão preservados. A preferência por MySQL e React/TypeScript do prompt fica registrada como diferença de stack. As mudanças desta etapa usam componentes e rotas existentes para preservar o fluxo em operação.

O site Next.js e o ERP mantêm aplicações, bancos e sessões separados. O Next.js encaminha solicitações de contato ao ERP servidor a servidor, com segredo compartilhado e identificador idempotente. O site lê somente artigos publicados e encaminha o cliente ao portal autenticado do ERP. A integração é opcional por configuração; nenhum aplicativo recebe acesso direto ao banco do outro.

## Dados, módulos e limites de acesso

| Área | Entidades e relações | Entradas e autorização |
|---|---|---|
| Cadastro | Cliente, responsável, contatos, partes e vínculos com processos, contratos, agenda e atendimentos | ERP / Clientes. Administração e responsáveis autorizados. Portal lê apenas o cliente da sessão. |
| Comercial | Oportunidade, atendimento, responsável e cliente convertido. O identificador do formulário é único. | ERP / Interessados. Administração e jurídico conforme atribuição. Recepção do site por autenticação servidor a servidor. |
| Jurídico | Caso, cliente, proprietário, status, andamentos, compromissos, documentos e versões. | ERP / Processos e Agenda. Administração e responsável. Portal exige relação com o cliente e liberação expressa. |
| Contratos e financeiro | Contrato, anexos, parcelas, despesas, baixas, estornos, aprovações. Geração de parcelas atômica na ativação autorizada. | ERP / Contratos e Financeiro. Administração e financeiro; isolamento entre operações internas e instruções publicadas. |
| Portal | Conta vinculada ao cliente, convites, solicitações, documentos autorizados. | /portal/. Sessão ligada ao cliente. As informações publicadas são selecionadas no servidor. |
| Conteúdo | Artigo, publicação e rascunho. | /editorial para administração/editor. API pública somente com os artigos publicados. |
| Trabalho assíncrono | Outbox, chave única de ocorrência, fila de trabalho, tentativas e estado. | Alterações e eventos na mesma transação. Worker com bloqueio de fila e processamento repetível. |
| Controle gerencial | Dashboard, busca, auditoria, notificações, relatórios e recuperação. | Permissões aplicadas nas consultas e nas ações. Exportação não concede acesso adicional. |

## Sequência de implementação

1. Subir os dois repositórios localmente e integrar formulário, artigos e entrada do portal. Validar o comportamento sem integração e preservar o portal legado quando configurado separadamente.
2. Integrar interessados, fila de triagem, atendimentos, conversão e ficha do cliente. Usar transações e restrições do banco para garantir reenvio e conversão repetíveis.
3. Acrescentar solicitação autenticada pelo cliente e acompanhamento interno. Processar alertas no próprio ERP, com limites por destinatário.
4. Evoluir contratos, publicações explícitas, agenda, documentos, financeiro e relatórios na ordem do prompt. Consolidar telas reutilizáveis, filtros e consultas paginadas.
5. Verificar permissões, concorrência, migração com dados anteriores, disponibilidade local em Docker e implantação em HTTPS. Homologar com dados fictícios isolados; produção exige política de backup, restauração e segurança verificada.

Manter a matriz de cobertura por seção com os resultados efetivamente validados. O escopo exclui integrações externas, automação judicial, APIs bancárias, assinatura por terceiros e IA.
