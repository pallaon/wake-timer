const cacheName = 'wake-timer-v7'
const files = ['./', './index.html', './manifest.webmanifest', './icon-192.png', './icon-512.png']
self.addEventListener('install', event => {
  event.waitUntil(caches.open(cacheName).then(cache => cache.addAll(files)))
})
self.addEventListener('fetch', event => {
  const url = new URL(event.request.url)
  if (!files.some(file => new URL(file, self.registration.scope).href === url.href)) return
  event.respondWith(fetch(event.request).catch(() => caches.match(event.request)))
})
