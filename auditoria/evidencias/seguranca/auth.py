from h import *; import json, time, secrets
ids=json.load(open("ids.json")); P=json.load(open("users.json"))
print("== cabecalhos /")
c,t,h=S().raw("GET","/"); print(c, {k:v for k,v in h.items()})
print("== cabecalhos download doc HTML (cliente A)")
cl=S(); cl.login(P["clia"]["email"],P["clia"]["pw"])
c,t,h=cl.raw("GET",f"/api/documents/{ids['A']['docs'][0][0]}/download"); print(c, h.get("Content-Type"), h.get("Content-Disposition"), h.get("X-Content-Type-Options"))
print("== CORS")
c,t,h=cl.raw("GET","/api/portal",headers={"Origin":"https://evil.example"}); print(c, h.get("Access-Control-Allow-Origin"))
print("== CSRF sem token")
s2=S(); s2.login(P["clia"]["email"],P["clia"]["pw"]); s2.csrf=None
print(s2.j("POST","/api/portal/requests",{"subject":"x","message":"x"})[0])
print("== logout invalida sessao")
s3=S(); s3.login(P["fin"]["email"],P["fin"]["pw"]); old=[ (c.name,c.value) for c in s3.jar]
s3.raw("POST","/logout"); print("apos logout", s3.j("GET","/api/work")[0])
s4=S(); 
for n,v in old:
    import http.cookiejar
s4.jar=s3.jar
print("== enumeracao login")
def tlogin(u,p):
    s=S(); t0=time.time(); c,b=s.login(u,p); return c,b,round(time.time()-t0,3)
for u in ["naoexiste@auditoria.test",P["jurb"]["email"]]:
    print(u.split('@')[0][:8], [tlogin(u,"senhaerrada123")[2] for _ in range(3)])
print("== bloqueio (conta jurb, 5 erros)")
for i in range(6): r=tlogin(P["jurb"]["email"],"errada"+str(i)); 
print("6a tentativa:", r[0], r[1][:200])
print("senha certa com bloqueio:", tlogin(P["jurb"]["email"],P["jurb"]["pw"])[:2])
print("inexistente apos 6:", [tlogin("naoexiste@auditoria.test","x"+str(i))[1][:80] for i in range(6)][-1])
a=admin(); c,w=a.j("GET","/api/work"); jb=[t for t in w["team"] if t["email"]==P["jurb"]["email"]][0]; print("desbloqueio", a.j("PUT",f"/api/team/{jb['id']}/desbloquear"))
print("== convite reutilizado")
s=S(); s.refresh(); print(s.j("POST","/api/activate",{"token":ids["A"]["invite_token"],"password":"OutraSenha12345"}))
print("== esqueci senha (mail nao configurado)")
print(s.j("POST","/api/public/senha/esqueci",{"email":"x@x.test"}))
print("== senha antiga apos troca: session_version")
s5=S(); s5.login(P["fin"]["email"],P["fin"]["pw"]); s6=S(); s6.login(P["fin"]["email"],P["fin"]["pw"])
npw="N"+secrets.token_urlsafe(16); print(s5.j("PUT","/api/conta/senha",{"current":P["fin"]["pw"],"password":npw}))
print("outra sessao apos troca:", s6.j("GET","/api/work")[0], " mesma:", s5.j("GET","/api/work")[0])
P["fin"]["pw"]=npw; json.dump(P,open("users.json","w"))
print("== 2FA inicio sem senha")
print(s5.j("POST","/api/conta/2fa/inicio")[0] if s5.j("GET","/api/conta")[0]==200 else "sessao propria invalidada")
