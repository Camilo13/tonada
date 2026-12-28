// Quien tenía instalada la versión web (se abre «como app»), o llega con un enlace viejo de ella
// («#/inicio», o lo que se le compartió), sigue en /web/, donde están sus canciones y listas.
(() => {
  const instalada = window.matchMedia && window.matchMedia('(display-mode: standalone)').matches;
  const deLaWeb = location.hash.startsWith('#/') || new URLSearchParams(location.search).has('compartido');
  if (instalada || deLaWeb) location.replace('web/' + location.search + location.hash);
})();
