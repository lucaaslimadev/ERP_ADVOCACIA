from h import *; import json, datetime
ids=json.load(open("ids.json")); P=json.load(open("users.json")); A=ids["A"]
X=lambda tag: f'"><img src=x onerror="(window.__xss=window.__xss||[]).push(\'{tag}\')">'
ja=S(); ja.login(P["jura"]["email"],P["jura"]["pw"]); a=admin()
r={}
c,res=ja.j("POST","/api/clients",{"name":"SEGX cliente"+X("client.name"),"email":"","phone":X("client.phone")[:40],"notes":X("client.notes")}); r["client"]=(c,res); cid=res["id"]
c,res=ja.j("POST","/api/cases",{"clientId":cid,"title":"SEGX caso"+X("case.title"),"cnj":"","area":"Cível"+X("area")[:40],"notes":X("case.notes"),"shared":True,"status":"Em andamento"}); r["case"]=(c,res); kid=res["id"]
r["upd"]=ja.j("POST",f"/api/cases/{kid}/updates",{"description":X("update"),"shared":True})
r["task"]=ja.j("POST","/api/tasks",{"caseId":kid,"title":X("task.title"),"dueOn":datetime.date.today().isoformat(),"kind":"Prazo","location":X("task.loc")[:200]})
r["party"]=ja.j("POST",f"/api/cases/{kid}/parties",{"name":X("party"),"kind":"Parte contrária","lawyer":X("party.lawyer")})
r["inter"]=ja.j("POST",f"/api/clients/{cid}/interactions",{"channel":"Telefone","happenedAt":"2026-12-10T10:00:00-03:00","subject":X("inter.subj"),"description":X("inter.desc")})
r["lead"]=ja.j("POST","/api/leads",{"name":X("lead.name"),"email":"segx.lead@auditoria.test","source":X("lead.src")[:80],"message":X("lead.msg")})
r["time"]=ja.j("POST","/api/horas",{"caseId":kid,"workDate":"2026-12-10","minutes":5,"description":X("time.desc")})
r["contract"]=a.j("POST","/api/contracts",{"clientId":cid,"caseId":kid,"description":X("contract")[:180],"total":10,"installments":1,"firstDue":"2027-01-10"})
r["expense"]=a.j("POST","/api/expenses",{"description":X("expense"),"category":"Operacional","amount":1,"dueOn":"2026-12-30"})
r["article"]=a.j("POST","/api/editorial/articles",{"title":X("article.title")[:180],"slug":"segx-artigo","summary":X("article.sum"),"body":"<script>window.__xss2=1</script>"+X("article.body"),"published":True})
today=datetime.date.today().isoformat()
item={"id":991234599,"numero_processo":"00001234520268260100","data_disponibilizacao":today,"siglaTribunal":X("court")[:20],"nomeOrgao":X("organ"),"tipoComunicacao":X("ntype")[:80],"texto":X("nbody"),"link":"javascript:alert(1)","ativo":True,"destinatarios":[{"nome":X("dest")}]}
r["notice"]=ja.j("POST",f"/api/intimacoes/monitores/{ids['monitorA']}/importacao",{"items":[item],"until":today})
cl=S(); cl.login(P["clia"]["email"],P["clia"]["pw"]); r["portalreq"]=cl.j("POST","/api/portal/requests",{"subject":X("req.subj"),"message":X("req.msg")})
print(json.dumps(r,default=str)[:2000]); ids["X"]={"client":cid,"case":kid}; json.dump(ids,open("ids.json","w"),indent=1)
