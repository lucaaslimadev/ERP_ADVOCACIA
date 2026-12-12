# Revisão de entrega do ERP jurídico · 12/12/2026

## Central de notificações da equipe · V19

O Docker local de auditoria em http://localhost:14201 já usa a V19. A porta 4201 continua na V12. Nenhum envio externo de push foi realizado.

- O sino fica no topo do ERP para Administração, Jurídico e Financeiro. A central tem contador, filtro, leitura individual ou em lote e links para o registro. O autor da alteração recebe a confirmação usual. As outras contas autorizadas recebem o aviso.
- Em **Sino → Preferências**, cada pessoa pode escolher as categorias para novos avisos e ativar push por dispositivo durante 90 dias. O navegador precisa oferecer Web Push e permitir notificações em contexto seguro. No celular, pode ser necessário instalar o ERP na tela inicial. O push é genérico. Para desativar em aparelho compartilhado, use as preferências antes de sair.
- A tela ativa consulta a central a cada oito segundos e pausa quando fica oculta ou após 15 minutos sem interação. O contador e os avisos mudam automaticamente. Uma tela com formulário aberto preserva o rascunho. Listagens filtradas podem exigir atualização.
- Prazos e audiências pendentes do dia geram lembretes a cada verificação de 15 minutos entre 7h e 23h45, horário de Brasília, com um lembrete por compromisso e data. Concluir ou remarcar marca o lembrete anterior como lido.
- Em **Processos → Abrir processo → Histórico**, o registro das alterações começa na V17. A comparação mostra campos de processos e compromissos. Anotações privadas e locais de audiência indicam alteração sem duplicar o conteúdo. O histórico independe das preferências. A visibilidade é reavaliada ao consultar.
- Os formulários de processo, substituição e compromisso enviam a revisão do registro. Versões antigas recebem HTTP 409 e o usuário pode copiar o rascunho ou descartá-lo para atualizar. A proteção depende do envio da revisão pelos consumidores da API. Não se aplica a todos os cadastros do ERP.
- O Financeiro recebe avisos de contratos, pagamentos e estornos. O Jurídico não recebe dados financeiros pela central. O portal do cliente e o editorial não exibem a caixa interna.

**Validação mais recente** — 80 testes Maven e 8 do coletor JS passaram. Repeti a migração V12 → V19 em cópia descartável com conferência de totais. No Chrome testei duas contas simultâneas, alerta automático, rascunho preservado, bloqueio de gravação concorrente, histórico, preferências e marcação de leitura. A central não extrapolou o diálogo em 320, 390, 768 e 1366 px. Na conta financeira abri o contrato e a parcela pelos avisos. Falta validar a entrega externa em aparelho físico, com consentimento e conexão HTTPS. As chaves de push e as inscrições ficam no banco, portanto a cópia de produção para testes deve ficar sem saída externa ou sem inscrições ativas.

## Atualização anterior após as correções locais

**Ambiente de validação em http://localhost:14201.** A porta 4201 continua com a versão anterior. Nenhum deploy externo foi feito. Manter em homologação até validar as integrações reais.

| Verificação | Resultado |
|---|---|
| Java 21, Maven verify e PostgreSQL 17 descartável | 76 aprovados, sem falhas ou testes ignorados |
| node --test scripts/testar-djen.mjs | 8 aprovados, incluídos no CI |
| Chrome com cinco perfis | 28 combinações de tela e perfil em 320, 390, 760, 761, 768, 820, 1024 e 1366 px, sem excesso horizontal do documento |
| Painel ADMIN, mesma massa de volume | /api/work passou de 9.994.890 para 3.533 caracteres. O painel traz seis tarefas e totais agregados |
| Cópia isolada do banco V12 | Migração para V16 com saúde OK. Conferidos totais de clientes, processos, tarefas, contas, versões de documentos e saldo em aberto |
| Backup do ambiente de auditoria | Arquivo criptografado autenticado e restaurado em banco temporário. Artefatos temporários descartados |
| Carga curta em cópia de auditoria com 512 MiB | Três rodadas de quatro downloads de 10 MB e seis consultas simultâneas. Pico do contêiner de aproximadamente 282 MiB. Não mede carga sustentada |

### Mudanças na operação

- Os coletores Java e navegador interrompem a coleta em caso de páginas incompletas, repetidas ou inconsistentes. Dividem buscas acima de 3.000 itens e recuperam intervalos antigos. Se um único dia exceder o limite, é necessária conferência manual. O navegador confirma cada subintervalo completo. A API ainda depende da origem dos dados do navegador.
- O DataJud usa a chave padrão quando a configuração está em branco. A validade externa da chave requer consulta real.
- Processos, clientes, parcelas, contratos e agenda em lista têm filtros e páginas de 50 linhas. O calendário usa 42 dias. Opções de clientes e processos são carregadas ao abrir os formulários e filtradas localmente. Despesas, interessados e atendimentos ainda podem crescer sem paginação dentro dos respectivos módulos.
- O Financeiro permite registrar baixa pela lista, revisar saldo e ajustar o valor parcial. A busca global inclui a carteira de substituição. A tabela larga pode rolar dentro do painel.
- Consumidores de /api/work devem informar view e, nas listas, usar page a partir de 1 e hasNext. Sem parâmetros, a rota entrega o painel. O verificador do repositório foi adaptado. Publicar frontend e backend juntos.
- A política de reinício do PostgreSQL local foi alinhada à do aplicativo no Compose. A configuração passa a valer na recriação do serviço. Não foi reiniciado o Docker do Mac.

