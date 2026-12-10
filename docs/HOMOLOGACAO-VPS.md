# Homologação no VPS da RP Caconde

Publicação em 9 de dezembro de 2026.

| Ambiente | Endereço |
|---|---|
| Site institucional | https://www.rpcaconde.com.br/danilo-carreira |
| Artigos | https://www.rpcaconde.com.br/danilo-carreira/artigos |
| ERP | https://www.rpcaconde.com.br/rp-juridico/ |
| Portal e PWA do cliente | https://www.rpcaconde.com.br/rp-juridico/portal/ |
| Painel editorial | https://www.rpcaconde.com.br/rp-juridico/editorial |

Os caminhos usam HTTPS e cabeçalho de não indexação. O ERP e o portal abrem diretamente na página de entrada de cada módulo. O site institucional de homologação pede autenticação no Nginx. As credenciais foram entregues em arquivo local excluído do Git. O domínio oficial do escritório segue fora deste ambiente.

Controle de horas, Asaas, ZapSign e WhatsApp estão instalados, mas desligados: sem as chaves das contas do escritório, as telas mostram "configure na implantação". As variáveis estão no `.env.example`.

## Dados carregados

- ERP com 24 clientes e 24 processos fictícios, 48 compromissos, 16 documentos, 22 contratos, 54 parcelas, 18 recebimentos, 12 despesas, 15 interessados, 12 atendimentos, 3 solicitações do portal, 2 artigos publicados e 1 rascunho. A conta de Marina de Almeida exemplifica os dados liberados para o cliente. Os testes criaram registros fictícios adicionais.
- Banco institucional separado com três clientes, três casos e três movimentações manuais. O acesso de Marina também verifica a área legada do site, separada do novo portal.
- O ambiente institucional encaminha seu formulário ao ERP por servidor a servidor. DataJud permanece desabilitado.

## Testes no domínio

- HTTPS canônico, autenticação da homologação, URLs dos aplicativos, imagens e navegação por artigos.
- Formulário, deduplicação, triagem assíncrona, atendimento, conversão em cliente, contrato com confirmação externa simulada e ativação idempotente das parcelas.
- Portal com convite autenticado, isolamento de registros, referência jurídica publicada, resposta de atendimento, documentos versionados, autorização de download e bloqueio de acesso após revogação.
- Baixa parcial e estorno refletidos nas parcelas autorizadas do cliente.
- Rascunho oculto, artigo publicado, retirada da publicação e edição institucional exibida de imediato.
- ERP e portal atendem aos critérios de instalação do Chromium. O portal foi validado em tamanho de celular, com resposta offline que não contém dados privados. O login legado e o caso fictício foram verificados.
- Dumps dos dois bancos no VPS restaurados em bancos temporários locais independentes.

O teste automatizado que grava apenas dados fictícios pode ser repetido na pasta do ERP:

```sh
node scripts/verificar-integracao.mjs --dados-de-teste --homologacao-rpcaconde
```

Falta validação de instalação e uso em aparelhos físicos iOS e Android. O acompanhamento do escopo geral continua em [ACOMPANHAMENTO.md](ACOMPANHAMENTO.md).

## Operação

Projeto Compose `rp-juridico-homologacao`, em `/opt/rp-juridico-homologacao`. O Nginx do host encaminha às portas de loopback 4185 e 4186. O cluster PostgreSQL contém dois bancos com papéis separados e sem portas publicadas. As imagens AMD64 são montadas fora do VPS. As versões ativas são `rp-juridico/erp:homolog-20261209-r8` (jar novo sobre a imagem r2, com as migrações V6 a V12, o cronômetro usando a hora do servidor, o layout de celular com menu em ilha embaixo e tabelas em cartões e os ícones em SVG no padrão da imobiliária; backup do banco antes da troca em `backups/carreira-antes-r8-20261210T160647.dump` e Compose anterior em `compose.before-r8.yaml`; a r7 continua no host para voltar atrás) e `rp-juridico/site:homolog-20261209-r3`.

O VPS está próximo ao limite de disco. A implantação adicionou 512 MB de swap ativa em arquivo exclusivo do ambiente, sem alterar o fstab. Confira espaço, memória e swap antes de uma nova implantação ou após reiniciar o servidor. Use somente dados fictícios nesta instância.

A configuração anterior do Nginx foi guardada no diretório do projeto. A alteração usa um include próprio e passou por `nginx -t` antes do reload. Para atualizar o site, mude a tag da imagem no Compose e reconstrua fora do host usando o argumento `NEXT_PUBLIC_SITE_BASE_PATH=/danilo-carreira`. As cargas de dados são exclusivas de homologação e o seed do ERP exige uma base sem clientes.
