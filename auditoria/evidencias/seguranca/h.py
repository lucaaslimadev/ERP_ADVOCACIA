import urllib.request, urllib.parse, http.cookiejar, json, os, sys
BASE="http://localhost:14201"
ENV={}
for l in open("/Users/lucasmatheusdelima/Documents/Codex/2026-12-11/https-github-com-rafaelmpcaconde-alt-advocaciadanilo/outputs/advocaciaDanilo/auditoria/.env.auditoria"):
    if "=" in l and not l.startswith("#"):
        k,v=l.strip().split("=",1); ENV[k]=v
class NoRedir(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,*a,**k): return None
class S:
    def __init__(s):
        s.jar=http.cookiejar.CookieJar()
        s.op=urllib.request.build_opener(urllib.request.HTTPCookieProcessor(s.jar),NoRedir)
        s.csrf=None
    def raw(s,method,path,data=None,headers=None,ctype="application/json"):
        h=dict(headers or {})
        if s.csrf: h["X-XSRF-TOKEN"]=s.csrf
        body=None
        if data is not None:
            if isinstance(data,(bytes,)): body=data
            elif ctype=="application/json": body=json.dumps(data).encode()
            else: body=urllib.parse.urlencode(data).encode()
            h["Content-Type"]=ctype
        r=urllib.request.Request(BASE+path,data=body,method=method,headers=h)
        try:
            resp=s.op.open(r); code=resp.status; txt=resp.read(); hdr=resp.headers
        except urllib.error.HTTPError as e:
            code=e.code; txt=e.read(); hdr=e.headers
        return code,txt,hdr
    def j(s,method,path,data=None):
        c,t,h=s.raw(method,path,data)
        try: return c,json.loads(t) if t else None
        except Exception: return c,t[:300]
    def refresh(s):
        c,t,h=s.raw("GET","/api/session"); s.csrf=json.loads(t)["csrf"]; return json.loads(t)
    def login(s,u,p,code=None):
        s.refresh()
        d={"username":u,"password":p}
        if code: d["code"]=code
        c,t,h=s.raw("POST","/login",d,ctype="application/x-www-form-urlencoded")
        s.refresh()
        return c,t
def admin():
    s=S(); print("admin login",s.login(ENV["ADMIN_EMAIL"],ENV["ADMIN_PASSWORD"])[0]); return s
