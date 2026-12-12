-- Quem concluiu cada compromisso (para conferência e para reabrir um prazo concluído por engano).
alter table tasks add column completed_by bigint references accounts;
