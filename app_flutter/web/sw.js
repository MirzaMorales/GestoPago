'use strict';

// Service worker de Pagaki: permite abrir la aplicación sin conexión.
// Solo guarda los archivos de la propia web y sus tipografías. Las peticiones a la API van a otro dominio y no se
// interceptan, así que los datos de cuenta, las compras y los pagos nunca quedan en caché.
const CACHE = 'pagaki-v1';
const FUENTES = 'https://fonts.gstatic.com';

// Lo mínimo para arrancar. El resto (motor gráfico, fuentes, imágenes) se guarda según lo pide el navegador.
const BASICOS = [
  './',
  'index.html',
  'offline.html',
  'pwa.js',
  'flutter_bootstrap.js',
  'main.dart.js',
  'manifest.json',
  'favicon.png',
  'icons/Icon-192.png',
  'icons/Icon-512.png',
  'assets/AssetManifest.bin.json',
  'assets/FontManifest.json',
];

self.addEventListener('install', (evento) => {
  evento.waitUntil((async () => {
    const cache = await caches.open(CACHE);
    // Si algún archivo falla, la instalación continúa con los demás.
    await Promise.allSettled(BASICOS.map((url) => cache.add(new Request(url, { cache: 'reload' }))));
    await self.skipWaiting();
  })());
});

self.addEventListener('activate', (evento) => {
  evento.waitUntil((async () => {
    for (const nombre of await caches.keys()) {
      if (nombre.startsWith('pagaki-') && nombre !== CACHE) await caches.delete(nombre);
    }
    await self.clients.claim();
  })());
});

const permitido = (url) => url.origin === self.location.origin || url.origin === FUENTES;

// La página avisa qué archivos cargó antes de que este service worker tomara el control.
self.addEventListener('message', (evento) => {
  if (!evento.data || evento.data.tipo !== 'guardar') return;
  evento.waitUntil((async () => {
    const cache = await caches.open(CACHE);
    await Promise.allSettled(evento.data.urls
      .filter((u) => permitido(new URL(u, self.location.origin)))
      .map(async (u) => {
        if (!(await cache.match(u))) await cache.add(u);
      }));
  })());
});

self.addEventListener('fetch', (evento) => {
  const peticion = evento.request;
  if (peticion.method !== 'GET') return;
  const url = new URL(peticion.url);
  if (url.origin === self.location.origin) {
    evento.respondWith(redPrimero(peticion));
  } else if (url.origin === FUENTES) {
    evento.respondWith(cachePrimero(peticion));
  }
});

async function guardar(cache, peticion, respuesta) {
  if (respuesta.status !== 200) return;
  try {
    await cache.put(peticion, respuesta.clone());
  } catch (_) {
    // Sin espacio en el dispositivo: la respuesta se entrega igual.
  }
}

/** Archivos de la web: siempre la versión publicada; la copia guardada solo se usa si no hay red. */
async function redPrimero(peticion) {
  const cache = await caches.open(CACHE);
  try {
    const respuesta = await fetch(peticion);
    await guardar(cache, peticion, respuesta);
    return respuesta;
  } catch (error) {
    const copia = await cache.match(peticion, { ignoreSearch: true });
    if (copia) return copia;
    if (peticion.mode === 'navigate') {
      const pagina = (await cache.match('index.html')) || (await cache.match('offline.html'));
      if (pagina) return pagina;
    }
    throw error;
  }
}

/** Tipografías: no cambian, así que se usa la copia guardada. */
async function cachePrimero(peticion) {
  const cache = await caches.open(CACHE);
  const copia = await cache.match(peticion);
  if (copia) return copia;
  const respuesta = await fetch(peticion);
  await guardar(cache, peticion, respuesta);
  return respuesta;
}
