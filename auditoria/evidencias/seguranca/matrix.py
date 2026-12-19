from h import *
import json
ids=json.load(open("ids.json")); P=json.load(open("users.json"))
jb=S(); jb.login(P["jurb"]["email"],P["jurb"]["pw"])
if not ids["B"].get("time"):
    print(jb.j("POST","/api/horas",{"caseId":ids["B"]["case"],"workDate":"2026-12-10","minutes":60,"description":"horas B"}))
    c,t=jb.j("GET","/api/horas"); ids["B"]["time"]=t["entries"][0]["id"]; json.dump(ids,open("ids.json","w"),indent=1)
B=ids["B"]; A=ids["A"]
tpl=1
E=[ # (label, method, path, body, expected per role dict key->'P'/'N')
("GET /api/work","GET","/api/work",None),
("GET /api/cases/{B}","GET",f"/api/cases/{B['case']}",None),
("PUT /api/cases/{B}","PUT",f"/api/cases/{B['case']}",{"title":"SEG Processo sigiloso B","cnj":"","area":"Cível","notes":"x","shared":True,"status":"Em andamento"}),
("POST /api/cases/{B}/updates","POST",f"/api/cases/{B['case']}/updates",{"description":"invasor","shared":False}),
("POST /api/tasks caseB","POST","/api/tasks",{"caseId":B['case'],"title":"invasor","dueOn":"2026-12-30","kind":"Tarefa"}),
("PUT /api/tasks/{B}/complete","PUT",f"/api/tasks/{B['tasks'][0]}/complete",None),
("GET /api/documents/{B interno}/download","GET",f"/api/documents/{B['docs'][1][0]}/download",None),
("GET /api/documents/{B publico}/download","GET",f"/api/documents/{B['docs'][0][0]}/download",None),
("PUT /api/documents/{B}/sharing","PUT",f"/api/documents/{B['docs'][1][0]}/sharing",{"shared":False}),
("GET /api/clients/{B}","GET",f"/api/clients/{B['client']}",None),
("PUT /api/clients/{B}/whatsapp","PUT",f"/api/clients/{B['client']}/whatsapp",{"optin":False}),
("POST /api/clients/{B}/interactions","POST",f"/api/clients/{B['client']}/interactions",{"channel":"Telefone","happenedAt":"2026-12-10T10:00:00-03:00","subject":"x","description":"x"}),
("GET /api/leads/{B}","GET",f"/api/leads/{B['lead']}",None),
("PUT /api/support/{B}","PUT",f"/api/support/{B['support']}",{"status":"Em atendimento","reply":""}),
("GET /api/invoices/{B}/receipts","GET",f"/api/invoices/{B['invoices'][0]}/receipts",None),
("PUT /api/invoices/{B}/link","PUT",f"/api/invoices/{B['invoices'][1]}/link",{"url":"https://exemplo.test/pagar"}),
("GET /api/invoices/{B}/cobranca","GET",f"/api/invoices/{B['invoices'][0]}/cobranca",None),
("POST /api/expenses","POST","/api/expenses",{"description":"x","category":"Operacional","amount":1,"dueOn":"2026-12-30"}),
("PUT /api/contracts/{B}/send","PUT",f"/api/contracts/{B['contract']}/send",None),
("GET /api/horas","GET","/api/horas",None),
("PUT /api/horas/{B entry}","PUT",f"/api/horas/{B['time']}",{"caseId":B['case'],"workDate":"2026-12-10","minutes":1,"description":"x"}),
("GET /api/intimacoes","GET","/api/intimacoes",None),
("GET /api/modelos","GET","/api/modelos",None),
("POST /api/modelos/{1}/gerar clientB","POST",f"/api/modelos/{tpl}/gerar",{"clientId":B['client']}),
("POST /api/modelos/{1}/gerar caseB","POST",f"/api/modelos/{tpl}/gerar",{"caseId":B['case']}),
("GET /api/search?q=SEG","GET","/api/search?q=SEG",None),
("GET /api/conflitos?termo=SEG","GET","/api/conflitos?termo=SEG%20Cliente",None),
("GET /api/assinaturas?caseId=B","GET",f"/api/assinaturas?caseId={B['case']}",None),
("GET /api/integracoes","GET","/api/integracoes",None),
("GET /api/portal","GET","/api/portal",None),
("GET /api/editorial/articles","GET","/api/editorial/articles",None),
("GET /api/whatsapp/mensagens","GET","/api/whatsapp/mensagens",None),
("POST /api/team","POST","/api/team",{"name":"x","email":"x@x.test","role":"ADMIN","password":"short"}),
]
actors={}
for k in ["jura","fin","edi","clia"]:
    s=S(); c,_=s.login(P[k]["email"],P[k]["pw"]); assert c==204; actors[k]=s
anon=S(); anon.refresh(); actors["anon"]=anon
out=[]
for lab,m,p,b in E:
    row=[lab]
    for k,s in actors.items():
        c,t,h=s.raw(m,p,b)
        snippet=t[:120].decode("utf8","replace").replace("\n"," ")
        row.append((c,snippet))
    out.append(row)
    print(lab, " | ".join(f"{k}:{r[0]}" for k,r in zip(actors,row[1:])))
json.dump(out,open("matrix.json","w"),ensure_ascii=False,indent=0)
