// Meter canciones en la biblioteca: desde archivos del celular, desde audios compartidos
// por otras apps (WhatsApp, el gestor de archivos…) o desde una descarga.

import * as db from './db.js';
import * as bib from './biblioteca.js';
import { leerEtiquetas, desdeNombre } from './etiquetas.js';

const TIPOS = {
  mp3: 'audio/mpeg',
  m4a: 'audio/mp4',
  mp4: 'audio/mp4',
  aac: 'audio/aac',
  ogg: 'audio/ogg',
  oga: 'audio/ogg',
  opus: 'audio/ogg',
  wav: 'audio/wav',
  flac: 'audio/flac',
  webm: 'audio/webm',
  weba: 'audio/webm',
  '3gp': 'audio/3gpp',
  m4v: 'video/mp4',
  mkv: 'video/x-matroska',
};

export function extension(nombre = '') {
  const m = String(nombre).toLowerCase().match(/\.([a-z0-9]{2,5})$/);
  return m ? m[1] : '';
}

export function mimeDesdeNombre(nombre) {
  return TIPOS[extension(nombre)] || 'audio/mpeg';
}

// Audio, o un video del que solo se escucha el sonido: Snaptube y otras apps a veces guardan
// los mixes como video (MP4). Se guarda el archivo entero, así que pesa lo mismo que el video.
export function esAudio(archivo) {
  const tipo = archivo.type || '';
  return tipo.startsWith('audio/') || tipo.startsWith('video/') || extension(archivo.name) in TIPOS;
}

// Devuelve la duración en segundos, o null si el celular no puede reproducir el archivo.
export function medirDuracion(blob) {
  return new Promise((resolver) => {
    const audio = document.createElement('audio');
    audio.preload = 'metadata';
    const url = URL.createObjectURL(blob);
    let listo = false;
    const fin = (valor) => {
      if (listo) return;
      listo = true;
      clearTimeout(espera);
      audio.removeAttribute('src');
      audio.load();
      URL.revokeObjectURL(url);
      resolver(valor);
    };
    const espera = setTimeout(() => fin(0), 15000);
    audio.addEventListener('loadedmetadata', () => {
      if (audio.duration === Infinity) {
        // Algunos archivos no dicen su duración hasta que se busca el final.
        audio.addEventListener('durationchange', () => {
          if (Number.isFinite(audio.duration)) fin(audio.duration);
        });
        audio.currentTime = 1e7;
      } else fin(Number.isFinite(audio.duration) ? audio.duration : 0);
    });
    audio.addEventListener('error', () => fin(null));
    audio.src = url;
  });
}

function cargarImagen(blob) {
  return new Promise((resolver, rechazar) => {
    const url = URL.createObjectURL(blob);
    const img = new Image();
    img.onload = () => resolver({ img, url });
    img.onerror = () => {
      URL.revokeObjectURL(url);
      rechazar(new Error('Imagen dañada'));
    };
    img.src = url;
  });
}

function reducir(img, lado) {
  const escala = Math.min(1, lado / Math.max(img.naturalWidth, img.naturalHeight));
  const canvas = document.createElement('canvas');
  canvas.width = Math.max(1, Math.round(img.naturalWidth * escala));
  canvas.height = Math.max(1, Math.round(img.naturalHeight * escala));
  canvas.getContext('2d').drawImage(img, 0, 0, canvas.width, canvas.height);
  return new Promise((resolver) => canvas.toBlob(resolver, 'image/jpeg', 0.85));
}

// Las carátulas que traen los MP3 pueden pesar varios MB: se guardan reducidas.
export async function prepararCaratula(blob) {
  if (!blob || !blob.size) return null;
  try {
    const { img, url } = await cargarImagen(blob);
    const [mini, grande] = await Promise.all([reducir(img, 160), reducir(img, 640)]);
    URL.revokeObjectURL(url);
    return mini && grande ? { mini, grande } : null;
  } catch {
    return null;
  }
}

