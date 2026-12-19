from h import *; import json, datetime
ids=json.load(open("ids.json")); P=json.load(open("users.json")); B=ids["B"]
a=admin(); ja=S(); ja.login(P["jura"]["email"],P["jura"]["pw"]); jb=S(); jb.login(P["jurb"]["email"],P["jurb"]["pw"])
jaid=ja.refresh()["id"]
cnj="0000123-45.2026.8.26.0100"


mon=ids.get("monitorA",2)
today=datetime.date.today().isoformat()
item={"id":991234571,"numero_processo":"00001234520268260100","data_disponibilizacao":today,"siglaTribunal":"TJSP","nomeOrgao":"Vara forjada","tipoComunicacao":"Intimação","texto":"Texto forjado por A","ativo":True}
print("A importa intimacao forjada p/ CNJ de B", ja.j("POST",f"/api/intimacoes/monitores/{mon}/importacao",{"items":[item],"until":today}))
c,l=ja.j("GET","/api/intimacoes")
mine=[n for n in l["notices"] if n["djen_id"]==991234571]; print("A ve:",[(n["id"],n["case_id"],n["case_title"]) for n in mine])
nid=mine[0]["id"]
c,d=jb.j("GET",f"/api/cases/{B['case']}"); print("caso B updates:",[u["description"][:60] for u in d["updates"]][:2],"tasks:",[(t["title"],t["completed_at"]) for t in d["tasks"]])
print("A descarta", ja.j("PUT",f"/api/intimacoes/{nid}/tratamento",{"action":"descartar","notes":"descartada por A"}))
c,d=jb.j("GET",f"/api/cases/{B['case']}"); print("tasks B depois:",[(t["title"],t["completed_at"]) for t in d["tasks"]])
# cancel-flag poisoning of existing notice (djen_id -1 belongs to other monitor)
c,l=a.j("GET","/api/intimacoes"); tgt=[n for n in l["notices"] if not n["cancelled"] and n["monitor_id"]!=mon and n["djen_id"]>0]
print("alvo", [(n["id"],n["djen_id"],n["cancelled"]) for n in tgt[:1]])
if tgt:
    t=tgt[0]; it={"id":t["djen_id"],"numero_processo":"00009999920268260100","data_disponibilizacao":today,"ativo":False}
    print("A marca cancelada", ja.j("POST",f"/api/intimacoes/monitores/{mon}/importacao",{"items":[it],"until":today}))
    c,l=a.j("GET","/api/intimacoes"); print("depois:",[(n["id"],n["cancelled"]) for n in l["notices"] if n["id"]==t["id"]])
# conflitos leak
print(json.dumps(ja.j("GET","/api/conflitos?termo=SEG%20Parte")[1],ensure_ascii=False))
ids["notice_forged"]=nid; ids["monitorA"]=mon; json.dump(ids,open("ids.json","w"),indent=1)
