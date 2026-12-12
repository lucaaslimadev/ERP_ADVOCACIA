self.addEventListener('install', event => event.waitUntil(self.skipWaiting()));
self.addEventListener('activate', event => event.waitUntil(self.clients.claim()));

self.addEventListener('fetch', event => {
  const url = new URL(event.request.url);
  if (event.request.mode !== 'navigate' || url.origin !== self.location.origin || url.pathname !== new URL(self.registration.scope).pathname) return;
  event.respondWith(fetch(event.request).catch(() => new Response(
    '<!doctype html><html lang="pt-BR"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>ERP offline</title><main><h1>Sem conexão</h1><p>Conecte-se à internet para acessar o ERP.</p><a href="./">Tentar novamente</a></main></html>',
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
