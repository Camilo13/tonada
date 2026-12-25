// El motor de reproducción: cola, aleatorio, repetir, temporizador y los controles
// de la pantalla de bloqueo y de los audífonos (Media Session).

import * as db from './db.js';
import * as bib from './biblioteca.js';
import { comoDataUrl, limitar, mezclar } from './util.js';

const audio = new Audio();
audio.preload = 'auto';

let cola = [];
let indice = -1;
let ordenOriginal = null;
let aleatorio = false;
let repetir = 'no'; // 'no' | 'todo' | 'una'
let origen = '';
let actual = null;
let urlActual = null;
let contada = false;
let cargaActual = 0;
let temporizador = null;
let errores = 0;

const oyentes = new Set();

export function alCambiar(fn) {
  oyentes.add(fn);
  return () => oyentes.delete(fn);
}

function avisar(tipo) {
  for (const fn of oyentes) {
    try {
      fn(tipo);
    } catch (e) {
      console.error(e);
    }
  }
}

export function estado() {
  const c = actual ? bib.cancion(actual) : null;
  const duracion = Number.isFinite(audio.duration) && audio.duration > 0 ? audio.duration : c?.duracion || 0;
  return {
    id: actual,
    cancion: c,
    reproduciendo: Boolean(actual) && !audio.paused,
    posicion: audio.currentTime || 0,
    duracion,
    aleatorio,
    repetir,
    origen,
    cola,
    indice,
    temporizador: temporizador
      ? { alTerminar: Boolean(temporizador.alTerminar), restante: temporizador.fin ? Math.max(0, temporizador.fin - Date.now()) : 0 }
      : null,
  };
}

// ---------- Guardar y recuperar dónde iba ----------

function guardarEstado() {
  db.guardarAjuste('reproduccion', {
    cola,
    indice,
    id: actual,
    posicion: audio.currentTime || 0,
    aleatorio,
    repetir,
    origen,
    ordenOriginal,
  }).catch(() => {});
}
const guardarDeVezEnCuando = limitar(guardarEstado, 5000);

export async function iniciar() {
  configurarMediaSession();
  const g = await db.leerAjuste('reproduccion', null);
  if (!g) return;
  aleatorio = Boolean(g.aleatorio);
  repetir = ['no', 'todo', 'una'].includes(g.repetir) ? g.repetir : 'no';
  // Versiones anteriores dejaban aleatorio y repetir prendidos a la vez. Si era «repetir esta»
  // (lo que mostraba el mini reproductor) queda esa; si era «toda la cola», queda el aleatorio.
  if (aleatorio && repetir === 'una') {
    aleatorio = false;
    if (g.ordenOriginal) g.cola = g.ordenOriginal;
    g.ordenOriginal = null;
  } else if (aleatorio) repetir = 'no';
  origen = g.origen || '';
  cola = (g.cola || []).filter((id) => bib.cancion(id));
  ordenOriginal = g.ordenOriginal ? g.ordenOriginal.filter((id) => bib.cancion(id)) : null;
  if (!cola.length) return;
  indice = Math.max(0, cola.indexOf(g.id));
  await cargar(false, g.posicion || 0);
}

// ---------- Cargar y tocar ----------

async function cargar(reproducir, posicion = 0) {
  const yo = ++cargaActual;
  const id = cola[indice];
  if (!id) return detenerTodo();
  const fila = await db.obtener('audios', id).catch(() => null);
  if (yo !== cargaActual) return;
  if (!fila?.blob) {
    // La canción ya no existe: se salta.
    cola.splice(indice, 1);
    if (indice >= cola.length) indice = cola.length - 1;
    avisar('cola');
    if (indice < 0) return detenerTodo();
    return cargar(reproducir);
  }
  const anterior = urlActual;
  urlActual = URL.createObjectURL(fila.blob);
  actual = id;
  contada = false;
  audio.src = urlActual;
  if (anterior) URL.revokeObjectURL(anterior);
  if (posicion > 0) {
    audio.addEventListener(
      'loadedmetadata',
      () => {
        try {
          audio.currentTime = posicion;
        } catch {
          /* posición fuera de rango */
        }
      },
      { once: true },
    );
  }
  avisar('pista');
  actualizarMetadatos();
  guardarEstado();
  if (reproducir) await tocar();
}

