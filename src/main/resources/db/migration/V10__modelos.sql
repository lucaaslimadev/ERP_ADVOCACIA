-- Dados do escritório e modelos de documentos preenchidos com os dados do cliente, do processo e do contrato.
create table office_settings (
    id integer primary key check (id = 1),
    name text not null default '',
    document text not null default '',
    address text not null default '',
    city text not null default '',
    state text not null default '',
    email text not null default '',
    phone text not null default '',
    updated_at timestamptz not null default now()
);
insert into office_settings (id, name, city, state) values (1, 'Danilo Carreira Advogados', 'Botucatu', 'SP');

create table document_templates (
    id bigint generated always as identity primary key,
    name text not null unique,
    body text not null,
    active boolean not null default true,
    updated_at timestamptz not null default now()
);

insert into document_templates (name, body) values
('Procuração ad judicia et extra', $$PROCURAÇÃO AD JUDICIA ET EXTRA

OUTORGANTE: {{cliente.qualificacao}}

OUTORGADO: {{advogado.nome}}, advogado inscrito na {{advogado.oab}}, integrante de {{escritorio.nome}}, com escritório em {{escritorio.endereco}}, onde recebe intimações.

PODERES: pelo presente instrumento, o(a) outorgante nomeia e constitui o(a) outorgado(a) seu(sua) procurador(a), conferindo-lhe os poderes da cláusula ad judicia et extra para o foro em geral, em qualquer juízo, instância ou tribunal, podendo propor as ações competentes e defendê-lo(a) nas contrárias, seguindo umas e outras até decisão final, usando dos recursos legais e acompanhando-os, conferindo-lhe ainda poderes especiais para confessar, desistir, transigir, firmar compromissos ou acordos, receber e dar quitação, reconhecer a procedência do pedido, renunciar ao direito sobre o qual se funda a ação, firmar declaração de hipossuficiência econômica, agindo em conjunto ou separadamente, podendo ainda substabelecer esta a outrem, com ou sem reservas de iguais poderes, dando tudo por bom, firme e valioso, especialmente para {{processo.finalidade}}.

{{escritorio.cidade}}, {{data.extenso}}.



_____________________________________
{{cliente.nome}}
{{cliente.cpf_cnpj}}$$),
('Contrato de prestação de serviços advocatícios', $$CONTRATO DE PRESTAÇÃO DE SERVIÇOS ADVOCATÍCIOS E HONORÁRIOS

CONTRATANTE: {{cliente.qualificacao}}

CONTRATADO: {{escritorio.nome}}, neste ato representado por {{advogado.nome}}, inscrito na {{advogado.oab}}, com escritório em {{escritorio.endereco}}.

As partes acima identificadas têm, entre si, justo e contratado o seguinte:

CLÁUSULA 1ª – DO OBJETO. O CONTRATADO prestará ao CONTRATANTE serviços profissionais de advocacia referentes a: {{contrato.descricao}}{{processo.referencia}}.

CLÁUSULA 2ª – DOS HONORÁRIOS. Pelos serviços, o CONTRATANTE pagará ao CONTRATADO o valor total de {{contrato.valor}}, em {{contrato.parcelas}} parcela(s), com primeiro vencimento em {{contrato.primeiro_vencimento}}. Os honorários de sucumbência, quando houver, pertencem ao CONTRATADO, nos termos do art. 23 da Lei nº 8.906/1994.

CLÁUSULA 3ª – DAS DESPESAS. Custas processuais, taxas, emolumentos, perícias, diligências e demais despesas necessárias ao andamento do caso não estão incluídas nos honorários e serão suportadas pelo CONTRATANTE, mediante prévia comunicação.

CLÁUSULA 4ª – DAS OBRIGAÇÕES DO CONTRATANTE. O CONTRATANTE fornecerá ao CONTRATADO os documentos e as informações necessários, com veracidade, e manterá seus dados de contato atualizados.

CLÁUSULA 5ª – DA RESCISÃO. O contrato poderá ser rescindido por qualquer das partes mediante comunicação por escrito. Em caso de revogação do mandato sem culpa do CONTRATADO, serão devidos os honorários proporcionais aos serviços já prestados.

CLÁUSULA 6ª – DO FORO. Fica eleito o foro da comarca de {{escritorio.cidade}} para dirimir quaisquer dúvidas oriundas deste contrato.

E, por estarem justos e contratados, assinam o presente em duas vias de igual teor.

{{escritorio.cidade}}, {{data.extenso}}.



_____________________________________
CONTRATANTE: {{cliente.nome}}


_____________________________________
CONTRATADO: {{escritorio.nome}}$$),
('Declaração de hipossuficiência', $$DECLARAÇÃO DE HIPOSSUFICIÊNCIA ECONÔMICA

{{cliente.qualificacao}}, DECLARA, para os fins dos arts. 98 e 99 do Código de Processo Civil, que não possui condições de arcar com as custas e despesas do processo sem prejuízo do próprio sustento e do de sua família, razão pela qual requer os benefícios da gratuidade da justiça.

Declara, ainda, estar ciente de que a falsidade desta declaração sujeita o declarante às sanções civis, administrativas e penais cabíveis.

{{escritorio.cidade}}, {{data.extenso}}.



_____________________________________
{{cliente.nome}}
{{cliente.cpf_cnpj}}$$);
