// Arranque de Tonada: rutas, mini reproductor, reproductor completo y eventos globales.

import { h, formatoTiempo, plural } from './util.js';
import { icono } from './iconos.js';
import * as bib from './biblioteca.js';
import * as rep from './reproductor.js';
import * as desc from './descargas.js';
import * as sis from './sistema.js';
import * as vistas from './vistas.js';
import { procesarEntrantes } from './importar.js';
import { abrirCapa, aviso, cerrarCapa, colorDeCaratula, definirRefresco, hoja, iniciarNavegacion, menu, portada, registrarNavegacion } from './ui.js';
import { importarConAviso, menuCancion, mostrarResumen } from './componentes.js';

const main = document.getElementById('vista');

// ---------- Rutas ----------

const dec = (s) => {
  try {
    return decodeURIComponent(s);
  } catch {
    return s;
  }
};

const RUTAS = [
  [/^#\/(?:inicio)?$/, () => vistas.inicio(), 'inicio'],
  [/^#\/buscar$/, () => vistas.buscar(), 'buscar'],
  [/^#\/biblioteca(?:\/(recientes|canciones|artistas|albumes|listas|carpetas))?$/, (m) => vistas.biblioteca(m[1]), 'biblioteca'],
  [/^#\/carpeta\/(.+)$/, (m) => vistas.carpeta(dec(m[1])), 'biblioteca'],
  [/^#\/descargar(?:\?(.*))?$/, (m) => vistas.descargar(m[1]), 'descargar'],
  [/^#\/libre\/(.+)$/, (m) => vistas.libre(dec(m[1])), 'descargar'],
  [/^#\/artista\/(.+)$/, (m) => vistas.artista(dec(m[1])), 'biblioteca'],
  [/^#\/album\/(.+)$/, (m) => vistas.album(dec(m[1])), 'biblioteca'],
  [/^#\/lista\/(.+)$/, (m) => vistas.lista(dec(m[1])), 'biblioteca'],
  [/^#\/ajustes$/, () => vistas.ajustes(), 'inicio'],
];

let vistaActual = null;
let rutaActual = null;
const desplazamientos = new Map();

function render({ conservar = false } = {}) {
  const hash = location.hash && location.hash !== '#' ? location.hash : '#/inicio';
  if (rutaActual && !conservar) desplazamientos.set(rutaActual, window.scrollY);
  const y = conservar ? window.scrollY : desplazamientos.get(hash) || 0;

  vistaActual?.alSalir?.();
  let seccion = 'inicio';
  let vista = null;
  for (const [patron, crear, nav] of RUTAS) {
    const m = hash.match(patron);
    if (m) {
      try {
        vista = crear(m);
      } catch (e) {
        console.error(e);
        vista = { el: h('div', { class: 'vista' }, h('p', { class: 'nota nota-error' }, 'Algo falló al abrir esta pantalla.')) };
      }
      seccion = nav;
      break;
    }
  }
  if (!vista) vista = vistas.inicio();

  // Volver a dibujar la misma pantalla (porque cambió la biblioteca) va sin animación de entrada.
  if (conservar && hash === rutaActual) vista.el.classList.add('refresco');
  vistaActual = vista;
  rutaActual = hash;
  main.replaceChildren(vista.el);
  document.title = vista.titulo && vista.titulo !== 'Inicio' ? `${vista.titulo} · Tonada` : 'Tonada';
  for (const a of document.querySelectorAll('.nav a[data-nav]')) {
    if (a.dataset.nav === seccion) a.setAttribute('aria-current', 'page');
    else a.removeAttribute('aria-current');
  }
  marcarSonando();
  requestAnimationFrame(() => window.scrollTo(0, y));
}

let refrescoPendiente = null;
function refrescarPronto() {
  clearTimeout(refrescoPendiente);
  refrescoPendiente = setTimeout(() => {
    if (vistaActual?.refrescar) vistaActual.refrescar();
    else render({ conservar: true });
  }, 120);
}

function marcarSonando() {
  const id = rep.estado().id;
  for (const f of document.querySelectorAll('.fila.sonando')) f.classList.remove('sonando');
  if (id) for (const f of document.querySelectorAll(`.fila[data-cancion="${CSS.escape(id)}"]`)) f.classList.add('sonando');
}

// ---------- Navegación ----------

function pintarNav() {
  const nav = document.querySelector('.nav');
  for (const a of nav.querySelectorAll('[data-icono]')) a.prepend(icono(a.dataset.icono));
}

// ---------- Mini reproductor ----------

let mini = null;

function construirMini() {
  const contenedor = document.getElementById('mini');
  const arte = h('span', { class: 'mini-portada' });
  const titulo = h('span', { class: 'mini-titulo' });
  const artista = h('span', { class: 'mini-artista' });
  const lleno = h('span', { class: 'mini-lleno' });
  const tiempo = h('span', { class: 'mini-tiempo solo-ancho' });
  const fav = h('button', { class: 'boton-icono', 'aria-label': 'Me gusta', 'aria-pressed': 'false', onclick: () => alternarFavoritaActual() });
  const play = h('button', { class: 'boton-icono mini-play', 'aria-label': 'Reproducir', onclick: () => rep.alternar() });
  const anterior = h('button', { class: 'boton-icono solo-ancho', 'aria-label': 'Anterior', onclick: () => rep.anterior() }, icono('anterior'));
  const siguiente = h('button', { class: 'boton-icono', 'aria-label': 'Siguiente', onclick: () => rep.siguiente() }, icono('siguiente'));
  const modo = h('button', {
    class: 'boton-icono mini-modo',
    onclick: () => aviso(MODOS[rep.siguienteModo()].nombre, { duracion: 1800 }),
  });

  contenedor.append(
    h('span', { class: 'mini-progreso', 'aria-hidden': 'true' }, lleno),
    h('button', { class: 'mini-abrir', 'aria-label': 'Abrir el reproductor', onclick: abrirReproductor }, arte, h('span', { class: 'mini-textos' }, titulo, artista)),
    h('div', { class: 'mini-controles' }, tiempo, fav, anterior, play, siguiente, modo),
  );

  mini = {
    pista() {
      const { cancion } = rep.estado();
      contenedor.hidden = !cancion;
      document.body.classList.toggle('con-mini', Boolean(cancion));
      if (!cancion) return;
      const clave = `${cancion.id}:${cancion.tieneCaratula ? 1 : 0}`;
      if (arte.dataset.clave !== clave) {
        arte.replaceChildren(portada(cancion, { inmediata: true }));
        arte.dataset.clave = clave;
      }
      titulo.textContent = cancion.titulo;
      artista.textContent = cancion.artista;
      fav.replaceChildren(icono(cancion.favorita ? 'corazonLleno' : 'corazon'));
      fav.setAttribute('aria-pressed', String(Boolean(cancion.favorita)));
      fav.classList.toggle('activo', Boolean(cancion.favorita));
    },
    estado() {
      const { reproduciendo } = rep.estado();
      play.replaceChildren(icono(reproduciendo ? 'pausa' : 'play'));
      play.setAttribute('aria-label', reproduciendo ? 'Pausar' : 'Reproducir');
    },
    modo() {
      const m = MODOS[rep.modo()];
      modo.replaceChildren(icono(m.icono));
      modo.setAttribute('aria-label', `Modo: ${m.nombre}. Toca para cambiar`);
      modo.classList.toggle('activo', rep.modo() !== 'orden');
    },
    tiempo() {
      const { posicion, duracion } = rep.estado();
      lleno.style.transform = `scaleX(${duracion ? Math.min(1, posicion / duracion) : 0})`;
      tiempo.textContent = duracion ? `${formatoTiempo(posicion)} / ${formatoTiempo(duracion)}` : '';
    },
  };
  mini.pista();
  mini.estado();
  mini.modo();
  mini.tiempo();
}

const MODOS = {
  orden: { icono: 'enOrden', nombre: 'En orden' },
  aleatorio: { icono: 'aleatorio', nombre: 'Aleatorio' },
  una: { icono: 'repetirUna', nombre: 'Repetir esta canción' },
};

function alternarFavoritaActual() {
  const { id } = rep.estado();
  if (id) bib.alternarFavorita(id);
}

// ---------- Reproductor completo ----------

let rp = null;

function construirReproductor() {
  const sec = document.getElementById('reproductor');
  const arte = h('div', { class: 'rp-arte' });
  const titulo = h('h2', { class: 'rp-titulo' });
  const artista = h('button', {
    class: 'rp-artista',
    onclick: async () => {
      const c = rep.estado().cancion;
      if (!c) return;
      await cerrarCapa();
      location.hash = '#/artista/' + encodeURIComponent(c.artista);
    },
  });
  const origen = h('strong', {});
  const fav = h('button', { class: 'boton-icono rp-fav', 'aria-label': 'Me gusta', 'aria-pressed': 'false', onclick: alternarFavoritaActual });
  const rango = h('input', { type: 'range', class: 'rango', min: '0', max: '1000', step: '1', value: '0', 'aria-label': 'Avanzar o retroceder en la canción' });
  const tActual = h('span', {}, '0:00');
  const tTotal = h('span', {}, '0:00');
  // Solo un modo a la vez (aleatorio o repetir): si uno apaga al otro, se dice.
  const aleatorio = h('button', {
    class: 'boton-icono rp-modo',
    'aria-label': 'Orden aleatorio',
    'aria-pressed': 'false',
    onclick: () => {
      const antes = rep.estado().repetir;
      rep.alternarAleatorio();
      if (rep.estado().aleatorio) aviso(antes === 'no' ? 'Aleatorio' : 'Aleatorio. Repetir se apagó', { duracion: 2000 });
      else aviso('En orden', { duracion: 1600 });
    },
  }, icono('aleatorio'));
  const repetir = h('button', {
    class: 'boton-icono rp-modo',
    'aria-label': 'Repetir',
    onclick: () => {
      const antes = rep.estado().aleatorio;
      rep.alternarRepetir();
      const texto = { no: 'Sin repetir', todo: 'Repetir toda la cola', una: 'Repetir esta canción' }[rep.estado().repetir];
      aviso(antes && !rep.estado().aleatorio ? `${texto}. El aleatorio se apagó` : texto, { duracion: 2000 });
    },
  });
  const play = h('button', { class: 'boton-play boton-play-grande', 'aria-label': 'Reproducir', onclick: () => rep.alternar() });
  const temporizador = h('button', { class: 'rp-extra', onclick: mostrarTemporizador });
  const cola = h('button', { class: 'rp-extra', onclick: mostrarCola }, icono('cola'), h('span', {}, 'Cola'));

  const contenido = h(
    'div',
    { class: 'rp-contenido' },
    h(
      'header',
      { class: 'rp-cabecera' },
      h('button', { class: 'boton-icono', 'aria-label': 'Cerrar el reproductor', onclick: () => cerrarCapa() }, icono('abajo')),
      h('div', { class: 'rp-origen' }, h('span', {}, 'Sonando desde'), origen),
      h(
        'button',
        {
          class: 'boton-icono',
          'aria-label': 'Más opciones',
          onclick: () => {
            const c = rep.estado().cancion;
            if (c) menuCancion(c);
          },
        },
        icono('mas'),
      ),
    ),
    arte,
    h('div', { class: 'rp-info' }, h('div', { class: 'rp-textos' }, titulo, artista), fav),
    h('div', { class: 'rp-barra' }, rango, h('div', { class: 'rp-tiempos' }, tActual, tTotal)),
    h(
      'div',
      { class: 'rp-controles' },
      aleatorio,
      h('button', { class: 'boton-icono boton-icono-xl', 'aria-label': 'Anterior', onclick: () => rep.anterior() }, icono('anterior')),
      play,
      h('button', { class: 'boton-icono boton-icono-xl', 'aria-label': 'Siguiente', onclick: () => rep.siguiente() }, icono('siguiente')),
      repetir,
    ),
    h('div', { class: 'rp-extras' }, temporizador, cola),
  );
  sec.append(contenido);

  let arrastrando = false;
  const pintarRango = (fraccion) => rango.style.setProperty('--lleno', `${(fraccion * 100).toFixed(2)}%`);
  rango.addEventListener('input', () => {
    arrastrando = true;
    const { duracion } = rep.estado();
    pintarRango(rango.value / 1000);
    tActual.textContent = formatoTiempo((rango.value / 1000) * duracion);
  });
  rango.addEventListener('change', () => {
    const { duracion } = rep.estado();
    rep.buscar((rango.value / 1000) * duracion);
    arrastrando = false;
  });

  // Deslizar hacia abajo cierra el reproductor, como en las apps de música.
  let inicioY = null;
  let dy = 0;
  contenido.addEventListener(
    'touchstart',
    (e) => {
      if (e.target.closest('input, .rp-barra')) return;
      inicioY = e.touches[0].clientY;
      dy = 0;
    },
    { passive: true },
  );
  contenido.addEventListener(
    'touchmove',
    (e) => {
      if (inicioY == null) return;
      dy = Math.max(0, e.touches[0].clientY - inicioY);
      if (dy > 8) sec.style.transform = `translateY(${dy}px)`;
    },
    { passive: true },
  );
  contenido.addEventListener('touchend', () => {
    if (inicioY == null) return;
    inicioY = null;
    sec.style.transform = '';
    if (dy > 110) cerrarCapa();
  });

  rp = {
    sec,
    async pista() {
      const { cancion, origen: o } = rep.estado();
      if (!cancion) {
        if (sec.classList.contains('abierto')) cerrarCapa();
        return;
      }
      const clave = `${cancion.id}:${cancion.tieneCaratula ? 1 : 0}`;
      const otra = arte.dataset.clave !== clave;
      if (otra) {
        arte.replaceChildren(portada(cancion, { tamano: 'grande', inmediata: true }));
        arte.dataset.clave = clave;
      }
      titulo.textContent = cancion.titulo;
      artista.textContent = cancion.artista;
      origen.textContent = o || 'Tu música';
      fav.replaceChildren(icono(cancion.favorita ? 'corazonLleno' : 'corazon'));
      fav.setAttribute('aria-pressed', String(Boolean(cancion.favorita)));
      fav.classList.toggle('activo', Boolean(cancion.favorita));
      if (otra) await colorear(cancion);
    },
    estado() {
      const { reproduciendo } = rep.estado();
      play.replaceChildren(icono(reproduciendo ? 'pausa' : 'play'));
      play.setAttribute('aria-label', reproduciendo ? 'Pausar' : 'Reproducir');
      document.body.classList.toggle('reproduciendo', reproduciendo);
    },
    tiempo() {
      if (arrastrando) return;
      const { posicion, duracion } = rep.estado();
      const f = duracion ? Math.min(1, posicion / duracion) : 0;
      rango.value = String(Math.round(f * 1000));
      pintarRango(f);
      tActual.textContent = formatoTiempo(posicion);
      tTotal.textContent = formatoTiempo(duracion);
    },
    modo() {
      const e = rep.estado();
      aleatorio.setAttribute('aria-pressed', String(e.aleatorio));
      aleatorio.classList.toggle('activo', e.aleatorio);
      repetir.replaceChildren(icono(e.repetir === 'una' ? 'repetirUna' : 'repetir'));
      repetir.classList.toggle('activo', e.repetir !== 'no');
      repetir.setAttribute('aria-pressed', String(e.repetir !== 'no'));
      repetir.setAttribute('aria-label', { no: 'Repetir: apagado', todo: 'Repetir: toda la cola', una: 'Repetir: esta canción' }[e.repetir]);
    },
    temporizador() {
      const t = rep.estado().temporizador;
      let texto = 'Apagar';
      if (t?.alTerminar) texto = 'Al terminar';
      else if (t) texto = `${Math.max(1, Math.ceil(t.restante / 60000))} min`;
      temporizador.replaceChildren(icono('reloj'), h('span', {}, texto));
      temporizador.classList.toggle('activo', Boolean(t));
      temporizador.setAttribute('aria-label', t ? `Temporizador activo: ${texto}` : 'Temporizador para apagar la música');
    },
  };
  rp.pista();
  rp.estado();
  rp.tiempo();
  rp.modo();
  rp.temporizador();
}

async function colorear(cancion) {
  let color = await colorDeCaratula(cancion.id);
  let hsl;
  if (color) {
    const [r, g, b] = color.map((x) => x / 255);
    const max = Math.max(r, g, b);
    const min = Math.min(r, g, b);
    const l = (max + min) / 2;
    const s = max === min ? 0 : (max - min) / (1 - Math.abs(2 * l - 1));
    let tono = 0;
    if (max !== min) {
      if (max === r) tono = ((g - b) / (max - min)) % 6;
      else if (max === g) tono = (b - r) / (max - min) + 2;
      else tono = (r - g) / (max - min) + 4;
    }
    hsl = [Math.round(((tono * 60) + 360) % 360), Math.min(0.6, s), 0.42];
  } else {
    const semilla = [...(cancion.album || cancion.artista || cancion.titulo)].reduce((x, ch) => (x * 31 + ch.codePointAt(0)) >>> 0, 7);
    hsl = [semilla % 360, 0.35, 0.38];
  }
  if (rep.estado().id !== cancion.id) return;
  document.documentElement.style.setProperty('--rp-color', `hsl(${hsl[0]} ${Math.round(hsl[1] * 100)}% ${Math.round(hsl[2] * 100)}%)`);
}

function abrirReproductor() {
  if (!rep.estado().id || rp.sec.classList.contains('abierto')) return;
  rp.sec.classList.add('abierto');
  rp.sec.removeAttribute('inert');
  rp.sec.setAttribute('aria-hidden', 'false');
  document.body.classList.add('rp-abierto');
  abrirCapa(() => {
    rp.sec.classList.remove('abierto');
    rp.sec.setAttribute('inert', '');
    rp.sec.setAttribute('aria-hidden', 'true');
    document.body.classList.remove('rp-abierto');
  });
  setTimeout(() => rp.sec.querySelector('.boton-play')?.focus({ preventScroll: true }), 320);
}

function mostrarTemporizador() {
  const t = rep.estado().temporizador;
  menu({
    titulo: 'Apagar la música',
    subtitulo: t ? (t.alTerminar ? 'Se detendrá al terminar esta canción' : `Se detendrá en ${Math.ceil(t.restante / 60000)} min`) : 'La música baja despacio y se detiene sola',
    opciones: [
      ...[15, 30, 45, 60, 90].map((m) => ({ icono: 'reloj', texto: m < 60 ? `En ${m} minutos` : m === 60 ? 'En 1 hora' : 'En 1 hora y media', accion: () => (rep.programarApagado(m), aviso(`La música se apagará en ${m} minutos`)) })),
      { icono: 'nota', texto: 'Al terminar esta canción', accion: () => (rep.programarApagado('fin'), aviso('Se detendrá al terminar esta canción')) },
      t && { icono: 'cerrar', texto: 'Quitar el temporizador', accion: () => (rep.cancelarTemporizador(), aviso('Temporizador quitado')) },
    ],
  });
}

function mostrarCola() {
  const cont = h('div', { class: 'cola' });
  const pintar = () => {
    const { cola, indice, cancion } = rep.estado();
    if (!cancion) return cont.replaceChildren(h('p', { class: 'nota' }, 'No hay nada sonando.'));
    const siguientes = cola.slice(indice + 1, indice + 201);
    cont.replaceChildren(
      h('p', { class: 'cola-titulo' }, 'Sonando ahora'),
      h('div', { class: 'fila sonando' }, h('span', { class: 'fila-principal fila-estatica' }, portada(cancion, { inmediata: true }), h('span', { class: 'fila-texto' }, h('span', { class: 'fila-titulo' }, cancion.titulo), h('span', { class: 'fila-sub' }, h('span', { class: 'recorte' }, cancion.artista))))),
      h(
        'div',
        { class: 'seccion-cabecera' },
        h('p', { class: 'cola-titulo' }, siguientes.length ? `A continuación · ${plural(cola.length - indice - 1, 'canción', 'canciones')}` : 'No hay más canciones en la cola'),
        siguientes.length > 0 && h('button', { class: 'seccion-enlace', onclick: () => rep.limpiarCola() }, 'Vaciar'),
      ),
      ...siguientes.map((id, k) => {
        const c = bib.cancion(id);
        if (!c) return null;
        const posicion = indice + 1 + k;
        return h(
          'div',
          { class: 'fila' },
          h('button', { class: 'fila-principal', onclick: () => rep.irA(posicion) }, portada(c), h('span', { class: 'fila-texto' }, h('span', { class: 'fila-titulo' }, c.titulo), h('span', { class: 'fila-sub' }, h('span', { class: 'recorte' }, c.artista)))),
          h('button', { class: 'boton-icono fila-menu', 'aria-label': `Quitar ${c.titulo} de la cola`, onclick: () => rep.quitarDeCola(posicion) }, icono('quitar')),
        );
      }),
    );
  };
  pintar();
  const quitar = rep.alCambiar((tipo) => {
    if (tipo === 'cola' || tipo === 'pista') pintar();
  });
  hoja(cont, { titulo: 'Cola de reproducción', alCerrar: quitar });
}

// ---------- Eventos globales ----------

function escucharEventos() {
  rep.alCambiar((tipo) => {
    if (tipo === 'pista') {
      mini.pista();
      rp.pista();
      marcarSonando();
      mini.tiempo();
      rp.tiempo();
    } else if (tipo === 'estado') {
      mini.estado();
      rp.estado();
    } else if (tipo === 'tiempo') {
      mini.tiempo();
      rp.tiempo();
    } else if (tipo === 'modo') {
      mini.modo();
      rp.modo();
    }
    else if (tipo === 'temporizador') rp.temporizador();
    else if (tipo === 'error') aviso('No se pudo reproducir esta canción. Puede que el archivo esté dañado.', { tipo: 'error' });
  });

  bib.alCambiar((tipo) => {
    if (tipo === 'reproducciones') return;
    mini.pista();
    if (tipo === 'canciones') rp.pista();
    refrescarPronto();
  });

  desc.alCambiar(() => {
    sis.pantallaEncendida(sis.preferencia('pantalla') === '1' && desc.pendientes() > 0);
  });

  const cambioRed = (avisar) => {
    document.body.classList.toggle('sin-red', !navigator.onLine);
    if (!avisar) return;
    if (navigator.onLine) aviso(desc.pendientes() ? 'Volvió el internet. Las descargas siguen solas.' : 'Volvió el internet');
    else aviso('Sin internet. Tu música sigue sonando igual.');
  };
  cambioRed(false);
  window.addEventListener('online', () => cambioRed(true));
  window.addEventListener('offline', () => cambioRed(true));

  sis.alCambiarInstalacion(() => {
    if (!vistaActual?.refrescar) render({ conservar: true });
  });

  document.getElementById('selector').addEventListener('change', async (e) => {
    const archivos = [...e.target.files];
    e.target.value = '';
    await importarConAviso(archivos);
  });

  document.getElementById('selector-carpeta').addEventListener('change', async (e) => {
    const archivos = [...e.target.files];
    e.target.value = '';
    await importarConAviso(archivos, { carpeta: true });
  });

  // Atajos de teclado en computador: espacio para pausar, flechas para avanzar.
  document.addEventListener('keydown', (e) => {
    if (e.target.closest('input, textarea, [contenteditable]') || e.ctrlKey || e.metaKey || e.altKey) return;
    if (e.key === ' ' && !e.target.closest('button, a')) {
      e.preventDefault();
      rep.alternar();
    } else if (e.key === 'ArrowRight' && e.shiftKey) rep.siguiente();
    else if (e.key === 'ArrowLeft' && e.shiftKey) rep.anterior();
  });

  window.addEventListener('unhandledrejection', (e) => {
    console.error(e.reason);
    if (e.reason?.name === 'QuotaExceededError') aviso('No queda espacio en el celular.', { tipo: 'error' });
  });
}

// ---------- Audios compartidos desde otras apps ----------

async function recibirCompartidos() {
  const params = new URLSearchParams(location.search);
  const llegaron = params.has('compartido') ? Number(params.get('compartido')) : null;
  if (llegaron !== null) {
    history.replaceState(null, '', location.pathname + location.hash);
    recordarCompartido({ llegaron, diag: params.get('diag') });
    if (llegaron === -1) aviso('No se pudo recibir el audio compartido. Vuelve a intentarlo.', { tipo: 'error', duracion: 10000 });
    else if (llegaron === 0) aviso('No llegó ningún audio. Vuelve a compartirlo y elige Tonada. Si no funciona, guárdalo en el celular y agrégalo desde «Agregar».', { tipo: 'error', duracion: 12000 });
  }
  let a = null;
  try {
    const res = await procesarEntrantes((i, n) => {
      a ??= aviso('', { duracion: 0 });
      a.actualizar(n === 1 ? 'Guardando el audio que compartiste…' : `Guardando audio compartido ${i} de ${n}…`);
    });
    a?.quitar();
    if (res) {
      recordarCompartido({ resultado: { nuevas: res.ok, yaEstaban: res.repetidas, noSuenan: res.incompatibles.length } });
      avisarCompartidos(res);
    }
  } catch (e) {
    a?.quitar();
    console.error(e);
  }
}

// Lo que pasó con el último audio compartido, para revisar si algo falla (sin nombres).
function recordarCompartido(datos) {
  try {
    const previo = JSON.parse(localStorage.getItem('tonada-ultimo-compartido') || '{}');
    const nuevo = datos.llegaron !== undefined ? { cuando: new Date().toISOString(), ...datos } : { ...previo, ...datos };
    localStorage.setItem('tonada-ultimo-compartido', JSON.stringify(nuevo));
  } catch {}
}

// Después de compartir se queda en Inicio y dice con claridad qué pasó, con un botón para escucharla.
function avisarCompartidos(res) {
  const escuchar = (c) => ({ texto: 'Escuchar', fn: () => rep.reproducirLista([c.id], 0, { origen: 'Compartida contigo' }) });
  const soloUna = res.ok + res.repetidas + res.incompatibles.length + res.noAudio === 1;
  if (soloUna && res.nuevas.length) {
    aviso(`Agregada a tu música: «${res.nuevas[0].titulo}»`, { tipo: 'exito', duracion: 12000, accion: escuchar(res.nuevas[0]) });
  } else if (soloUna && res.yaEstaban.length) {
    aviso(`«${res.yaEstaban[0].titulo}» ya estaba en tu música`, { duracion: 12000, accion: escuchar(res.yaEstaban[0]) });
  } else if (soloUna && res.incompatibles.length) {
    aviso('Ese audio no se puede reproducir en este celular.', { tipo: 'error', duracion: 12000 });
  } else {
    mostrarResumen(res);
  }
  if (res.ok) sis.protegerAlmacenamiento();
  if (location.hash.startsWith('#/descargar')) location.hash = '#/inicio';
}

// ---------- Service worker (funcionar sin internet y actualizarse) ----------

async function registrarServiceWorker() {
  if (!('serviceWorker' in navigator)) return;
  try {
    const registro = await navigator.serviceWorker.register('./sw.js');
    let pidioActualizar = false;
    const ofrecer = (sw) => {
      aviso('Hay una versión nueva de Tonada.', {
        duracion: 20000,
        accion: {
          texto: 'Actualizar',
          fn: () => {
            pidioActualizar = true;
            sw.postMessage('actualizar');
          },
        },
      });
    };
    if (registro.waiting && navigator.serviceWorker.controller) ofrecer(registro.waiting);
    registro.addEventListener('updatefound', () => {
      const nuevo = registro.installing;
      nuevo?.addEventListener('statechange', () => {
        if (nuevo.state === 'installed' && navigator.serviceWorker.controller) ofrecer(nuevo);
      });
    });
    navigator.serviceWorker.addEventListener('controllerchange', () => {
      if (pidioActualizar) location.reload();
    });
    window.addEventListener('online', () => registro.update().catch(() => {}));
  } catch (e) {
    console.warn('No se pudo activar el modo sin conexión', e);
  }
}

// ---------- Arranque ----------

async function arrancar() {
  sis.pintarBarra();
  pintarNav();
  try {
    await bib.cargar();
  } catch (e) {
    console.error(e);
    main.replaceChildren(
      h(
        'div',
        { class: 'vista' },
        h('div', { class: 'vacio' }, h('h2', {}, 'No se pudo abrir tu música'), h('p', {}, 'El navegador no deja guardar datos. Si estás en una ventana privada o de incógnito, abre Tonada en una ventana normal.')),
      ),
    );
    return;
  }
  await rep.iniciar().catch(console.error);
  construirMini();
  construirReproductor();
  definirRefresco(() => render({ conservar: true }));
  escucharEventos();
  iniciarNavegacion();
  window.addEventListener('hashchange', () => {
    registrarNavegacion();
    render();
  });
  render();
  desc.iniciar().catch(console.error);
  registrarServiceWorker();
  recibirCompartidos();
}

arrancar();
