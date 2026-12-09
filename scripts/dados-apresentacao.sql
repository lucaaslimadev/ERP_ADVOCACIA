-- Use em um banco descartável de apresentação. Todos os nomes de clientes são fictícios.
begin;
do $$
declare
  admin_id bigint;
  client_id1 bigint;
  client_id2 bigint;
  client_id3 bigint;
  case_id1 bigint;
  case_id2 bigint;
  case_id3 bigint;
  contract_id1 bigint;
  contract_id2 bigint;
  paid_invoice bigint;
  document_id1 bigint;
begin
  if exists(select 1 from clients) then
    raise exception 'Use os dados de apresentação em um banco sem clientes.';
  end if;
  select id into strict admin_id from accounts where role='ADMIN' and enabled order by id limit 1;
  insert into clients(name,email,phone) values('Marina de Almeida','marina@example.test','(14) 90000-0101') returning id into client_id1;
  insert into clients(name,email,phone) values('Rafael Monteiro','rafael@example.test','(14) 90000-0102') returning id into client_id2;
  insert into clients(name,email,phone) values('Camila Duarte','camila@example.test','(14) 90000-0103') returning id into client_id3;
  insert into cases(client_id,owner_id,title,area,notes,shared)
    values(client_id1,admin_id,'Revisão de contrato de locação','Imobiliário',
      'Revisar cláusulas de reajuste antes da próxima reunião interna.',true) returning id into case_id1;
  insert into cases(client_id,owner_id,title,area,notes)
    values(client_id2,admin_id,'Regularização de documentação de imóvel','Imobiliário','Solicitar matrícula atualizada.')
    returning id into case_id2;
  insert into cases(client_id,owner_id,title,area)
    values(client_id3,admin_id,'Análise de vínculo de trabalho','Trabalhista') returning id into case_id3;
  insert into tasks(case_id,title,due_on,kind) values
    (case_id1,'Revisar minuta de aditivo',current_date + 2,'Prazo'),
    (case_id2,'Conferir certidões e matrícula',current_date + 4,'Tarefa'),
    (case_id3,'Reunião de conciliação',current_date + 6,'Audiência');
  insert into updates(case_id,description,shared) values
    (case_id1,'Recebemos o contrato e estamos analisando as cláusulas apresentadas.',true),
    (case_id1,'Organizar as dúvidas para a reunião interna e conferir a cláusula de garantia.',false);
  insert into documents(case_id,name,mime_type,shared)
    values(case_id1,'Resumo do atendimento.txt','text/plain',true) returning id into document_id1;
  insert into document_versions(document_id,version,payload)
    values(document_id1,1,convert_to('Exemplo fictício: recebemos o contrato e faremos a revisão das cláusulas antes da próxima reunião.', 'UTF8'));
  insert into contracts(client_id,case_id,description,total,status,portal_visible)
    values(client_id1,case_id1,'Honorários pela revisão de contrato',3600,'Ativo',true) returning id into contract_id1;
  insert into contracts(client_id,case_id,description,total,status)
    values(client_id2,case_id2,'Honorários pela regularização documental',2400,'Ativo') returning id into contract_id2;
  insert into invoices(contract_id,installment,amount,due_on)
    values(contract_id1,1,1200,current_date - 28) returning id into paid_invoice;
  insert into invoices(contract_id,installment,amount,due_on) values
    (contract_id1,2,1200,current_date + 2), (contract_id1,3,1200,current_date + 32),
    (contract_id2,1,1200,current_date - 3), (contract_id2,2,1200,current_date + 27);
  insert into receipts(invoice_id,amount,method,paid_on) values(paid_invoice,1200,'Pix',current_date - 28);
  insert into expenses(description,category,amount,due_on,paid_on) values
    ('Certidão atualizada','Custa processual',94.50,current_date - 2,current_date - 2),
    ('Diligência de conferência','Operacional',180,current_date + 5,null);
  insert into leads(external_id,name,email,phone,source)
    values('apresentacao-site-1','Luiza Martins','luiza@example.test','(14) 90000-0104','Formulário do site');
  insert into articles(title,slug,summary,body) values
    ('O que separar antes de revisar um contrato de locação','documentos-para-revisar-contrato',
     'Uma lista inicial de documentos que ajuda a organizar a conversa com o escritório.',
     'Separe o contrato atual, os aditivos e os comprovantes de comunicação entre as partes. Registre também as datas de vencimento e as mudanças acordadas ao longo da locação.');
end $$;
commit;
