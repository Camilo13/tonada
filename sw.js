// La versión web de Tonada se mudó a /web/, con su propio service worker. Este es el que tenían
// los celulares en la raíz: al llegar, quita lo que guardó la web vieja, se borra solo y recarga
// las pestañas para que vean la página nueva. Las canciones y listas de la web no se tocan.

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
