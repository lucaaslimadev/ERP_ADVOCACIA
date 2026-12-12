# Frente F · Integrações testadas de ponta a ponta

Data: 12/12/2026 · Ambiente: `erp-auditoria` (porta 14201).

## Como foi testado
| Integração | Como | Arquivos |
|---|---|---|
| DJEN | **Real**, só leitura, com a OAB/SP 283008 (Dr. Danilo Carreira, autorizada pelo usuário). Monitor cadastrado no ERP de auditoria e busca automática do navegador ao abrir o ERP (o mesmo caminho da VPS) | — |
| DataJud | **Real**, só leitura, com o número CNJ de uma intimação acima | — |
| E-mail SMTP/IMAP | Servidor falso GreenMail na rede do Docker (nada sai da máquina) | `compose.integracoes.yaml` |
| WhatsApp Cloud API | Servidor falso que registra o que seria enviado | `evidencias/integracoes/mock_whatsapp.py`, `mock-log/whatsapp.jsonl` |
| Asaas e ZapSign | Servidores falsos que respondem no formato das APIs reais (o sandbox oficial exige chaves do escritório) | `evidencias/integracoes/mock_pagamentos.py`, `mock-log/pagamentos.jsonl` |

**Dados reais:** as intimações e movimentações reais ficaram só no banco descartável `erp-auditoria`. Este relatório traz apenas contagens e datas, sem partes, textos ou nomes. O JSON bruto do DJEN foi guardado fora do repositório.

Para repetir:
```bash
docker compose -p erp-auditoria --env-file auditoria/.env.auditoria -f compose.yaml -f auditoria/compose.auditoria.yaml -f auditoria/compose.integracoes.yaml up -d
```

## Resumo por severidade
- Alta: 4 (F1 a F4)
- Média: 4 (F5 a F8)
- Baixa: 2 (F9, F10)
- Reconfirmado com dado real: A-04

---

## F1 · DataJud quebrado: a chave pública do código foi trocada pelo CNJ (Alta, Confirmado)
- **O que acontece:** com a chave padrão do código, a consulta responde "O DataJud recusou a chave pública". A chave atual publicada pelo CNJ é outra. Com ela, a mesma consulta trouxe **334 movimentações** do processo real.
- **Agravante:** `compose.yaml` e `infra/homologacao/compose.yaml` **não repassam** `DATAJUD_API_KEY` ao contêiner (0 ocorrências), então não dá para corrigir só pelo `.env`. Na VPS (`DATAJUD_AGENDADO=true`), a busca noturna deve estar falhando toda madrugada, e essa falha fica no log em nível FINE (D6). Na VPS isso é **Suspeita**, porque não foi acessada.
- **Evidência:** `Datajud.java:58` (chave padrão), `Datajud.java:156` (mensagem); resposta da API antes e depois da troca da chave (via `compose.auditoria.yaml`, variável `DATAJUD_API_KEY`).
- **Impacto:** o histórico de andamentos para de ser atualizado sem ninguém saber.
- **Correção:** repassar `DATAJUD_API_KEY` nos dois compose; atualizar a chave padrão; mostrar o erro do DataJud no painel e no resumo (A-06).
- **Esforço:** P

## F2 · Clique duplo em "Gerar cobrança" cria duas cobranças no Asaas (Alta, Confirmado)
- **O que acontece:** duas requisições simultâneas para `POST /api/invoices/2/cobranca` geraram **2 cobranças no Asaas** (log do servidor falso: 2 `POST /payments`). O ERP guarda só a última, e a outra continua ativa no Asaas.
- **Causa:** `createCharge` lê `charge_id` sem trava (`select … where b.id=?` sem `for update`) e chama o Asaas antes de gravar; o endpoint não é transacional (`Billing.java:84-90`, `131-160`). O mesmo vale para "gerar cobranças do contrato" (`Billing.java:93-107`).
- **Impacto:** o cliente pode receber dois boletos/Pix e pagar duas vezes; uma cobrança "fantasma" fica fora do ERP.
- **Correção:** travar a parcela (`for update` ou uma coluna "gerando"), usar `externalReference` para procurar cobrança já existente antes de criar, e travar o botão no front.
- **Esforço:** P

## F3 · Nota fiscal automática emitida pelo valor total mesmo com pagamento parcial (Alta, Confirmado)
- **O que acontece:** um aviso do Asaas de pagamento de **R$ 0,01** numa parcela de **R$ 1.200,00** gerou baixa de R$ 0,01 **e** pedido de NFS-e automática de **R$ 1.200,00**.
- **Causa:** `issueNote` usa `amount` da parcela, não o valor pago (`Billing.java:203`), e a emissão automática dispara no primeiro recebimento (`Billing.java:252-258`).
- **Impacto fiscal:** nota emitida por valor não recebido.
- **Correção:** emitir só quando a parcela estiver quitada, ou pelo valor efetivamente pago; avisar quando o valor recebido for diferente do cobrado.
- **Esforço:** P

## F4 · Resumo diário esconde os prazos de hoje e subestima as intimações (Alta, Confirmado)
- **O que acontece:**
  - A seção "ATRASADOS" não tem limite e vem **antes** de "HOJE". No banco com volume, o e-mail do admin teve 3.131 linhas e 151 mil caracteres antes de chegar aos prazos do dia.
  - A seção de intimações tem `limit 30` e mostra "(30)" como total, enquanto havia **424** pendentes.
