# Captura de telas, modais, estados e checagens de acessibilidade (frente C).
import json, sys, pathlib, re, time
from playwright.sync_api import sync_playwright
B='http://localhost:14201'; here=pathlib.Path(__file__).parent; root=here.parents[1]
SS=root/'screenshots'; SS.mkdir(exist_ok=True)
env=dict(l.split('=',1) for l in (root/'.env.auditoria').read_text().splitlines() if '=' in l and not l.startswith('#'))
users=json.loads((here/'usuarios.json').read_text()); users['ADMIN']={'email':env['ADMIN_EMAIL'],'password':env['ADMIN_PASSWORD']}
W=[1920,1366,768,390]
SKIP={'nav','logout','install','holiday-remove','party-remove','open-case','more','search-contract','forgot','download'}
report={}
AXE='https://cdnjs.cloudflare.com/ajax/libs/axe-core/4.10.2/axe.min.js'
only=sys.argv[1:] or ['ADMIN','JURIDICO','FINANCEIRO','EDITOR','CLIENTE']
def shot(page,name,full=True):
    f=SS/f'{name}.png'
    m=page.evaluate('({sw:document.documentElement.scrollWidth,iw:innerWidth,h:document.documentElement.scrollHeight,rows:document.querySelectorAll("main tr").length})')
    if full and m['h']>6000: page.screenshot(path=str(f),full_page=True,clip={'x':0,'y':0,'width':m['iw'],'height':6000}); m['cortado']=True
    else: page.screenshot(path=str(f),full_page=full)
    report.setdefault('shots',{})[name]=m; return m
def settle(page):
    try: page.wait_for_load_state('networkidle',timeout=8000)
    except: pass
    page.wait_for_timeout(400)
def a11y(page):
    return page.evaluate('''()=>{
     const r={unlabeled:[],noname:[]};
     document.querySelectorAll('input:not([type=hidden]),select,textarea').forEach(i=>{
       const ok=(i.id&&document.querySelector('label[for="'+i.id+'"]'))||i.closest('label')||i.getAttribute('aria-label')||i.getAttribute('aria-labelledby');
       if(!ok) r.unlabeled.push((i.name||i.id||i.type)+'');});
     document.querySelectorAll('button,a,[role=button]').forEach(b=>{
       const n=(b.innerText||'').trim()||b.getAttribute('aria-label')||b.getAttribute('title');
       if(!n && b.offsetParent) r.noname.push(b.outerHTML.slice(0,120));});
     return r;}''')
def axe(page,label):
    try:
        if not page.evaluate('!!window.axe'): page.add_script_tag(url=AXE)
        res=page.evaluate('axe.run(document,{resultTypes:["violations"]}).then(r=>r.violations.map(v=>({id:v.id,impact:v.impact,n:v.nodes.length,help:v.help,ex:v.nodes.slice(0,3).map(x=>x.target.join(" ")+" | "+(x.any[0]||{}).message)})))')
        report.setdefault('axe',{})[label]=res
    except Exception as ex: report.setdefault('axe',{})[label]=str(ex)[:200]
def login(page,path,u):
    page.goto(B+path); settle(page)
    page.fill('input[name=username]',u['email']); page.fill('input[name=password]',u['password'])
    page.click('form button[type=submit]'); settle(page); page.wait_for_timeout(1200); settle(page)
def views_of(page):
    return page.evaluate('[...new Set([...document.querySelectorAll("aside [data-action=nav]")].map(b=>b.dataset.id))]')
def go(page,key):
    page.evaluate('k=>document.querySelector(`[data-action=nav][data-id="${k}"]`).click()',key); settle(page)
def explore_modals(page,prof,view):
    acts=page.evaluate('''s=>{const seen={};for(const b of document.querySelectorAll("main [data-action]")){const a=b.dataset.action;if(s.includes(a)||seen[a])continue;seen[a]=b.innerText.trim().slice(0,40)||b.getAttribute("aria-label");}return seen}''',list(SKIP))
    report.setdefault('actions',{})[f'{prof}-{view}']=acts
    for a in acts:
        try:
            page.evaluate('a=>document.querySelector(`main [data-action="${a}"]`).click()',a); page.wait_for_timeout(700)
            if page.evaluate('document.getElementById("dialog").open'):
                for w in (1366,390):
                    page.set_viewport_size({'width':w,'height':900}); page.wait_for_timeout(200)
                    page.screenshot(path=str(SS/f'{prof}-{view}-modal-{a}-{w}.png'))
                report.setdefault('modal_a11y',{})[f'{prof}-{view}-{a}']=page.evaluate('''()=>{const d=document.getElementById("dialog");return {title:document.getElementById("dialog-title").innerText,
                  unlabeled:[...d.querySelectorAll("input:not([type=hidden]),select,textarea")].filter(i=>!((i.id&&d.querySelector('label[for="'+i.id+'"]'))||i.closest("label")||i.getAttribute("aria-label"))).map(i=>i.name),
                  focus:document.activeElement&&document.activeElement.outerHTML.slice(0,80)}}''')
                page.set_viewport_size({'width':1366,'height':900})
                page.evaluate('document.getElementById("dialog").close()')
            elif page.evaluate('location.pathname')!='/' and prof!='CLIENTE':
                page.goto(B+'/'); settle(page); go(page,view)
            # se a acao trocou de tela, volte
            if view!='case' and page.evaluate('!!document.querySelector("main h1")'):
                pass
        except Exception as ex: report.setdefault('errs',[]).append(f'{prof}-{view}-{a}: {ex}'[:200])
    # volta para a view