### Fluxos verificados e pendências

Na base de auditoria usei dados fictícios. Adaptei temporariamente o ensaio para criar o interessado no CRM e consultar a API pública local em lugar do site. Passaram triagem, conversão, contrato com três parcelas, convite e ativação, atendimento do portal, publicação de contrato, prazo manual, isolamento entre clientes, versões de documentos, pagamento parcial, estorno, revogação de sessão e ciclo editorial pela API. O conteúdo institucional foi restaurado. Os registros fictícios permanecem na auditoria.

Ainda falta validar o site separado, a coleta real por OAB sem depender de login, DataJud, Asaas e NFS-e, ZapSign, WhatsApp, SMTP e IMAP. A configuração de homologação aceita DJEN_AGENDADO e mantém o padrão desligado. Ativar apenas onde a comunicação com o DJEN tiver sido comprovada. Não foram alterados servidores, credenciais ou contas externas.

Antes da entrega, completar também o ensaio operacional com dois advogados e substituição, recuperação de acesso com e-mail real, teclado virtual em aparelho físico, reinício dos serviços e validação do proxy. Usar o roteiro no fim do documento.

---

## Diagnóstico inicial anterior às correções

Os resultados abaixo são a linha de base e o roteiro original. Para o estado atual, consultar a atualização acima.


**Parecer — manter em homologação.** A falha mais importante é uma busca incompleta do DJEN poder aparecer como concluída. Não há evidência de perda efetiva de publicações do escritório.

## Versões e alcance

Comparei main (2426104) com auditoria/correcoes (be8d7ee). São 42 commits, 42 arquivos, 2.021 linhas acrescentadas e 185 removidas. O relatório anterior em auditoria/ retrata problemas anteriores a várias correções. Há 373 arquivos não rastreados nessa pasta, incluindo capturas e registros de testes. Separar e anonimizar as evidências antes de compartilhar ou versionar.

Os aplicativos reiniciavam sem seus bancos. Iniciei os contêineres existentes e confirmei /api/health nos dois. Comparei o hash de app.js servido e a versão do Flyway. Esses dois indicadores não certificam o conteúdo integral das imagens.

| Ambiente local | JavaScript confere com | Banco |
|---|---|---|
| localhost:4201 | main | V12 |
| localhost:14201 | auditoria/correcoes | V16 |

O Compose local dá reinício automático ao app e não ao banco. Alinhar as políticas e repetir o teste após reiniciar o Docker. Homologação já tem reinício no banco. Não aplicar V13–V16 à base principal antes do ensaio de restauração.

## O que já avançou

- Prazos e processos — confirmação e reabertura, registro de autoria, calendário, validação do CNJ, feriados, transferência e substituição por processo.
- Intimações — paginação, vínculo posterior pelo CNJ, cancelamento, restrição por carteira e indicação de divergências. A validação definitiva da origem permanece pendente.
- Financeiro e documentos — controle de cobrança concorrente, pagamento parcial, estorno, transação dos webhooks, conferência de assinatura e leitura de arquivos em fluxo.
- Interface e operação — confirmação de ações, foco, contraste, conta do editor, recuperação de erros, índices, alertas e verificação de saúde.

Executei Maven verify com Java 21 e PostgreSQL 17 descartável via Testcontainers. **72 passaram, zero falhas, erros ou ignorados.** Inclui concorrência de cobrança, estorno, reenvio de webhook, isolamento de carteiras, intimações e prazos. Serviços simulados não comprovam a configuração dos provedores.

No Chrome, entrei com ADMIN, JURIDICO, FINANCEIRO, EDITOR e CLIENTE em 14201. Percorri as 12 seções administrativas, 9 jurídicas, 5 financeiras e as telas iniciais do editorial e portal em 1366, 768, 390 e 320 px. Bloqueei requisições externas nesse percurso. A carteira do jurídico testado estava vazia. A varredura cobre leitura e navegação, sem completar todos os formulários, modais ou operações entre perfis.

## Bloqueios e critérios de aceite

### 1. Impedir sincronização incompleta no DJEN

Executei djenFetch de app.js com respostas simuladas. Para 3.001 resultados, a função retornou 3.000 após 30 páginas. Para 150, com segunda página vazia, retornou 100. O controle de 100 retornou 100. Nenhum caso lançou erro. Pela leitura de app.js, linhas 322–358, e Notices.java, linhas 181–191 e 231–252, o navegador envia o período inteiro, a API avança synced_until e limpa o erro. O coletor Java também aceita fim prematuro.

