const APP_CACHE = 'flipka-shell-v3';

const SHELL_ASSETS = [
  './',
  './index.html',
  './styles.css',
  './app.js',
  './manifest.json',
  './icon-192.png',
  './icon-512.png'
];

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(APP_CACHE).then((cache) => cache.addAll(SHELL_ASSETS))
  );
  self.skipWaiting();
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(
        keys
          .filter((k) => k !== APP_CACHE)
          .map((k) => caches.delete(k))
      )
    )
  );
  self.clients.claim();
});

self.addEventListener('fetch', (event) => {
  if (event.request.method !== 'GET') return;
  const url = new URL(event.request.url);

  // Catalog & deck downloads always go straight to the network (installed decks are stored offline in IndexedDB)
  if (url.pathname.includes('/decks/') && url.pathname.endsWith('.json')) {
    event.respondWith(fetch(event.request, { cache: 'no-store' }));
    return;
  }

  // Network-first with offline cache fallback for app shell so GitHub Pages updates apply promptly
  if (url.origin === self.location.origin) {
    event.respondWith(
      fetch(event.request)
        .then((res) => {
          if (res && res.status === 200 && res.type === 'basic') {
            const copy = res.clone();
            const cleanUrl = url.origin + url.pathname;
            caches.open(APP_CACHE).then((cache) => cache.put(cleanUrl, copy));
          }
          return res;
        })
        .catch(() => {
          const cleanUrl = url.origin + url.pathname;
          return caches.match(cleanUrl).then((cached) => cached || caches.match(event.request) || caches.match('./index.html'));
        })
    );
  }
});
