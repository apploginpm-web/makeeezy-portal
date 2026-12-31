// Cache only public static assets. A failed login or private read never falls back to old data.
const CACHE='makeeezy-academy-public-50';
self.addEventListener('install',e=>e.waitUntil(self.skipWaiting()));
self.addEventListener('activate',e=>e.waitUntil((async()=>{
 for(const k of await caches.keys())if(k.startsWith('makeeezy-academy-')&&k!==CACHE)await caches.delete(k);
 await self.clients.claim();
})()));
self.addEventListener('fetch',e=>{
 const r=e.request, u=new URL(r.url);
 if(r.method!=='GET'||u.origin!==self.location.origin||r.headers.has('Authorization'))return;
 const assets=new URL('assets/',self.registration.scope);
 if(!u.href.startsWith(assets.href)||!/[.](png|webp|jpg|js)$/i.test(u.pathname)||u.search)return;
 e.respondWith((async()=>{
  const c=await caches.open(CACHE);
  try{
   const result=await fetch(r);
   if(result.ok&&result.type==='basic'&&!result.redirected)await c.put(r,result.clone());
   return result;
  }catch(e){return await c.match(r)||Response.error();}
 })());
});
self.addEventListener('notificationclick',e=>{e.notification.close();e.waitUntil(clients.openWindow('./'))});
