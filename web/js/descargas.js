// Cola de descargas pensada para señal que va y viene: descarga de a una canción, guarda
// lo que lleva cada 2 MB y, si se cae el internet, sigue desde donde iba cuando vuelve.

import * as db from './db.js';
import { importarBlob } from './importar.js';
import { limitar, nuevoId } from './util.js';

const TROZO = 2 * 1024 * 1024;
const ESPERA_MAXIMA = 5 * 60 * 1000;

let tareas = [];
let activa = null;
let controlador = null;
let reintento = null;
let espera = 15000;
const oyentes = new Set();

class ErrorDescarga extends Error {}

export function alCambiar(fn) {
  oyentes.add(fn);
  return () => oyentes.delete(fn);
}

function avisar() {
  for (const fn of oyentes) {
    try {
      fn();
    } catch (e) {
      console.error(e);
    }
  }
}
const avisarProgreso = limitar(avisar, 300);

export const lista = () => tareas;
export const pendientes = () => tareas.filter((t) => ['esperando', 'descargando', 'pausada'].includes(t.estado)).length;
export const tareaPorUrl = (url) => tareas.find((t) => t.url === url);

function persistir() {
  const guardables = tareas
    .filter((t) => t.estado !== 'lista')
    .map(({ cancelada, ...t }) => ({ ...t, estado: t.estado === 'descargando' ? 'esperando' : t.estado }));
  db.guardarAjuste('descargas', guardables).catch(() => {});
}

export async function iniciar() {
  const guardadas = await db.leerAjuste('descargas', []);
  tareas = guardadas.map((t) => ({ ...t, estado: t.estado === 'error' ? 'error' : 'esperando' }));
  window.addEventListener('online', reanudarPausadas);
  window.addEventListener('offline', avisar);
  avisar();
  siguiente();
}

export function encolar(datos) {
  const previa = tareaPorUrl(datos.url);
  if (previa) {
    if (previa.estado === 'error') reintentar(previa.id);
    return previa;
  }
  const t = { id: nuevoId(), estado: 'esperando', recibidos: 0, total: datos.tamanoEsperado || 0, error: null, ...datos };
  tareas.push(t);
  persistir();
  avisar();
  siguiente();
  return t;
}

export function cancelar(id) {
  const t = tareas.find((x) => x.id === id);
  if (!t) return;
  if (t === activa) {
    t.cancelada = true;
    controlador?.abort();
    return;
  }
  tareas = tareas.filter((x) => x !== t);
  db.borrarPartes(t.id).catch(() => {});
  persistir();
  avisar();
}

export function reintentar(id) {
  const t = tareas.find((x) => x.id === id);
  if (!t || t === activa) return;
  t.estado = 'esperando';
  t.error = null;
  persistir();
  avisar();
  siguiente();
}

export function limpiarTerminadas() {
  tareas = tareas.filter((t) => t.estado !== 'lista');
  avisar();
}

function reanudarPausadas() {
  clearTimeout(reintento);
  espera = 15000;
  for (const t of tareas) {
    if (t.estado === 'pausada') {
      t.estado = 'esperando';
      t.error = null;
    }
  }
  avisar();
  siguiente();
}

function programarReintento() {
  clearTimeout(reintento);
  reintento = setTimeout(reanudarPausadas, espera);
  espera = Math.min(espera * 2, ESPERA_MAXIMA);
}

// ¿Hay internet y el sitio existe? Sirve para distinguir «sin señal» de «el sitio no deja».
async function hayRed(url) {
  try {
    await fetch(url, { method: 'HEAD', mode: 'no-cors', cache: 'no-store', signal: AbortSignal.timeout?.(8000) });
    return true;
  } catch {
    return false;
  }
}

async function siguiente() {
  if (activa) return;
  const t = tareas.find((x) => x.estado === 'esperando');
  if (!t) return avisar();
  if (!navigator.onLine) {
    for (const x of tareas) {
      if (x.estado === 'esperando') {
        x.estado = 'pausada';
        x.error = 'Sin internet. Seguirá sola cuando vuelva la señal.';
      }
    }
    persistir();
    return avisar();
  }

  activa = t;
  t.estado = 'descargando';
  t.error = null;
  avisar();
  try {
    const r = await descargar(t);
    await db.borrarPartes(t.id).catch(() => {});
    if (r.estado === 'incompatible') {
      t.estado = 'error';
      t.error = 'Lo que se descargó no es un audio que el celular pueda reproducir.';
    } else {
      t.estado = 'lista';
      t.resultado = r.estado;
      t.cancionId = r.cancion?.id || null;
    }
    espera = 15000;
  } catch (e) {
    if (t.cancelada) {
      tareas = tareas.filter((x) => x !== t);
      await db.borrarPartes(t.id).catch(() => {});
    } else if (e?.name === 'QuotaExceededError') {
      t.estado = 'error';
      t.error = 'No queda espacio en el celular. Borra algunas canciones o fotos y reintenta.';
    } else if (e instanceof ErrorDescarga) {
      t.estado = 'error';
      t.error = e.message;
    } else if (!t.recibidos && navigator.onLine && (await hayRed(t.url))) {
      t.estado = 'error';
      t.error = 'Ese sitio no deja descargar desde la app. Descarga el archivo con el navegador y agrégalo desde «Tu celular».';
    } else {
      t.estado = 'pausada';
      t.error = 'Se cortó la señal. Seguirá sola desde donde iba.';
      programarReintento();
    }
  } finally {
    activa = null;
    controlador = null;
    persistir();
    avisar();
  }
  siguiente();
}