- **Evidência:** `Mail.java:136-170`; e-mail recebido no servidor falso.
- **Impacto:** o resumo é o único alerta ativo de prazo, e ele esconde o que vence hoje e diz que há menos intimações do que há de fato.
- **Correção:** "HOJE" primeiro; limitar atrasados (ex.: 20) com "e mais N, abra o ERP"; mostrar o total real de intimações pendentes.
- **Esforço:** P

## F5 · Estorno não cancela a nota fiscal (Média, Confirmado)
- Aviso `PAYMENT_REFUNDED` desfez a baixa, mas a NFS-e continuou "Agendada" (`Billing.java:260-266`). Correção: pedir o cancelamento da nota no Asaas, ou ao menos sinalizar para o financeiro.

## F6 · Webhook da ZapSign baixa arquivo de qualquer endereço e marca o contrato como assinado (Média, Confirmado)
- **O que acontece:** com o token do webhook, um aviso com `signed_file` apontando para `http://app:8080/api/health` (endereço interno) fez o servidor baixar essa URL, gravar o conteúdo (`{"status":"ok"}`) como PDF assinado e mudar o contrato para "Assinado".
- **Causa:** `ESign.java:198-206` + `JsonHttp.java:44-47`: sem restrição de domínio, sem limite de tamanho (o download inteiro vai para a memória, ver D2) e sem conferir se o arquivo é PDF.
- **Correção:** ignorar o `signed_file` do aviso e buscar o documento pela API da ZapSign (como já faz o "atualizar"); aceitar só domínios da ZapSign, com limite de tamanho e verificação de PDF.

## F7 · OAB nova só importa os últimos 15 dias (Média, Confirmado)
- Na primeira busca, o ERP pegou **21 de 45** intimações dos últimos 30 dias: exatamente as dos últimos 15 (`Notices.java:48`, `FIRST_WINDOW_DAYS = 15`). Intimações de 16 a 30 dias atrás, que ainda podem estar com prazo correndo (ex.: prazo de 15 dias úteis), ficam de fora sem aviso.
- Correção: primeira janela de 30 dias (ou escolhida pelo usuário) e aviso "buscamos a partir de DD/MM".

## F8 · Lembrete de parcela só em datas exatas (Média, Confirmado no código)
- O lembrete de parcela sai só quando o vencimento é hoje ou daqui a 3 dias, e o de audiência só na véspera (`WhatsApp.java:147-175`). Se o app estiver fora do ar às 8h, o lembrete daquele dia se perde, e ninguém é avisado.
- Correção: marcar o que já foi lembrado e reenviar o que ficou pendente na próxima execução.

## F9 · Variáveis que o código lê e o compose não repassa (Baixa, Confirmado)
- `DATAJUD_API_KEY`, `MAIL_IMAP_SSL`, `MAIL_IMAP_USERNAME`, `WHATSAPP_URL`, os `*_CRON` e os `*_INTERVALO_MS` não aparecem em `compose.yaml` nem em `infra/homologacao/compose.yaml`. Na VPS, só é possível usar os valores padrão do código.

## F10 · Nota fiscal pedida sem conferir cobrança anterior duplicada (Baixa, Suspeita)
- Ligado ao F2: a cobrança "fantasma" pode ser paga e não ter parcela correspondente. O aviso de pagamento dela é ignorado em silêncio (`Billing.java:239-240`: `if (rows.isEmpty()) return;`), e o dinheiro entra sem baixa no ERP.

## A-04 reconfirmado com dado real
- O processo foi cadastrado com o mesmo número CNJ de uma intimação real já importada. A intimação continuou sem vínculo e sem tarefa. Em contraste, o e-mail de tribunal com o mesmo número **foi** ligado ao processo e virou tarefa.

---

## O que funcionou
- **DJEN real:** a busca automática do navegador ao abrir o ERP importou 21 de 21 intimações do período, sem duplicar e sem erro de CORS. Os dados vieram completos (tribunal, órgão, partes, link).
- **Cálculo de prazo com intimações reais:** conferido à mão. Exemplo: disponibilizada em 27/11 (sexta), publicada em 30/11, começa em 01/12; 5 dias úteis vencem em 07/12; 15 dias úteis vencem em 22/01/2027, já considerando o feriado de 08/12 e o recesso; 15 dias corridos conferidos.
- **DataJud com a chave atual:** 334 movimentações gravadas, com resumo em andamento interno.
- **E-mail:** link de redefinição de senha (válido por 1 hora, uso único); resumo diário para ADMIN e JURÍDICO, só para quem tem itens e aviso ligado; leitura IMAP ligou o e-mail ao processo pelo CNJ e criou a tarefa de conferência.
- **WhatsApp:** os três modelos saíram (novidade no processo, audiência amanhã, parcela em 3 dias), só para cliente com consentimento; webhook recusa assinatura inválida, aceita a válida, responde à verificação da Meta e transforma a mensagem do cliente em atendimento.
- **Asaas:** cria o cliente uma única vez, gera a cobrança com boleto e Pix, recusa avisos sem token ou com token errado, não duplica a baixa quando o aviso se repete, estorno desfaz a baixa.
- **ZapSign:** envio do contrato com signatários e links, status "Aguardando assinatura", sincronização pelo botão "atualizar" grava o PDF assinado e muda o contrato para "Assinado".

## O que continua fora
- **Sandbox oficial do Asaas e da ZapSign** (precisa das chaves de teste do escritório): os servidores falsos seguem o formato das APIs, mas não provam detalhes como validação de CPF pelo Asaas ou o formato exato do aviso real.
- **Meta/WhatsApp real** (modelos aprovados, número verificado) e **provedor de e-mail real** (SPF/DKIM, entrega na caixa de entrada).
- **NFS-e na prefeitura.**
- **Estado na VPS** (F1): não acessada.
