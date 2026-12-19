-- Volume FICTÍCIO apenas no banco erp-auditoria (marcador: 'VOL-')
insert into clients(name,email) select 'VOL-Cliente '||g,'vol'||g||'@exemplo.test' from generate_series(1,1000) g;
insert into cases(client_id,owner_id,title,area) select (select min(id) from clients where name like 'VOL-%')+(g%1000),1,'VOL-Processo '||g,'Cível' from generate_series(1,2000) g;
insert into tasks(case_id,title,due_on,kind,completed_at) select c.id,'VOL-Tarefa',current_date+(random()*400-200)::int,'Prazo',case when random()<0.7 then now() end from cases c, generate_series(1,10) where c.title like 'VOL-%';
insert into updates(case_id,description) select c.id,'VOL-Andamento '||g from cases c, generate_series(1,10) g where c.title like 'VOL-%';
insert into contracts(client_id,description,total) select id,'VOL-Contrato',12000 from clients where name like 'VOL-%';
insert into invoices(contract_id,installment,amount,due_on) select c.id,g,1000,current_date+g*30 from contracts c, generate_series(1,12) g where c.description='VOL-Contrato';
insert into receipts(invoice_id,amount,method,paid_on) select id,1000,'Pix',current_date from invoices i where installment<=4 and contract_id in (select id from contracts where description='VOL-Contrato');
analyze;