async function tocar() {
  try {
    await audio.play();
    errores = 0;
  } catch (e) {
    if (e.name !== 'AbortError') console.warn(e);
  }
}

function detenerTodo() {
  audio.pause();
  audio.removeAttribute('src');
  audio.load();
  if (urlActual) URL.revokeObjectURL(urlActual);
  urlActual = null;
  actual = null;
  cola = [];
  indice = -1;
  ordenOriginal = null;
  if ('mediaSession' in navigator) navigator.mediaSession.metadata = null;
  avisar('pista');
  avisar('cola');
  avisar('estado');
  guardarEstado();
}
export { detenerTodo };

// ---------- Controles ----------

export async function reproducirLista(ids, desde = 0, opciones = {}) {
  if (!ids.length) return;
  cola = [...ids];
  indice = Math.max(0, Math.min(desde, cola.length - 1));
  ordenOriginal = null;
  origen = opciones.origen || '';
  if (opciones.mezclar) {
    aleatorio = true;
    repetir = 'no';
    indice = Math.floor(Math.random() * cola.length);
  }
  if (aleatorio) mezclarCola();
  avisar('cola');
  avisar('modo');
  await cargar(true);
}

function mezclarCola() {
  const id = cola[indice];
  ordenOriginal = ordenOriginal || [...cola];
  const resto = cola.filter((_, i) => i !== indice);
  cola = [id, ...mezclar(resto)];
  indice = 0;
}

export function alternar() {
  if (!actual) {
    const todas = bib.todas().map((c) => c.id);
    if (todas.length) reproducirLista(todas, 0, { mezclar: true, origen: 'Toda tu música' });
    return;
  }
  if (audio.paused) tocar();
  else audio.pause();
}

export function pausar() {
  audio.pause();
}

export function siguiente() {
  if (!cola.length) return;
  if (indice < cola.length - 1) indice++;
  else if (repetir === 'todo' || cola.length > 1) indice = 0;
  else {
    audio.currentTime = 0;
    return;
  }
  cargar(true);
}

export function anterior() {
  if (!cola.length) return;
  if (audio.currentTime > 3 || indice === 0) {
    audio.currentTime = 0;
    if (audio.paused) tocar();
    return;
  }
  indice--;
  cargar(true);
}

export function buscar(segundos) {
  if (!actual) return;
  const fin = Number.isFinite(audio.duration) ? audio.duration : Infinity;
  audio.currentTime = Math.max(0, Math.min(segundos, fin - 0.25));
}

// Solo un modo a la vez: aleatorio, repetir toda la cola o repetir esta canción. Prender uno
// apaga los otros. El aleatorio nunca se acaba: al terminar la cola, la vuelve a mezclar.
function apagarAleatorio() {
  aleatorio = false;
  if (ordenOriginal && cola.length) {
    const id = cola[indice];
    const agregadas = cola.filter((x) => !ordenOriginal.includes(x));
    cola = [...ordenOriginal.filter((x) => bib.cancion(x)), ...agregadas];
    indice = Math.max(0, cola.indexOf(id));
  }
  ordenOriginal = null;
  avisar('cola');
}

function cambio() {
  avisar('modo');
  guardarEstado();
}

export function alternarAleatorio() {
  if (aleatorio) apagarAleatorio();
  else {
    aleatorio = true;
    repetir = 'no';
    if (cola.length) mezclarCola();
    avisar('cola');
  }
  cambio();
}

// El botón del reproductor grande: apagado → toda la cola → esta canción → apagado.
export function alternarRepetir() {
  repetir = repetir === 'no' ? 'todo' : repetir === 'todo' ? 'una' : 'no';
  if (repetir !== 'no' && aleatorio) apagarAleatorio();
  cambio();
}

