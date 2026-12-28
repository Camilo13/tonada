// Se carga antes que todo lo demás para que la app no parpadee con el color equivocado.
(function () {
  try {
    document.documentElement.dataset.tema = localStorage.getItem('tonada-tema') || 'oscuro';
    document.documentElement.dataset.acento = localStorage.getItem('tonada-acento') || 'azul';
  } catch (e) {
    /* sin almacenamiento: queda el tema oscuro */
  }
})();