export async function importarBlob(blob, nombre = 'audio', extra = {}) {
  const tipoOriginal = blob.type && blob.type !== 'application/octet-stream' ? blob.type : '';
  const tipo = tipoOriginal || mimeDesdeNombre(nombre);
  const audio = tipoOriginal ? blob : new Blob([blob], { type: tipo });

  const duracion = await medirDuracion(audio);
  if (duracion === null) return { estado: 'incompatible' };

  const etiquetas = await leerEtiquetas(audio);
  const deNombre = desdeNombre(nombre);
  const titulo = (etiquetas.titulo || extra.titulo || deNombre.titulo || 'Sin título').trim();
  const artista = (etiquetas.artista || extra.artista || deNombre.artista || 'Artista desconocido').trim();
  const album = (etiquetas.album || extra.album || '').trim();

  const existente = bib.igual(audio.size, titulo, artista);
  if (existente) return { estado: 'repetida', cancion: existente, carpetaNueva: await anotarCarpeta(existente, extra.carpeta) };

  const caratula = (await prepararCaratula(etiquetas.caratula)) || (await prepararCaratula(extra.caratula));
  const cancion = await bib.agregar(
    {
      titulo,
      artista,
      album,
      pista: etiquetas.pista || extra.pista || null,
      duracion: duracion || 0,
      tipo,
      tamano: audio.size,
      origen: extra.origen || 'celular',
      fuente: extra.fuente || null,
      pagina: extra.pagina || null,
      licencia: extra.licencia || null,
      nombreArchivo: nombre,
      carpeta: extra.carpeta || null,
    },
    audio,
    caratula,
  );
  return { estado: 'ok', cancion };
}

// Una canción que ya estaba pero no sabía de qué carpeta venía: se le anota, sin repetirla.
async function anotarCarpeta(cancion, carpeta) {
  if (!carpeta || cancion.carpeta) return false;
  await bib.actualizar(cancion.id, { carpeta });
  return true;
}

// «Música/Vallenatos/cancion.mp3» → «Música/Vallenatos». Solo lo trae «Agregar una carpeta».
function carpetaDe(archivo) {
  const ruta = archivo.webkitRelativePath || '';
  return ruta.includes('/') ? ruta.slice(0, ruta.lastIndexOf('/')) : null;
}

function resumenVacio() {
  return { ok: 0, repetidas: 0, incompatibles: [], noAudio: 0, sinEspacio: false, nuevas: [], yaEstaban: [], conCarpeta: 0 };
}

function contar(res, r, nombre) {
  if (r.estado === 'ok') {
    res.ok++;
    res.nuevas.push(r.cancion);
  } else if (r.estado === 'repetida') {
    res.repetidas++;
    res.yaEstaban.push(r.cancion);
    if (r.carpetaNueva) res.conCarpeta++;
  } else res.incompatibles.push(nombre);
}

export function importarArchivos(archivos, alProgreso) {
  return bib.enLote(() => importarVarios(archivos, alProgreso));
}

async function importarVarios(archivos, alProgreso) {
  const res = resumenVacio();
  let i = 0;
  for (const archivo of archivos) {
    alProgreso?.(++i, archivos.length);
    if (!esAudio(archivo)) {
      res.noAudio++;
      continue;
    }
    try {
      const carpeta = carpetaDe(archivo);
      // Si ya está (mismo nombre y tamaño) no hace falta leerla: volver a agregar una carpeta es rápido.
      const previa = bib.porArchivo(archivo.size, archivo.name);
      if (previa) {
        contar(res, { estado: 'repetida', cancion: previa, carpetaNueva: await anotarCarpeta(previa, carpeta) }, archivo.name);
        continue;
      }
      contar(res, await importarBlob(archivo, archivo.name, { origen: 'celular', carpeta }), archivo.name);
    } catch (e) {
      if (e?.name === 'QuotaExceededError') {
        res.sinEspacio = true;
        break;
      }
      console.error(e);
      res.incompatibles.push(archivo.name);
    }
  }
  return res;
}

// Audios que llegaron con «Compartir → Tonada». El service worker los deja en la base.
export function procesarEntrantes(alProgreso) {
  return bib.enLote(() => procesarVarios(alProgreso));
}

async function procesarVarios(alProgreso) {
  const entrantes = await db.todos('entrantes');
  if (!entrantes.length) return null;
  const res = resumenVacio();
  let i = 0;
  for (const item of entrantes) {
    alProgreso?.(++i, entrantes.length);
    try {
      contar(res, await importarBlob(item.blob, item.nombre, { origen: 'compartido' }), item.nombre);
    } catch (e) {
      if (e?.name === 'QuotaExceededError') {
        res.sinEspacio = true;
        break;
      }
      console.error(e);
      res.incompatibles.push(item.nombre);
    }
    await db.borrar('entrantes', item.id);
  }
  return res;
}
