// Service worker de Tonada: guarda la app en el celular para que abra sin internet
// y recibe los audios que se comparten desde otras apps (WhatsApp, archivos…).
//
// Al cambiar cualquier archivo de la app, sube VERSION para que los celulares se actualicen.
// Desde la v11 vive en /web/ (la raíz es la página de la app de Android). El de la raíz se queda
// solo para recibir lo que se comparte a la web instalada con el manifiesto viejo.
// v12: el logo nuevo (el plano de la app de Android) y sus íconos.

const VERSION = 'tonada-web-v12';

const ARCHIVOS = [
  './',
  './index.html',
  '../manifest.webmanifest',
  './css/app.css',
  './js/tema.js',
  './js/app.js',
  './js/vistas.js',
  './js/componentes.js',
  './js/ui.js',
  './js/util.js',
  './js/iconos.js',
  './js/sistema.js',
  './js/db.js',
  './js/biblioteca.js',
  './js/reproductor.js',
  './js/etiquetas.js',
  './js/importar.js',
  './js/descargas.js',
  './js/archive.js',
  '../icons/logo.svg',
  '../icons/letras.svg',
  '../icons/favicon.png',
  '../icons/icon-192.png',
  '../icons/icon-512.png',
];

// Copia del esquema de js/db.js: si cambia allá, cambia aquí.
const NOMBRE_DB = 'tonada';
const VERSION_DB = 1;
const ESQUEMA = {
  canciones: { keyPath: 'id' },
  audios: { keyPath: 'id' },
  caratulas: { keyPath: 'id' },
  listas: { keyPath: 'id' },
  ajustes: { keyPath: 'clave' },
  parciales: { keyPath: ['tarea', 'n'] },
  entrantes: { keyPath: 'id', autoIncrement: true },
};

self.addEventListener('install', (evento) => {
  evento.waitUntil(caches.open(VERSION).then((cache) => cache.addAll(ARCHIVOS.map((url) => new Request(url, { cache: 'reload' })))));
});

self.addEventListener('activate', (evento) => {
  evento.waitUntil(
    (async () => {
      for (const clave of await caches.keys()) if (clave.startsWith('tonada') && clave !== VERSION) await caches.delete(clave);
      await self.clients.claim();
    })(),
  );
});

self.addEventListener('message', (evento) => {
  if (evento.data === 'actualizar') self.skipWaiting();
});

self.addEventListener('fetch', (evento) => {
  const pedido = evento.request;
  const url = new URL(pedido.url);
  if (url.origin !== self.location.origin) return; // archive.org y demás van directo a internet

  if (pedido.method === 'POST' && url.pathname.endsWith('/compartir')) {
    evento.respondWith(recibirCompartido(pedido));
    return;
  }
  if (pedido.method !== 'GET') return;

  if (pedido.mode === 'navigate') {
    evento.respondWith(caches.match('./index.html').then((r) => r || fetch(pedido)));
    return;
  }
  evento.respondWith(caches.match(pedido, { ignoreSearch: true }).then((r) => r || fetch(pedido)));
});

function abrirBase() {
  return new Promise((resolver, rechazar) => {
    const p = indexedDB.open(NOMBRE_DB, VERSION_DB);
    p.onupgradeneeded = () => {
      for (const [nombre, opciones] of Object.entries(ESQUEMA)) {
        if (!p.result.objectStoreNames.contains(nombre)) p.result.createObjectStore(nombre, opciones);
      }
    };
    p.onsuccess = () => resolver(p.result);
    p.onerror = () => rechazar(p.error);
  });
}

async function recibirCompartido(pedido) {
  let cantidad = 0;
  let diagnostico = null;
  try {
    const datos = await pedido.formData();
    const archivos = datos.getAll('audio').filter((f) => f && typeof f === 'object' && f.size > 0);
    // Para entender un «no llegó nada»: qué campos y qué tipos de archivo mandó la otra app.
    // Solo nombres de campo, tipos y tamaños; nunca el nombre del archivo ni el texto.
    diagnostico = {
      campos: [...new Set([...datos.keys()])],
      tipos: [...datos.values()].filter((v) => typeof v === 'object').map((f) => `${f.type || 'sin tipo'} ${Math.round(f.size / 1024)} KB`),
    };
    if (archivos.length) {
      const db = await abrirBase();
      await new Promise((resolver, rechazar) => {
        const t = db.transaction('entrantes', 'readwrite');
        const almacen = t.objectStore('entrantes');
        for (const f of archivos) almacen.add({ nombre: f.name || 'audio', blob: f, recibido: Date.now() });
        t.oncomplete = resolver;
        t.onerror = () => rechazar(t.error);
        t.onabort = () => rechazar(t.error);
      });
      db.close();
    }
    cantidad = archivos.length;
  } catch (e) {
    console.error(e);
    cantidad = -1;
  }
  const diag = diagnostico ? `&diag=${encodeURIComponent(JSON.stringify(diagnostico))}` : '';
  return Response.redirect(new URL(`./?compartido=${cantidad}${diag}#/inicio`, self.registration.scope).href, 303);
}
