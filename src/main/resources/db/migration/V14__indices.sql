-- Índices das chaves estrangeiras mais consultadas (auditoria D4/D7).
-- Para reverter: drop index receipts_invoice_idx, invoices_contract_idx, tasks_case_idx, tasks_open_idx,
--                updates_case_idx, documents_case_idx, court_notices_cnj_orphan_idx;
create index if not exists receipts_invoice_idx on receipts(invoice_id);
create index if not exists invoices_contract_idx on invoices(contract_id);
create index if not exists tasks_case_idx on tasks(case_id);
create index if not exists tasks_open_idx on tasks(due_on) where completed_at is null;
create index if not exists updates_case_idx on updates(case_id);
create index if not exists documents_case_idx on documents(case_id);
-- Vínculo de intimações pendentes ao cadastrar um processo (A-04).
create index if not exists court_notices_cnj_orphan_idx on court_notices(cnj) where case_id is null and status = 'Pendente';
