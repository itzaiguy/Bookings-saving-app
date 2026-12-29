const version = 'palmstay-shell-__VERSION__'
self.addEventListener('install', (e) =>
  e.waitUntil(caches.open(version).then((cache) => cache.addAll(__ASSETS__))),
)
self.addEventListener('activate', (e) =>
  e.waitUntil(
    (async () => {
      for (const key of await caches.keys())
        if (key.startsWith('palmstay-shell-') && key !== version) await caches.delete(key)
      await self.clients.claim()
    })(),
  ),
)
self.addEventListener('fetch', (e) => {
  if (e.request.method !== 'GET' || new URL(e.request.url).origin !== self.location.origin) return
  e.respondWith(
    caches.open(version).then(async (cache) => (await cache.match(e.request)) || fetch(e.request)),
  )
})