// Un solo botón con tres modos (el del mini reproductor): en orden → aleatorio → repetir esta.
export function modo() {
  if (repetir === 'una') return 'una';
  return aleatorio ? 'aleatorio' : 'orden';
}

export function siguienteModo() {
  const actual = modo();
  if (actual === 'orden') return alternarAleatorio(), modo();
  if (actual === 'aleatorio') {
    apagarAleatorio();
    repetir = 'una';
  } else repetir = 'no';
  cambio();
  return modo();
}

export function reproducirSiguiente(ids) {
  if (!actual) return reproducirLista(ids, 0);
  cola.splice(indice + 1, 0, ...ids);
  if (ordenOriginal) ordenOriginal.push(...ids);
  avisar('cola');
  guardarEstado();
}

export function agregarACola(ids) {
  if (!actual) return reproducirLista(ids, 0);
  cola.push(...ids);
  if (ordenOriginal) ordenOriginal.push(...ids);
  avisar('cola');
  guardarEstado();
}

export function irA(i) {
  if (i < 0 || i >= cola.length) return;
  indice = i;
  cargar(true);
}

export function quitarDeCola(i) {
  if (i === indice || i < 0 || i >= cola.length) return;
  cola.splice(i, 1);
  if (i < indice) indice--;
  avisar('cola');
  guardarEstado();
}

export function limpiarCola() {
  if (!actual) return;
  cola = [actual];
  indice = 0;
  ordenOriginal = null;
  avisar('cola');
  guardarEstado();
}

// Cuando se borran canciones del celular se sacan también de la cola.
export function quitarCanciones(ids) {
  const quitar = new Set(ids);
  const sonabaBorrada = quitar.has(actual);
  const idActual = actual;
  cola = cola.filter((id) => !quitar.has(id));
  if (ordenOriginal) ordenOriginal = ordenOriginal.filter((id) => !quitar.has(id));
  if (!cola.length) return detenerTodo();
  if (sonabaBorrada) {
    const estabaSonando = !audio.paused;
    indice = Math.min(Math.max(0, indice), cola.length - 1);
    cargar(estabaSonando);
  } else {
    indice = Math.max(0, cola.indexOf(idActual));
  }
  avisar('cola');
}

// ---------- Temporizador para apagar ----------

export function programarApagado(minutos) {
  cancelarTemporizador(false);
  if (minutos === 'fin') temporizador = { alTerminar: true };
  else {
    const ms = minutos * 60000;
    temporizador = {
      fin: Date.now() + ms,
      id: setTimeout(apagarSuave, ms),
      tic: setInterval(() => avisar('temporizador'), 30000),
    };
  }
  avisar('temporizador');
}

export function cancelarTemporizador(avisarCambio = true) {
  if (temporizador) {
    clearTimeout(temporizador.id);
    clearInterval(temporizador.tic);
  }
  temporizador = null;
  if (avisarCambio) avisar('temporizador');
}

function apagarSuave() {
  cancelarTemporizador();
  const volumen = audio.volume;
  let paso = 0;
  const bajar = setInterval(() => {
    paso++;
    audio.volume = Math.max(0, volumen * (1 - paso / 20));
    if (paso >= 20) {
      clearInterval(bajar);
      audio.pause();
      audio.volume = volumen;
    }
  }, 250);
}

// ---------- Eventos del audio ----------

audio.addEventListener('play', () => {
  avisar('estado');
  if ('mediaSession' in navigator) navigator.mediaSession.playbackState = 'playing';
});

audio.addEventListener('pause', () => {
  avisar('estado');
  if ('mediaSession' in navigator) navigator.mediaSession.playbackState = 'paused';
  guardarEstado();
});

audio.addEventListener('loadedmetadata', () => {
  posicionMediaSession();
  avisar('tiempo');
  const c = bib.cancion(actual);
  if (c && !c.duracion && Number.isFinite(audio.duration)) bib.actualizar(c.id, { duracion: audio.duration });
});

