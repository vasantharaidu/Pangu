const CACHE_NAME = "pangu-pwa-v1.0.43";
const APP_SHELL = [
  "/",
  "/index.html",
  "/manifest.webmanifest",
  "/css/styles.css",
  "/js/firebase-config.js",
  "/js/themes.js",
  "/js/accounting.js",
  "/js/dom.js",
  "/js/reports.js",
  "/js/repository.js",
  "/js/charts.js",
  "/js/modals.js",
  "/js/views-group.js",
  "/js/csv-importer.js",
  "/js/upi-qr.js",
  "/js/sound-engine.js",
  "/js/app.js",
  "/assets/themes/doomsday-symbols-bg.jpg",
  "/assets/themes/christmas-winter-bg.jpg",
  "/assets/themes/new-year-bg.jpg",
  "/assets/themes/pongal-harvest-bg.jpg",
  "/assets/themes/diwali-lights-bg.jpg",
  "/icons/icon-180.png",
  "/icons/icon-192.png",
  "/icons/icon-512.png"
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) => cache.addAll(APP_SHELL))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(
        keys.filter((key) => key !== CACHE_NAME).map((key) => caches.delete(key))
      ))
      .then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  const { request } = event;
  if (request.method !== "GET") return;

  const url = new URL(request.url);
  if (url.origin !== self.location.origin) return;
  if (url.pathname.startsWith("/.well-known/") || url.pathname.startsWith("/__/")) return;
  if (url.pathname === "/version.json") return;

  if (request.mode === "navigate") {
    event.respondWith(
      fetch(request)
        .then((response) => {
          const clone = response.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put("/index.html", clone)).catch(() => {});
          return response;
        })
        .catch(() => caches.match("/index.html"))
    );
    return;
  }

  event.respondWith(
    caches.match(request).then((cached) => {
      if (cached) return cached;
      return fetch(request).then((response) => {
        if (response && response.ok && response.type === "basic") {
          const clone = response.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(request, clone)).catch(() => {});
        }
        return response;
      });
    })
  );
});
