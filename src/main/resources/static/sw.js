self.addEventListener('install', event => event.waitUntil(self.skipWaiting()));
self.addEventListener('activate', event => event.waitUntil(self.clients.claim()));

self.addEventListener('fetch', event => {
  const url = new URL(event.request.url);
  if (event.request.mode !== 'navigate' || url.origin !== self.location.origin || url.pathname !== new URL(self.registration.scope).pathname) return;
  event.respondWith(fetch(event.request).catch(() => new Response(
    '<!doctype html><html lang="pt-BR"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="theme-color" content="#14130f"><title>Sem conexão</title><style>body{margin:0;min-height:100svh;display:grid;place-items:center;background:#14130f;color:#e9e4d8;font:16px/1.5 system-ui,sans-serif;padding:24px}main{max-width:22rem;text-align:center}h1{font-size:1.6rem;margin:0 0 .5rem;color:#fff}p{color:#a7a092}a{display:inline-block;margin-top:1rem;padding:.8rem 1.4rem;border-radius:7px;background:#f4efe2;color:#14130f;text-decoration:none;font-weight:600}</style><main><h1>Sem conexão</h1><p>Verifique a internet do aparelho e tente de novo. Seus dados continuam salvos no escritório.</p><a href="./">Tentar novamente</a></main></html>',
    {headers:{'Content-Type':'text/html; charset=utf-8','Cache-Control':'no-store'}}
  )));
});

self.addEventListener('push',event => {
  event.waitUntil(self.registration.showNotification('ERP Jurídico',{
    body:'Há novos avisos. Entre para consultar a central.',
    icon:new URL('portal/icon-192.png',self.registration.scope).href,
    tag:'office-updates'
  }));
});
self.addEventListener('notificationclick',event=>{
  event.notification.close();
  event.waitUntil(self.clients.openWindow(new URL('#avisos',self.registration.scope).href));
});