- Exigir contagem consistente, detectar páginas faltantes ou repetidas, dividir períodos grandes e preservar o último intervalo completo em falhas. Se um único dia exceder o limite, sinalizar a pendência até reconciliação.
- Repetir os três casos nos dois coletores. Simular também interrupção e nova tentativa. Conferir IDs únicos, ausência de duplicatas, alerta e data de sincronização.
- Em infra/homologacao/compose.yaml, a coleta agendada está desativada por restrição de acesso indicada no arquivo. Validar coleta independente do navegador em ambiente autorizado no Brasil e comparar com o DJEN. Até lá, definir conferência manual e responsável substituto. Testar um dia sem login e a recuperação posterior.

### 2. Validar a chave do DataJud na configuração padrão

O Compose local resolvido fornece DATAJUD_API_KEY vazia. O de homologação usa a mesma expansão padrão. Datajud.java, linhas 59–66, usa o valor padrão quando a propriedade falta e não trata texto vazio antes de montar o cabeçalho. O ambiente de auditoria injeta uma chave explícita. A indicação em .env.example de que vazio ativa a chave embutida é insegura como orientação operacional.

Testar configuração ausente, vazia e explícita pelo Compose. Normalizar o valor antes de montar a autorização ou exigir configuração com aviso claro. Confirmar consulta de processo conhecido, persistência de andamento e alerta de erro. Não houve consulta externa nesta revisão.

### 3. Reduzir carga e tornar as listas utilizáveis

Na base de volume, uma resposta ADMIN de /api/work trouxe 9.994.890 caracteres, 20.015 tarefas, 12.013 parcelas, 2.012 processos, 1.009 clientes e 1.007 contratos. Financeiro montou 12.020 linhas de tabela e a página atingiu 794.373 px de altura a 1366 px. Esses números são da massa de teste. Operations.java, a partir da linha 28, carrega coleções inteiras mesmo na abertura do painel.

Separar totais do painel e consultas paginadas por módulo. Filtrar por carteira no servidor antes de paginar. Priorizar parcelas pendentes por cliente e vencimento, busca de processo por CNJ, seletores pesquisáveis e agenda por intervalo. Garantir que totais e busca incluam registros fora da página atual. Repetir com a mesma massa, acessos simultâneos e downloads sob os limites da homologação. O teste anterior de memória precisa ser repetido após as mudanças.

### 4. Corrigir largura em tablet

Largura do documento em pixels no Chrome com janela de 768 px, medida por document.documentElement.scrollWidth.

| Tela | ADMIN | FINANCEIRO |
|---|---:|---:|
| Visão geral | 768 | 856 |
| Controle de horas | 1192 | 1192 |
| Intimações | 836 | — |
| Clientes | 831 | 831 |
| Financeiro | 915 | 915 |
| Contratos | 1006 | 1006 |
| Atendimentos | 944 | — |
| Equipe | 913 | — |

Revisar a transição de 760 px em app.css, a grade de conteúdo, a largura mínima dos painéis e a navegação lateral. Conter rolagem dentro de tabelas largas. Repetir em 760, 761, 768, 820 e 1024 px. Nas demais larguras medidas não detectei excesso horizontal da página. Ainda conferir teclado, zoom, textos longos e ações em modais com teclado virtual.

## Ensaio final antes de liberar

| Fluxo | Evidência necessária |
|---|---|
| Atualização e recuperação | Restaurar cópia V12 isolada, migrar até V16, comparar saldos, prazos, documentos e permissões e demonstrar restauração do backup. |
| Jurídico | Cadastrar cliente e processo, importar publicação, criar prazo, substituir responsável, concluir, reabrir e retirar substituição. Conferir agenda, auditoria, notificações e perda do acesso temporário. |
| Financeiro | No sandbox Asaas, gerar cobrança, repetir envio, pagar parcialmente, quitar e estornar. Conciliar saldo, NFS-e e cancelamento com o provedor. |
| Contrato e portal | Assinar no sandbox ZapSign, repetir callback e conferir um PDF válido, visível apenas ao cliente correto. Testar atendimento e anexos entre dois clientes fictícios. |
| Comunicação | Com destinatários de teste autorizados, validar SMTP, IMAP, resumo diário, WhatsApp, recuperação de falha e ausência de lembrete duplicado. |
| Conta e editorial | Validar convite, expiração, recuperação de senha, segundo fator, desativação, revisão, publicação e retirada de artigo no site de homologação. |
| Operação | Fixar a imagem da revisão aprovada, conferir caminho /rp-juridico, cookies, proxy, alertas e recuperação após reinício. Registrar versão, data e resultado de cada ensaio. |

A configuração local padrão não traz credenciais de Asaas, ZapSign, WhatsApp ou hosts SMTP/IMAP preenchidos. Os dois agendamentos judiciais locais estão desligados. Isso não determina a configuração da VPS. Não houve publicação, envio externo ou alteração do código da aplicação nesta revisão.
