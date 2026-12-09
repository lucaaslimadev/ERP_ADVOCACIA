alter table contracts add column status text not null default 'Ativo'
  check(status in ('Rascunho','Aguardando assinatura','Assinado','Ativo','Encerrado','Cancelado'));
alter table contracts alter column status set default 'Rascunho';
alter table contracts add column first_due date;
alter table contracts add column installment_count int check (installment_count between 1 and 60);
alter table contracts add column signed_on date;
alter table contracts add column signature_reference text;
alter table contracts add column activated_by bigint references accounts;
alter table contracts add column activated_at timestamptz;
alter table contracts add column portal_visible boolean not null default false;
create index contract_client_idx on contracts(client_id,id);
create index contract_status_idx on contracts(status,id);
