const CACHE_NAME = "pangu-pwa-v1.0.59-r1";
const APP_SHELL = [
  "/",
  "/index.html",
  "/manifest.webmanifest",
  "/css/styles.css",
  "/css/startup-splash.css",
  "/css/changelog-video.css",
  "/css/image-crop.css",
  "/css/pull-to-refresh.css",
  "/js/firebase-config.js",
  "/js/festival-calendar.js",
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
  "/js/startup-splash.js",
  "/js/changelog-video.js",
  "/js/image-crop.js",
  "/js/pull-to-refresh.js",
  "/js/app.js",
  "/assets/splash/pangu_opening_poster.jpg",
  "/assets/update/pangu_tea_kadai_poster.jpg",
  "/assets/themes/doomsday-symbols-bg.jpg",
  "/assets/themes/christmas-winter-bg.jpg",
  "/assets/themes/new-year-bg.jpg",
  "/assets/themes/pongal-harvest-bg.jpg",
  "/assets/themes/diwali-lights-bg.jpg",
  "/icons/icon-180.png",
  "/icons/icon-192.png",
  "/icons/icon-512.png"
];

function isAssetExtension(pathname) {
  return /\.(?:js|mjs|css|json|webmanifest|jpg|jpeg|png|svg|webp|ico)$/i.test(pathname);
}

function isCacheableResponse(pathname, response) {
  if (!response || !response.ok || response.type !== "basic") return false;
  const ct = (response.headers.get("content-type") || "").toLowerCase();
  // Never poison the cache with SPA fallback index.html for JS/CSS/image/JSON requests.
  if (isAssetExtension(pathname) && ct.includes("text/html")) return false;
  if (/\.m?js$/i.test(pathname) && ct && !ct.includes("javascript")) return false;
  if (/\.css$/i.test(pathname) && ct && !ct.includes("css")) return false;
  return true;
}

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) => Promise.all(
        APP_SHELL.map((url) =>
          fetch(url, { cache: "no-store" })
            .then((res) => (isCacheableResponse(url, res) ? cache.put(url, res) : null))
            .catch(() => null)
        )
      ))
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

  // Navigation requests: network-first, fall back to cached shell offline.
  if (request.mode === "navigate") {
    event.respondWith(
      fetch(request)
        .then((response) => {
          if (response && response.ok && response.type === "basic") {
            const clone = response.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put("/index.html", clone)).catch(() => {});
          }
          return response;
        })
        .catch(() => caches.match("/index.html"))
    );
    return;
  }

  // Code, styles & manifest: network-first so deployments never mix old/new ES modules.
  if (/\.(?:js|mjs|css|webmanifest)$/i.test(url.pathname)) {
    event.respondWith(
      fetch(request)
        .then((response) => {
          if (isCacheableResponse(url.pathname, response)) {
            const clone = response.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(request, clone)).catch(() => {});
          }
          return response;
        })
        .catch(() => caches.match(request))
    );
    return;
  }

  // Images & icons: cache-first with strict MIME-type guard.
  event.respondWith(
    caches.match(request).then((cached) => {
      if (cached && isCacheableResponse(url.pathname, cached)) return cached;
      return fetch(request).then((response) => {
        if (isCacheableResponse(url.pathname, response)) {
          const clone = response.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(request, clone)).catch(() => {});
        }
        return response;
      });
    })
  );
});