with sync_playwright() as p:
    br=p.chromium.launch()
    for prof in only:
        u=users[prof]; ctx=br.new_context(viewport={'width':1366,'height':900},locale='pt-BR'); page=ctx.new_page()
        errs=[]; page.on('console',lambda m: m.type=='error' and errs.append(m.text[:150])); page.on('pageerror',lambda e: errs.append('PAGEERR '+str(e)[:150]))
        path='/portal/' if prof=='CLIENTE' else '/'
        if prof in ('ADMIN','CLIENTE'):
            page.goto(B+path); settle(page)
            for w in W: page.set_viewport_size({'width':w,'height':900}); shot(page,f'{"portal" if prof=="CLIENTE" else "erp"}-login-{w}')
            page.set_viewport_size({'width':1366,'height':900}); axe(page,f'login-{prof}')
        login(page,path,u)
        if prof in ('CLIENTE','EDITOR'):
            nm='portal' if prof=='CLIENTE' else 'editorial'
            for w in W: page.set_viewport_size({'width':w,'height':900}); page.wait_for_timeout(300); shot(page,f'{prof.lower()}-{nm}-{w}')
            page.set_viewport_size({'width':1366,'height':900}); axe(page,f'{prof}-{nm}'); report.setdefault('a11y',{})[f'{prof}-{nm}']=a11y(page)
            # abre <details> do portal
            page.evaluate('document.querySelectorAll("details").forEach(d=>d.open=true)'); shot(page,f'{prof.lower()}-{nm}-expandido-1366')
            page.route(re.compile(r'.*/api/(?!session).*'),lambda r: r.continue_() if r.request.method=='GET' else r.abort())
            explore_modals(page,prof.lower(),nm)
        else:
            vs=views_of(page); report.setdefault('views',{})[prof]=vs
            page.route(re.compile(r'.*/api/(?!session).*'),lambda r: r.continue_() if r.request.method=='GET' else r.abort())
            for v in vs+['case']:
                if v=='case':
                    go(page,'cases') if 'cases' in vs else None
                    if not page.evaluate('!!document.querySelector("[data-action=open-case]")'): continue
                    page.evaluate('document.querySelector("[data-action=open-case]").click()'); settle(page)
                else: go(page,v)
                for w in W:
                    page.set_viewport_size({'width':w,'height':900}); page.wait_for_timeout(300); shot(page,f'{prof.lower()}-{v}-{w}')
                page.set_viewport_size({'width':1366,'height':900})
                axe(page,f'{prof}-{v}'); report.setdefault('a11y',{})[f'{prof}-{v}']=a11y(page)
                explore_modals(page,prof.lower(),v)
                if v=='case':
                    pass
            if prof=='ADMIN':
                # menu "Mais" no celular
                go(page,'home'); page.set_viewport_size({'width':390,'height':844}); page.wait_for_timeout(300)
                shot(page,'admin-home-celular-viewport-390',full=False)
                page.evaluate('document.querySelector("[data-action=more]")?.click()'); page.wait_for_timeout(600); page.screenshot(path=str(SS/'admin-menu-mais-390.png'))
                page.evaluate('document.getElementById("dialog").open&&document.getElementById("dialog").close()')
                page.set_viewport_size({'width':1366,'height':900})
                # teclado
                page.goto(B+'/'); settle(page); seq=[]
                for i in range(30):
                    page.keyboard.press('Tab')
                    seq.append(page.evaluate('''()=>{const a=document.activeElement,s=getComputedStyle(a);return (a.tagName+" "+(a.innerText||a.getAttribute("aria-label")||a.name||"").trim().slice(0,30)+" | outline="+s.outlineStyle+" "+s.outlineWidth+" "+s.outlineColor+" | shadow="+s.boxShadow.slice(0,40))}'''))
                    if i in (2,8): page.screenshot(path=str(SS/f'admin-foco-teclado-tab{i+1}-1366.png'))
                report['keyboard']=seq
        report.setdefault('console',{})[prof]=errs[:30]
        ctx.close()
    # estados: erro, carregamento
    ctx=br.new_context(viewport={'width':1366,'height':900}); page=ctx.new_page(); login(page,'/',users['ADMIN'])
    page.route('**/api/work*',lambda r: r.abort()); page.reload(); settle(page); shot(page,'admin-estado-erro-api-work-1366')
    page.unroute('**/api/work*')
    page.route('**/api/work*',lambda r: (time.sleep(4), r.continue_())); page.goto(B+'/'); page.wait_for_timeout(1200); shot(page,'admin-estado-carregando-1366',full=False)
    page.unroute('**/api/work*'); settle(page)
    page.route(re.compile(r'.*/api/(?!session).*'),lambda r: r.continue_() if r.request.method=='GET' else r.fulfill(status=500,body='{"message":"Falha simulada"}',content_type='application/json'))
    go(page,'agenda'); report['agenda_actions']=page.evaluate('[...document.querySelectorAll("main [data-action]")].slice(0,15).map(b=>b.dataset.action+":"+b.innerText.trim().slice(0,30))')
    br.close()
(here/f'relatorio-{"-".join(only)}.json').write_text(json.dumps(report,indent=1,ensure_ascii=False))