audio.addEventListener('timeupdate', () => {
  avisar('tiempo');
  if (!contada && actual && audio.currentTime > Math.min(30, (audio.duration || 60) / 2)) {
    contada = true;
    bib.registrarReproduccion(actual);
  }
  if (temporizador?.fin && Date.now() >= temporizador.fin) apagarSuave();
  guardarDeVezEnCuando();
  posicionDeVezEnCuando();
});

audio.addEventListener('ended', () => {
  if (temporizador?.alTerminar) {
    cancelarTemporizador();
    // Deja lista la siguiente, en pausa, para seguir donde iba al darle play.
    if (indice < cola.length - 1) {
      indice++;
      cargar(false);
    }
    avisar('estado');
    return;
  }
  if (repetir === 'una') {
    audio.currentTime = 0;
    tocar();
    return;
  }
  if (indice < cola.length - 1) {
    indice++;
    cargar(true);
  } else if (repetir === 'todo' || aleatorio) {
    if (aleatorio) {
      const ultima = cola[indice];
      ordenOriginal = ordenOriginal || [...cola];
      cola = mezclar([...cola]);
      // Que la que acaba de sonar no vuelva a empezar la vuelta.
      if (cola.length > 1 && cola[0] === ultima) [cola[0], cola[cola.length - 1]] = [cola[cola.length - 1], cola[0]];
      avisar('cola');
    }
    indice = 0;
    cargar(true);
  } else {
    indice = 0;
    cargar(false);
  }
});

audio.addEventListener('error', () => {
  if (!actual || !audio.getAttribute('src')) return;
  errores++;
  avisar('error');
  // Si falla una canción se pasa a la siguiente, pero sin quedarse en un bucle.
  if (errores < 3 && cola.length > 1) setTimeout(siguiente, 1200);
});

window.addEventListener('pagehide', guardarEstado);
document.addEventListener('visibilitychange', () => {
  if (document.visibilityState === 'hidden') guardarEstado();
});

// ---------- Pantalla de bloqueo y audífonos ----------

function configurarMediaSession() {
  if (!('mediaSession' in navigator)) return;
  const accion = (nombre, fn) => {
    try {
      navigator.mediaSession.setActionHandler(nombre, fn);
    } catch {
      /* acción no disponible en este navegador */
    }
  };
  accion('play', () => tocar());
  accion('pause', () => audio.pause());
  accion('stop', () => audio.pause());
  accion('previoustrack', anterior);
  accion('nexttrack', siguiente);
  accion('seekbackward', (d) => buscar(audio.currentTime - (d.seekOffset || 10)));
  accion('seekforward', (d) => buscar(audio.currentTime + (d.seekOffset || 10)));
  accion('seekto', (d) => buscar(d.seekTime));
}

export async function actualizarMetadatos() {
  if (!('mediaSession' in navigator)) return;
  const c = bib.cancion(actual);
  if (!c) {
    navigator.mediaSession.metadata = null;
    return;
  }
  let artwork = [{ src: new URL('icons/icon-512.png', location.href).href, sizes: '512x512', type: 'image/png' }];
  if (c.tieneCaratula) {
    try {
      const fila = await db.obtener('caratulas', c.id);
      const img = fila?.grande || fila?.mini;
      if (img) artwork = [{ src: await comoDataUrl(img), sizes: '640x640', type: img.type || 'image/jpeg' }];
    } catch {
      /* sin carátula */
    }
  }
  if (actual !== c.id) return;
  navigator.mediaSession.metadata = new MediaMetadata({ title: c.titulo, artist: c.artista, album: c.album || '', artwork });
}

function posicionMediaSession() {
  if (!('mediaSession' in navigator) || !navigator.mediaSession.setPositionState) return;
  if (!Number.isFinite(audio.duration) || audio.duration <= 0) return;
  try {
    navigator.mediaSession.setPositionState({
      duration: audio.duration,
      playbackRate: audio.playbackRate || 1,
      position: Math.min(audio.currentTime, audio.duration),
    });
  } catch {
    /* algunos navegadores no lo aceptan */
  }
}
const posicionDeVezEnCuando = limitar(posicionMediaSession, 2000);
