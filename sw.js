// La versión web de Tonada ya no existe: solo queda la página para descargar la app. Este es el
// service worker que tenían en la raíz los celulares con la web de antes (hasta la 1.4.5). Al
// llegar borra lo que esa web guardó, se quita solo y recarga las pestañas, que ya ven la página.
// No toca lo de /web/ (otro service worker): quien la instaló ahí sigue con sus canciones.

self.addEventListener('install', () => self.skipWaiting());

self.addEventListener('activate', (evento) => {
  evento.waitUntil(
    (async () => {
      for (const clave of await caches.keys()) if (/^tonada-v\d+$/.test(clave)) await caches.delete(clave);
      await self.registration.unregister();
      for (const pestana of await self.clients.matchAll({ type: 'window' })) pestana.navigate(pestana.url);
    })(),
  );
});
