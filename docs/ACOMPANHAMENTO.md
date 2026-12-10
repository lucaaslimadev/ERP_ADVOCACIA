# Acompanhamento do ERP jurídico RP Caconde

Revisão local de 9 de dezembro de 2026. A numeração acompanha as 35 seções do prompt original.

## Horas e integrações (9 de dezembro de 2026, cópia local)

- Controle de horas: cronômetro por pessoa, lançamento manual, valor da hora por advogado, resumo por advogado e faturamento das horas de um cliente em contrato com parcela.
- Asaas: boleto e Pix por parcela ou por contrato, QR Code e Pix copia e cola, link no portal, baixa automática e estorno pelo webhook (sem duplicar), nota fiscal de serviço manual ou automática.
- ZapSign: contrato e documentos gerados pelos modelos viram PDF e vão para assinatura; ao concluir, o contrato fica Assinado e o PDF assinado entra no contrato e no processo.
- WhatsApp oficial (Meta): autorização do cliente na ficha, lembrete de audiência, de parcela e de novidade no processo por modelos aprovados; mensagens recebidas viram atendimento ou oportunidade; resposta livre dentro de 24 horas.
- Protocolo: peça em PDF a partir do modelo, assinatura ICP-Brasil (PAdES) com certificado A1 sem guardar o certificado, e atalho para o portal do tribunal pelo número CNJ.
- Verificação: fluxos completos no navegador contra o simulador local (`dev/SimuladorIntegracoes.java`); testes automáticos de PDF, assinatura A1 conferida com BouncyCastle, telefones e horas (12 testes no total, todos passando).
- Pendente para produção: contas do escritório no Asaas (com a prefeitura de Botucatu cadastrada para NFS-e), na ZapSign e na Meta (número verificado e os três modelos aprovados); webhooks apontando para o domínio definitivo.

## Módulo jurídico (9 de dezembro de 2026, cópia local)

- Intimações do DJEN por OAB, com vínculo ao processo, tarefa automática, cálculo de prazo (dias úteis, feriados, recesso) e busca pelo navegador quando o servidor está fora do Brasil. Migração V6.
- Andamentos do DataJud por processo, diários e sob demanda. Migração V7. Conferido com processo real do TJSP (47 movimentações).
- E-mail do escritório: fila de envio com novas tentativas, resumo diário, aviso de intimação nova e leitura somente leitura da caixa com vínculo por número CNJ. Migração V8. Conferido com servidor de e-mail local e testes automáticos.
- Cadastro completo do cliente (PF/PJ, CPF/CNPJ validado, qualificação e endereço com CEP), partes do processo e pesquisa de conflito de interesses. Migração V9.
- Modelos de documentos (procuração, contrato de honorários, declaração de hipossuficiência) com geração para impressão, Word ou documento do processo. Migração V10.
- Agenda em calendário mensal, com horário, local e remarcação.
- Segurança: bloqueio após 5 senhas erradas, verificação em duas etapas (TOTP), troca de senha, recuperação por e-mail com link de uso único e controles na tela da equipe. Migração V11.
- Lacunas: produção ainda não recebeu estas versões; falta configurar a conta de e-mail real do escritório e homologar a leitura com e-mails verdadeiros dos tribunais.

## Entregas desta etapa

- Clone local do repositório institucional em `../Site_DaniloCarreira`, na revisão `2bf29df`, com as alterações de integração no checkout local.
- Site em `http://localhost:4203` e ERP em `http://localhost:4201`. O site usa banco Prisma próprio. O ERP usa o volume PostgreSQL do Compose e preserva o banco existente pelas migrações Flyway V3 a V5.
- Formulário público para contato, solicitação de atendimento e solicitação de agendamento, com consentimento e confirmação somente após registro no ERP. Reenvio da mesma solicitação usa identificador idempotente. Mensagem e dados pessoais deixaram de ser escritos no log do site.
- CRM com origem, área, mensagem, responsável, etapas iniciais, retorno, triagem e atendimento manual. A conversão reaproveita os dados e vincula o histórico ao cliente. E-mails duplicados são sinalizados e a administração pode conferir e vincular um cadastro existente.
- Outbox transacional persistente para contatos e solicitações do portal. Trabalhador agendado gera item de triagem sem duplicar, com bloqueio concorrente, retentativas e registro técnico de falha.
- Ficha do cliente com contato, oportunidades refletidas nos atendimentos, processos e honorários conforme o perfil. Busca do ERP com filtros por categoria e paginação no servidor.
- Contrato de honorários com rascunho, marcação para assinatura externa, confirmação interna da assinatura e aprovação administrativa. A ativação gera parcelas em uma transação. A publicação libera ao cliente o contrato e suas parcelas.
- PWA do ERP e PWA do cliente, com manifestos e telas iniciais próprias. Os service workers não armazenam respostas autenticadas. O site encaminha ao portal configurado por `/portal`.
- Portal com solicitação autenticada de atendimento, acompanhamento, leitura de resposta publicada e dados cadastrais básicos. A equipe opera uma fila interna por permissões.
- Painel editorial com artigos, título e introdução da página inicial, texto da apresentação, e-mail público e horário na página de contato. O site lê conteúdo público do ERP e preserva os textos existentes quando os campos são vazios. Publicações são retiradas do site ao voltar para rascunho.
- Backup PostgreSQL em arquivo comprimido e cifrado com AES-256-GCM, incluindo os anexos armazenados no banco, e verificação de restauração em banco temporário. O arquivo fica fora dos contêineres.
- Teste de integração reutilizável em `scripts/verificar-integracao.mjs` e instruções locais nos dois repositórios. Consultas judiciais do site legado permanecem desativadas na configuração local.

