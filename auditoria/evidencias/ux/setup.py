# Cria usuarios de teste (JURIDICO, FINANCEIRO, EDITOR, CLIENTE) no ambiente de auditoria.
import json, re, secrets, sys, pathlib
from playwright.sync_api import sync_playwright
B='http://localhost:14201'; root=pathlib.Path(__file__).resolve().parents[2]
env=dict(l.split('=',1) for l in (root/'.env.auditoria').read_text().splitlines() if '=' in l and not l.startswith('#'))
out=pathlib.Path(__file__).parent/'usuarios.json'
def login(rq,u,p):
    s=rq.get(B+'/api/session').json(); tok=s.get('csrf') or s.get('token')
    r=rq.post(B+'/login',form={'username':u,'password':p},headers={'X-XSRF-TOKEN':csrf(rq)}); return r.status
def csrf(rq):
    for c in rq.storage_state()['cookies']:
        if c['name']=='XSRF-TOKEN': return c['value']
with sync_playwright() as p:
    rq=p.request.new_context(); rq.get(B+'/api/session')
    print('login admin',login(rq,env['ADMIN_EMAIL'],env['ADMIN_PASSWORD']))
    users={}
    for role in ['JURIDICO','FINANCEIRO','EDITOR']:
        em=f'ux.{role.lower()}@auditoria.test'; pw='UxAud-'+secrets.token_urlsafe(12)
        r=rq.post(B+'/api/team',data={'name':f'UX {role.title()}','email':em,'role':role,'password':pw},headers={'X-XSRF-TOKEN':csrf(rq)})
        print(role,r.status,r.text()[:150]); users[role]={'email':em,'password':pw}
    r=rq.post(B+'/api/clients',data={'personType':'PF','name':'Cliente UX Auditoria','email':'ux.cliente@auditoria.test','phone':'14999990000'},headers={'X-XSRF-TOKEN':csrf(rq)})
    print('client',r.status,r.text()[:200])
    cid=json.loads(r.text()).get('id') if r.ok and r.text() else None
    if not cid:
        cl=rq.get(B+'/api/work').json()['clients']; cid=[c for c in cl if c.get('email')=='ux.cliente@auditoria.test'][0]['id']
    r=rq.post(B+f'/api/clients/{cid}/invite',headers={'X-XSRF-TOKEN':csrf(rq)}); print('invite',r.status)
    tok=r.json()['url'].split('convite=')[1]; pw='UxCli-'+secrets.token_urlsafe(12)
    r=rq.post(B+'/api/activate',data={'token':tok,'password':pw},headers={'X-XSRF-TOKEN':csrf(rq)}); print('activate',r.status,r.text()[:100])
    users['CLIENTE']={'email':'ux.cliente@auditoria.test','password':pw,'client_id':cid}

    out.write_text(json.dumps(users,indent=1))
