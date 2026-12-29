// En pantallas anchas, el celular de «Lo que hace» se queda quieto y muestra la pantalla de lo que
// se está leyendo: la parada que pasa por el medio de la pantalla. En el celular no hace nada (cada
// parada trae su captura), y sin este archivo la página se ve igual, solo que sin cambiar.
const paradas = [...document.querySelectorAll('.parada')];
const pantallas = [...document.querySelectorAll('.celular-fijo .pantalla')];

if ('IntersectionObserver' in window && paradas.length) {
  const mostrar = (parada) => {
    for (const p of paradas) p.classList.toggle('activa', p === parada);
    for (const img of pantallas) img.classList.toggle('activa', img.dataset.pantalla === parada.dataset.pantalla);
  };
  const observador = new IntersectionObserver(
    (entradas) => {
      for (const e of entradas) if (e.isIntersecting) mostrar(e.target);
    },
    // Una franja angosta en el medio: la que la cruza es la que se lee.
    { rootMargin: '-45% 0px -45% 0px' },
  );
  for (const p of paradas) observador.observe(p);
}
