-- Substituto (co-responsável) do processo: vê e trata o processo, os prazos e as intimações como o responsável,
-- e recebe os mesmos avisos (auditoria A-03).
alter table cases add column backup_id bigint references accounts;
create index cases_backup_idx on cases(backup_id) where backup_id is not null;
