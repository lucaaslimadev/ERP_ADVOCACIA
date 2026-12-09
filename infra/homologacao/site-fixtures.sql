\getenv portal_password DEMO_PORTAL_PASSWORD
insert into "User" ("id","name","email","passwordHash","updatedAt") values
('demo-site-user-1','Marina de Almeida','marina@example.test',crypt(:'portal_password',gen_salt('bf',10)),now()),
('demo-site-user-2','Rafael Monteiro','rafael@example.test',null,now()),
('demo-site-user-3','Camila Duarte','camila@example.test',null,now());
insert into "Client" ("id","userId","notes","updatedAt")
select 'demo-site-client-'||n,'demo-site-user-'||n,'Cadastro fictício para homologação.',now()
from generate_series(1,3) n;
insert into "LegalProcess" ("id","clientId","numeroCnj","numeroLimpo","tribunal","tribunalEndpointAlias","title",
    "internalStatus","clientSummary","area","updatedAt")
select 'demo-site-process-'||n,'demo-site-client-'||n,
       lpad(n::text,7,'0')||'-00.2026.8.26.0000',lpad(n::text,7,'0')||'0020268260000',
       'TJSP','api_publica_tjsp', (array['Revisão de contrato de locação','Regularização de matrícula','Análise de vínculo de trabalho'])[n],
       'Em análise','Caso fictício, sem vínculo com um processo real.',
       (array['Imobiliário','Imobiliário','Trabalhista'])[n],now()
from generate_series(1,3) n;
insert into "ProcessMovement" ("id","processId","movementDate","originalDescription","simplifiedSummary","source","visibleToClient","approvedByLawyer","updatedAt")
select 'demo-site-movement-'||n,'demo-site-process-'||n,now()-interval '2 days',
       'Registro manual de exemplo.','A equipe recebeu a documentação inicial.','MANUAL',true,true,now()
from generate_series(1,3) n;
