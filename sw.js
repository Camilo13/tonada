// La versión web de Tonada se mudó a /web/, con su propio service worker. Este es el que tenían
// los celulares en la raíz. Al llegar quita lo que guardó la web vieja y recarga las pestañas,
// para que vean la página nueva (o sigan en /web/ si la tenían instalada).
//
// Se queda solo para lo que se comparte: la app web instalada en Android sigue mandando los audios
// a ./compartir hasta que Chrome lea el manifest nuevo (que dice ./web/compartir). Los deja en la
// misma bandeja de la web («entrantes») y la abre. Todo lo demás va directo a internet.

// Copia del esquema de web/js/db.js: si cambia allá, cambia aquí.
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

self.addEventListener('install', () => self.skipWaiting());

self.addEventListener('activate', (evento) => {
  evento.waitUntil(
    (async () => {
      for (const clave of await caches.keys()) if (/^tonada-v\d+$/.test(clave)) await caches.delete(clave);
      for (const pestana of await self.clients.matchAll({ type: 'window' })) pestana.navigate(pestana.url);
    })(),
  );
});

self.addEventListener('fetch', (evento) => {
  const pedido = evento.request;
  const url = new URL(pedido.url);
  if (pedido.method === 'POST' && url.origin === self.location.origin && url.pathname === new URL('./compartir', self.registration.scope).pathname) {
    evento.respondWith(recibirCompartido(pedido));
  }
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
  try {
    const datos = await pedido.formData();
    const archivos = datos.getAll('audio').filter((f) => f && typeof f === 'object' && f.size > 0);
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
  return Response.redirect(new URL(`./web/?compartido=${cantidad}#/inicio`, self.registration.scope).href, 303);
}
