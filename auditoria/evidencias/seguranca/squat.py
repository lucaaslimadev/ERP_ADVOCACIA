from h import *; import json, datetime
ids=json.load(open("ids.json")); P=json.load(open("users.json"))
ja=S(); ja.login(P["jura"]["email"],P["jura"]["pw"]); a=admin()
today=datetime.date.today()
fake={"id":991234600,"numero_processo":"00099887720268260100","data_disponibilizacao":(today-datetime.timedelta(days=40)).isoformat(),"tipoComunicacao":"Edital","texto":"conteudo irrelevante","ativo":False}
print("A (JURIDICO) registra antes o id DJEN com dados falsos:", ja.j("POST",f"/api/intimacoes/monitores/{ids['monitorA']}/importacao",{"items":[fake],"until":today.isoformat()}))
real={"id":991234600,"numero_processo":"00001234520268260100","data_disponibilizacao":today.isoformat(),"tipoComunicacao":"Intimação","texto":"INTIMAÇÃO REAL: prazo de 5 dias","ativo":True}
print("chegada da intimação real (simulada via monitor do admin):", a.j("POST","/api/intimacoes/monitores/1/importacao",{"items":[real],"until":today.isoformat()}))