## Verificação desta etapa

- Build Maven e imagem Docker do ERP concluídos com Flyway V1 a V5 aplicadas. Site com build Next.js de produção, TypeScript e ESLint nos arquivos alterados.
- Teste integrado com formulários repetidos, triagem assíncrona, conversão repetida, histórico, bloqueio de ativação sem assinatura, geração de parcelas uma única vez, portal com publicação expressa e resposta à solicitação.
- Site conferido com artigo publicado/retirado e mudança temporária do título institucional. O teste restaurou o conteúdo original.
- Chromium conferiu envio pelo formulário, oportunidade no ERP, busca, redirecionamento do site e critérios de instalação dos dois PWAs. Aparelhos físicos e HTTPS de produção não foram homologados.
- Backup cifrado e restaurado em banco temporário, com leitura das tabelas de clientes, arquivos e migrações.

## Cobertura por seção

| Seção | Estado e lacunas |
|---|---|
| 1. Objetivo | **Parcial.** O fluxo site, CRM, cliente, contrato, financeiro e portal executa localmente. Cobertura integral e homologação de produção pendentes. |
| 2. Arquitetura | **Parcial.** Java, Spring Boot, PostgreSQL, Flyway, Docker, tarefas agendadas e outbox. ERP ainda usa JavaScript nativo. React/TypeScript no ERP, OpenAPI, SSE/WebSocket e armazenamento dedicado permanecem pendentes. |
| 3. Experiência | **Parcial.** Layout responsivo, menus, feedback, confirmações, componentes comuns e busca interna. Faltam tema escuro, tabelas completas com filtros/ordenação, gráficos interativos e personalização visual ampla. |
| 4. Dashboard | **Parcial.** Processos, compromissos e totais financeiros usam dados reais. Faltam períodos, indicadores configuráveis, produtividade, comercial, projeções e central de alertas. |
| 5. Clientes | **Parcial.** Cadastro básico, bloqueio de novos e-mails duplicados, vínculo por responsabilidade e ficha com processos, honorários e atendimentos. Faltam PF/PJ completos, CPF/CNPJ, representantes, etiquetas e demais abas do perfil. |
| 6. Processos | **Parcial.** Gestão manual, controle por responsável, andamentos, documentos e pesquisa. Faltam partes completas, fases configuráveis, Kanban, pesquisa de conflitos e ciclo completo de encerramento/reabertura. |
| 7. Agenda | **Parcial.** Lista de prazos e compromissos registrados manualmente e ligados ao processo. Faltam visualizações de calendário, horários, recorrência, conflitos, lembretes, participantes e ICS. |
| 8. Tarefas | **Parcial.** Tarefas jurídicas simples e triagem comercial/do portal. Faltam checklists, dependências, modelos, recorrência, delegação, horas e aprovações. |
| 9. Financeiro | **Parcial.** Parcelas, despesas simples, baixas, baixa parcial e estorno. Faltam gestão de contas, fechamento, repasses e terceiros, modalidades avançadas, OFX/CSV, conciliação manual completa e relatórios financeiros. |
| 10. Contratos | **Parcial.** Rascunho, assinatura registrada como externa, autorização para ativação e geração atômica de parcelas. Faltam documentos vinculados ao contrato, cláusulas/edição, vigência, cancelamento/suspensão, revisão e modalidades especiais. |
| 11. Documentos | **Parcial.** Upload, versões, download privado, vínculo a processo e autorização no servidor. Faltam upload múltiplo, pastas, etiquetas, visualização, lixeira, integridade/duplicidade e vínculos adicionais. |
| 12. Modelos de documentos | **Pendente.** Editor, variáveis, versionamento, PDF/DOCX e salvamento integrado. |
| 13. CRM | **Parcial.** Origem, responsável, etapas, retorno, histórico e conversão. Faltam Kanban, etapas configuráveis, propostas, anexos, regras avançadas de distribuição e indicadores. |
| 14. Atendimentos | **Parcial.** Registro por canal, data, duração, assunto, encaminhamento e histórico. Faltam documentos do atendimento, estados adicionais e agenda integrada a retornos. |
| 15. Conflitos de interesse | **Pendente.** Conferência por e-mail na conversão trata duplicidade cadastral. A pesquisa de conflitos jurídicos precisa de partes, representantes e revisão humana. |
| 16. Portal | **Parcial.** Convites, isolamento por cliente, documentos e andamentos autorizados, contratos/parcelas publicados e atendimento. Faltam envio de documentos/comprovantes, atualização cadastral, eventos autorizados e notificações internas. |
| 17. Equipe | **Parcial.** Contas individuais e perfis fixos com escopo por caso/responsável. Faltam perfis personalizados, permissões granulares, departamentos e produtividade. |
| 18. Notificações | **Pendente como central.** O fluxo tem fila de triagem persistente, sem contador individual, leitura, confirmação de ciência ou tempo real. |
| 19. Motor de automações | **Parcial.** Outbox, dois eventos, reexecução limitada, bloqueio e persistência. Faltam editor de regras, condições/ações configuráveis, versionamento, histórico visual e simulação. |
| 20. Automações nativas | **Parcial.** Duas triagens automáticas e geração de parcelas após aprovação. Faltam automações documentais, lembretes, recorrência, recibos, dependências, relatórios e fechamento. |
| 21. Aprovações | **Parcial.** Ativação de contrato restrita à administração. Falta central configurável, justificativas, limites, rejeições, revisores e múltiplas etapas para outras operações. |
| 22. Relatórios | **Pendente como módulo.** Há indicadores básicos. Faltam relatórios com filtros, agregações, comparação e exportação. |
| 23. Busca | **Parcial.** Clientes, processos, documentos, agenda, oportunidades e contratos com escopo e paginação. Faltam CPF/CNPJ, partes, financeiro, atendimentos e usuários. |
| 24. Histórico | **Parcial.** Auditoria operacional, atendimentos, andamentos e histórico financeiro básico. Falta linha do tempo unificada com diffs, status anterior, origem e automação. |
| 25. Site | **Parcial.** Site original clonado e integrado ao formulário, artigos, portal e campos institucionais selecionados. Faltam edição de logotipo, áreas, equipe, endereços e demais campos pelo painel. |
| 26. Configurações | **Parcial.** Alguns textos e contatos editáveis e uma implantação por escritório. Faltam marca, dados societários/bancários, parametrizações legais/financeiras, permissões e módulos habilitados. |
| 27. PWA | **Parcial.** ERP e portal têm manifestos distintos, interface responsiva e ausência de cache de dados privados. Faltam validação em aparelhos físicos, experiência móvel dedicada para módulos futuros e PWA do site público. |
| 28. Segurança e LGPD | **Parcial.** BCrypt, CSRF, expiração/revogação de sessão, autorizações no backend, documentos privados, logs de operações e bancos separados. Faltam TOTP, rate limiting, recuperação, proteção adicional de dados sensíveis, retenção/LGPD e homologação HTTPS. |
| 29. Backups | **Parcial.** Script de backup comprimido, cifrado, verificado por restauração temporária. Faltam agenda automática, retenção, réplica externa configurada, alerta e histórico operacional. |
| 30. Importações | **Pendente.** CSV/Excel/OFX, prévia, mapeamento, lote e exportação por permissão. |
| 31. Integração de módulos | **Parcial.** Testado o caminho site, CRM, triagem, atendimento, conversão, contrato, parcelas, convite e portal. Faltam geração documental, tarefas/modelos avançados e histórico unificado. |
| 32. Exclusões | **Aplicadas nesta etapa.** Sem IA, APIs bancárias, assinatura externa integrada, automação judicial ou envio externo automatizado. O código legado de DataJud permanece no clone, desativado na configuração local. |
| 33. Qualidade | **Parcial.** Migrações, testes de fluxo e permissões, dump PostgreSQL comprimido e criptografado, recuperação e documentação. Faltam suíte abrangente, CI da integração entre repositórios, documentação OpenAPI, testes de isolamento por instalação e observabilidade de produção. |
| 34. Estratégia | **Em execução.** Planejamento e implementação entregues com registro explícito de pendências. |
| 35. Resultado | **Parcial.** Sistema interno funcional para os fluxos verificados. O produto completo e homologado para produção continua em desenvolvimento. |

## Próxima sequência

1. Completar ficha cadastral e pesquisa de conflitos, com partes e representantes reutilizados por processos.
2. Implementar agenda, modelos de tarefas e documentos. Vincular contratos aos documentos assinados e ampliar permissões e aprovações.
3. Desenvolver conciliação por arquivo, caixa, repasses, relatórios e importações.
4. Completar notificações e editor de automações.
5. Implantar TOTP, recuperação, rate limiting e operação de backup automática com cópia fora do host antes de homologar produção.