function nombreDesdeUrl(url) {
  try {
    const ultimo = new URL(url).pathname.split('/').filter(Boolean).pop() || 'audio';
    return decodeURIComponent(ultimo);
  } catch {
    return 'audio';
  }
}

async function bajarCaratula(url) {
  try {
    const r = await fetch(url, { signal: AbortSignal.timeout?.(15000) });
    if (!r.ok) return null;
    const b = await r.blob();
    return b.type.startsWith('image/') && b.size < 8e6 ? b : null;
  } catch {
    return null;
  }
}

async function descargar(t) {
  const previas = await db.partes(t.id);
  let partes = previas.map((p) => p.blob);
  let recibidos = partes.reduce((s, b) => s + b.size, 0);
  let n = previas.length ? Math.max(...previas.map((p) => p.n)) + 1 : 0;

  controlador = new AbortController();
  const pedir = (desde) =>
    fetch(t.url, {
      signal: controlador.signal,
      cache: 'no-store',
      headers: desde ? { Range: `bytes=${desde}-` } : {},
    });

  let resp = await pedir(recibidos);
  if (resp.status === 416 && recibidos) {
    await db.borrarPartes(t.id);
    partes = [];
    recibidos = 0;
    n = 0;
    resp = await pedir(0);
  }
  if (!resp.ok) {
    if (resp.status === 404 || resp.status === 410) throw new ErrorDescarga('El archivo ya no existe en ese enlace.');
    if (resp.status === 401 || resp.status === 403) throw new ErrorDescarga('Ese enlace no deja descargar el archivo.');
    if (resp.status >= 500) throw new TypeError(`Servidor ocupado (${resp.status})`);
    throw new ErrorDescarga(`El servidor respondió con un error (${resp.status}).`);
  }
  if (recibidos && resp.status !== 206) {
    // El servidor no deja continuar: se empieza de cero.
    await db.borrarPartes(t.id);
    partes = [];
    recibidos = 0;
    n = 0;
  }

  const tipo = (resp.headers.get('content-type') || '').split(';')[0].trim().toLowerCase();
  if (!recibidos && (tipo.startsWith('text/') || tipo === 'application/json')) {
    throw new ErrorDescarga('Ese enlace abre una página web, no un archivo de audio. Hace falta el enlace directo al archivo (.mp3, .m4a…).');
  }
  const largo = Number(resp.headers.get('content-length')) || 0;
  if (largo) t.total = recibidos + largo;
  t.recibidos = recibidos;
  if (tipo.startsWith('audio/') || tipo === 'video/mp4' || tipo === 'application/ogg') t.tipo = tipo === 'video/mp4' ? 'audio/mp4' : tipo;
  avisar();

  const lector = resp.body.getReader();
  let trozos = [];
  let enMemoria = 0;
  const volcar = async () => {
    if (!enMemoria) return;
    const b = new Blob(trozos);
    trozos = [];
    enMemoria = 0;
    await db.guardar('parciales', { tarea: t.id, n: n++, blob: b });
    partes.push(b);
  };

  try {
    for (;;) {
      const { done, value } = await lector.read();
      if (done) break;
      trozos.push(value);
      enMemoria += value.byteLength;
      t.recibidos += value.byteLength;
      avisarProgreso();
      if (enMemoria >= TROZO) await volcar();
    }
  } catch (e) {
    if (!t.cancelada) await volcar().catch(() => {});
    throw e;
  }

  const total = partes.reduce((s, b) => s + b.size, 0) + enMemoria;
  if (largo && total < recibidos + largo) {
    await volcar();
    throw new TypeError('Descarga incompleta');
  }

  const blob = new Blob([...partes, ...trozos], { type: t.tipo || '' });
  const caratula = t.caratulaUrl ? await bajarCaratula(t.caratulaUrl) : null;
  const nombre = t.nombre || nombreDesdeUrl(t.url);
  return importarBlob(blob, nombre, {
    titulo: t.titulo,
    artista: t.artista,
    album: t.album,
    pista: t.pista,
    origen: t.origen || 'enlace',
    fuente: t.url,
    pagina: t.pagina,
    licencia: t.licencia,
    caratula,
  });
}
