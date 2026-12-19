import json,secrets,pathlib
from playwright.sync_api import sync_playwright
exec(open('setup.py').read().split('with sync_playwright')[0])
u=json.loads(out.read_text()); u.pop('ADMIN',None)
with sync_playwright() as p:
    rq=p.request.new_context(); rq.get(B+'/api/session'); login(rq,env['ADMIN_EMAIL'],env['ADMIN_PASSWORD']); rq.get(B+'/api/session')
    pw='UxAud-'+secrets.token_urlsafe(12)
    r=rq.post(B+'/api/team',data={'name':'UX Juridico','email':'ux.juridico@auditoria.test','role':'JURIDICO','password':pw},headers={'X-XSRF-TOKEN':csrf(rq)}); print(r.status)
    u['JURIDICO']['password']=pw
out.write_text(json.dumps(u,indent=1))
