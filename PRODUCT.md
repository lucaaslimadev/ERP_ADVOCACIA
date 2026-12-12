# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users
Equipe mista do escritório Danilo Carreira Advogados (Botucatu, SP), com peso parecido entre perfis: advogados (ADMIN/JURIDICO) controlando prazos, intimações e processos; secretaria e financeiro (FINANCEIRO) cuidando de cadastros, parcelas, recebimentos e atendimentos; editorial (EDITOR) publicando artigos do site. Usam o sistema várias horas por dia, no computador do escritório e no celular (PWA instalável). Clientes (CLIENTE) usam só o portal: ver processos compartilhados, documentos e pagar parcelas.

## Product Purpose
ERP dedicado ao escritório: não perder prazo, saber o que vence hoje, registrar andamentos e documentos, cobrar honorários e dar ao cliente um portal próprio. Sucesso é a equipe encontrar e agir sobre o que importa em segundos, com segurança de que nada caiu.

## Positioning
Sistema sob medida para um único escritório (não é um SaaS genérico): integra DJEN, DataJud, Asaas (boleto/Pix/NFS-e), ZapSign, WhatsApp oficial, assinatura ICP-Brasil A1 e cálculo de prazo em dias úteis com feriados locais, tudo com a marca do escritório.

## Operating Context
Escritório de advocacia; telas abertas o dia todo; picos de uso ao chegar (intimações do dia, agenda), entre audiências (celular) e no fechamento do mês (financeiro). Volume alto possível (milhares de processos e parcelas). Documentos gerados em Word/PDF; protocolo feito nos portais dos tribunais.

## Capabilities and Constraints
Frontend vanilla JS (`src/main/resources/static/app.js`) renderizando HTML por template string, um único `app.css`, PWA com service worker; backend Spring Boot + PostgreSQL. Uma única base de código atende ERP, portal do cliente (`/portal/`) e painel editorial (`/editorial`). Regras de negócio, integrações, segurança (CSRF, 2FA, bloqueio) e permissões por perfil são intocáveis. Idioma pt-BR. Termos do domínio: processo, CNJ, prazo, audiência, intimação, andamento, parcela, baixa, honorários.

## Brand Commitments
Marca do escritório "Danilo Carreira Advogados" com o logo atual (`static/logo.png`, `portal/icon-*.png`). Preto e dourado do logo podem ser reinterpretados (parentesco, não obrigação). Não haverá nome de produto separado.

## Evidence on Hand
Dados reais vêm do banco; ambiente de auditoria com volume sintético alto (≈2.000 processos, 20.000 compromissos, 12.000 parcelas). Não inventar depoimentos, números ou clientes.

## Product Principles
1. Prazo em primeiro lugar: o que vence e o que está vencido nunca fica escondido.
2. Densidade com calma: muita informação legível, sem ruído competindo.
3. Uma ação principal por tela, as demais acessíveis sem caça.
4. Funciona igual com 3 ou 30.000 registros.
5. Celular é ferramenta de trabalho, não versão reduzida.

## Accessibility & Inclusion
WCAG 2.1 AA (contraste, foco visível, rótulos, navegação por teclado), conforme auditoria C-12 a C-20.
