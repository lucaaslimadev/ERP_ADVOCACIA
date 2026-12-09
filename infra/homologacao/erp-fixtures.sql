-- Fixture exclusiva da instância descartável de homologação.
\set ON_ERROR_STOP on
\getenv portal_password DEMO_PORTAL_PASSWORD
begin;
create temporary table fixture_credentials as select crypt(:'portal_password',gen_salt('bf',10)) as hash;
do $$
declare
  admin bigint; juridico bigint; fin bigint;
  n int; cli bigint; processo bigint; contrato bigint; fatura bigint; prazo bigint; doc bigint; interesse bigint;
  nome text; contato text; assunto text; area text; total numeric; parc numeric;
  cur date := (now() at time zone 'America/Sao_Paulo')::date;
  nomes text[] := array['Marina de Almeida','Rafael Monteiro','Camila Duarte','Luiza Martins','Beatriz Ramos','Felipe Prado',
    'Joana Barreto','Eduardo Neves','Isabela Moraes','Ricardo Farias','Aline Torres','Marcelo Vieira','Helena Lopes',
    'Daniel Azevedo','Fernanda Costa','Paulo Teixeira','Renata Nogueira','Gustavo Lima','Patrícia Moura','André Freitas',
    'Natália Ribeiro','Thiago Batista','Sofia Mendonça','Vitor Campos'];
  areas text[] := array['Imobiliário','Civil','Trabalhista','Previdenciário','Criminal'];
  temas text[] := array['Revisão de contrato de locação','Cumprimento de acordo extrajudicial','Análise de vínculo de trabalho',
    'Revisão de benefício previdenciário','Atendimento e acompanhamento de procedimento'];
