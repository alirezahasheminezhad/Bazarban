// shortcut: فقط پوسته‌ی برنامه کش می‌شود (داده‌ی قیمت در localStorage نگه‌داری می‌شود)؛ با تغییر فایل‌ها نسخه VER را بالا ببرید.
const VER = 'bzb-app-v4';
const SHELL = ['./', 'index.html', 'history.js', 'history-full.js', 'manifest.webmanifest', 'fonts/Vazirmatn.woff2', 'icons/icon-192.png', 'icons/icon-512.png'];

self.addEventListener('install', e => e.waitUntil(caches.open(VER).then(c => c.addAll(SHELL)).then(() => self.skipWaiting())));
self.addEventListener('activate', e => e.waitUntil(
  caches.keys().then(ks => Promise.all(ks.filter(k => k !== VER).map(k => caches.delete(k)))).then(() => self.clients.claim())
));
self.addEventListener('fetch', e => {
  const u = new URL(e.request.url);
  if (e.request.method !== 'GET' || u.origin !== location.origin) return;  // داده‌ی GitHub همیشه از شبکه
  e.respondWith(fetch(e.request).then(r => { const cp = r.clone(); caches.open(VER).then(c => c.put(e.request, cp)); return r; }).catch(() => caches.match(e.request)));
});
