-- Quem enviou cada intimação importada pelo navegador e divergências entre envios do mesmo id do DJEN (B1).
alter table court_notices add column imported_by bigint references accounts;
alter table court_notices add column disputed_at timestamptz;
alter table court_notices add column dispute_note text not null default '';