begin
  if exists(select 1 from clients) then
    raise exception 'A carga de homologação só pode ser aplicada em um banco sem clientes.';
  end if;
  select id into strict admin from accounts where role='ADMIN' and enabled;
  insert into accounts(name,email,password_hash,role) values
      ('Ana Oliveira | Jurídico','juridico@example.test',crypt(gen_random_uuid()::text,gen_salt('bf',10)),'JURIDICO') returning id into juridico;
  insert into accounts(name,email,password_hash,role) values
      ('Bruno Costa | Financeiro','financeiro@example.test',crypt(gen_random_uuid()::text,gen_salt('bf',10)),'FINANCEIRO') returning id into fin;
  for n in 1..24 loop
    nome := nomes[n];
    contato := case n when 1 then 'marina@example.test' when 2 then 'rafael@example.test'
      when 3 then 'camila@example.test' else 'cliente-'||n||'@example.test' end;
    area := areas[(n-1)%5+1]; assunto := temas[(n-1)%5+1];
    insert into clients(name,email,phone,created_at,source,owner_id,active)
      values(nome,contato,'',now()-make_interval(days=>n*2),
        (array['Site institucional','Indicação','Atendimento presencial'])[n%3+1],
        case when n%3=0 then juridico else admin end,n%11<>0) returning id into cli;
    if n=1 then
      insert into accounts(name,email,password_hash,role,client_id)
        select nome,contato,hash,'CLIENTE',cli from fixture_credentials;
    end if;
    insert into cases(client_id,owner_id,title,area,status,notes,shared,created_at)
      values(cli,case when n%3=0 then juridico else admin end, assunto,area,
        case when n%8=0 then 'Encerrado' when n%6=0 then 'Suspenso' else 'Em andamento' end,
        'Fictício. Conferir os documentos, revisar as datas lançadas e preparar devolutiva.',n=1,now()-make_interval(days=>n*2))
        returning id into processo;
    insert into updates(case_id,description,shared,created_at) values
      (processo,'Documentação inicial recebida. A equipe está revisando as informações.',n=1,now()-interval '5 days'),
      (processo,'Observação interna de homologação para conferir o isolamento de informações.',false,now()-interval '1 day');
    insert into tasks(case_id,title,due_on,kind,completed_at) values
      (processo,'Conferir documento antes do retorno',cur+n%12-3,'Prazo',null),
      (processo,case when n%2=0 then 'Audiência cadastrada manualmente' else 'Revisar encaminhamento do caso' end,
          cur+n%16+1,case when n%2=0 then 'Audiência' else 'Tarefa' end,
          case when n%4=0 then now() else null end);
    if n<=16 then
      insert into documents(case_id,name,mime_type,shared) values
        (processo,'Resumo de atendimento '||n||'.txt','text/plain',n=1) returning id into doc;
      insert into document_versions(document_id,version,payload) values
        (doc,1,convert_to('Documento fictício de homologação. '||assunto||'. Nenhum dado real.', 'UTF8'));
    end if;
    if n<=18 then
      total := 1800+n*150; parc := total/3;
      insert into contracts(client_id,case_id,description,total,status,first_due,installment_count,signed_on,
          signature_reference,activated_by,activated_at,portal_visible)
        values(cli,processo,'Honorários · '||assunto,total,'Ativo',cur-32+n,3,cur-32+n,
          'Registro externo fictício de homologação',admin,now()-interval '24 days',n=1) returning id into contrato;
      for prazo in 1..3 loop
        insert into invoices(contract_id,installment,amount,due_on) values
          (contrato,prazo,parc,cur-35+n+(prazo-1)*30) returning id into fatura;
        if prazo=1 then
          insert into receipts(invoice_id,amount,method,paid_on) values (fatura,
            case when n%4=0 then parc/2 else parc end,'Pix',cur-28+n);
        end if;
      end loop;
    elsif n<=22 then
      insert into contracts(client_id,case_id,description,total,status,first_due,installment_count)
        values(cli,processo,'Proposta de honorários · '||assunto,1800,
          case when n%2=0 then 'Rascunho' else 'Aguardando assinatura' end,cur+5,3);
    end if;
    if n<=12 then
      insert into expenses(description,category,amount,due_on,paid_on) values
        ((array['Certidão e diligência','Transporte e cópias','Serviço administrativo'])[n%3+1]||' · ref. '||n,
          case when n%2=0 then 'Custa processual' else 'Operacional' end,50+n*19.50,cur+n-6,
          case when n<=5 then cur+n-7 else null end);
      insert into interactions(client_id,owner_id,channel,happened_at,duration_minutes,subject,description,next_steps)
        values(cli,admin,'Telefone',now()-make_interval(days=>n),20,'Retorno do atendimento',
          'Registro fictício da conversa inicial.','Conferir os próximos passos com o cliente.');
    end if;
    if n<=3 then
      insert into client_requests(client_id,subject,message,reply,status) values
        (cli,'Pedido de orientação sobre documentos','Gostaria de confirmar os documentos necessários.',
        case when n=1 then 'Recebemos a solicitação. A equipe está conferindo a lista.' else '' end,
        case when n=1 then 'Respondida' else 'Recebida' end);
    end if;
  end loop;
  for n in 1..15 loop
    insert into leads(external_id,name,email,phone,source,area,message,requested_service,status,owner_id,next_contact_on)
      values('homologacao-oportunidade-'||n,'Interessado fictício '||n,'interessado-'||n||'@example.test',
        '','Site institucional',areas[n%5+1],'Solicitação fictícia para testar a rotina do CRM.',
        (array['Contato','Atendimento','Agendamento'])[n%3+1],
        (array['Novo','Em triagem','Consulta agendada','Em análise','Proposta enviada'])[n%5+1],
        case when n%4=0 then juridico else admin end,cur+n%8-2)
      returning id into interesse;
    insert into internal_events(event_type,entity_id) values('CONTATO_RECEBIDO',interesse);
  end loop;
  insert into articles(title,slug,summary,body,published_at) values
    ('Como separar os documentos para uma consulta','documentos-para-a-consulta','Organize os papéis antes de conversar com o escritório.',
      'Reúna os documentos que ajudam a situar o assunto. Ordene os acontecimentos por data e reserve as dúvidas para a consulta.',now()-interval '8 days'),
    ('O que conferir antes de revisar uma locação','revisao-de-locacao','Contrato, aditivos e histórico de comunicação ajudam na conferência.',
      'Guarde o contrato e os aditivos, marque as datas relevantes e registre as dúvidas que serão discutidas com o advogado.',now()-interval '3 days'),
    ('Rascunho de publicação','rascunho-de-homologacao','Registro interno para validar o fluxo editorial.','Rascunho fictício.',null);
  insert into audit(account_id,action,entity,entity_id) values(admin,'Dados fictícios carregados','Homologação',1);
end $$;
commit;
