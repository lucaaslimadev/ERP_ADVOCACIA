-- 400 intimações pendentes fictícias (djen_id negativos) + 4600 tratadas antigas
insert into court_notices(djen_id,cnj,case_id,made_available_on,published_on,term_starts_on,status,source,body)
select -g,'VOL-'||g,(select min(id) from cases where title like 'VOL-%')+(g%2000),current_date-(g/10),current_date-(g/10),current_date-(g/10)+1,
 case when g<=400 then 'Pendente' else 'Tratada' end,'Navegador',repeat('Texto fictício de intimação. ',60)
from generate_series(1,5000) g;
analyze court_notices;
