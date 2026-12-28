// La biblioteca en memoria: canciones y listas. Los datos se leen una vez de la base
// al abrir la app y cada cambio se guarda enseguida.

import * as db from './db.js';
import { comparar, normalizar, nuevoId } from './util.js';

let canciones = [];
const porId = new Map();
let listas = [];
const oyentes = new Set();

export function alCambiar(fn) {
  oyentes.add(fn);
  return () => oyentes.delete(fn);
}

// Al agregar muchas canciones seguidas (una carpeta entera) no se avisa de cada una: las
// pantallas se volverían a dibujar cientos de veces. Se avisa a lo sumo cada 1,5 s y al final.
let enCurso = 0;
let pendiente = false;
let espera = null;

function soltarPendiente() {
  espera = null;
  if (!pendiente) return;
  pendiente = false;
  emitir('canciones');
}

export async function enLote(fn) {
  enCurso++;
  try {
    return await fn();
  } finally {
    if (--enCurso === 0) {
      clearTimeout(espera);
      soltarPendiente();
    }
  }
}

function avisar(tipo) {
  if (enCurso && tipo === 'canciones') {
    pendiente = true;
    espera ??= setTimeout(soltarPendiente, 1500);
    return;
  }
  emitir(tipo);
}

function emitir(tipo) {
  for (const fn of oyentes) {
    try {
      fn(tipo);
    } catch (e) {
      console.error(e);
    }
  }
}

export async function cargar() {
  canciones = await db.todos('canciones');
  porId.clear();
  for (const c of canciones) porId.set(c.id, c);
  listas = await db.todos('listas');
  avisar('canciones');
  avisar('listas');
}

export const todas = () => canciones;
export const cancion = (id) => porId.get(id);
export const lista = (id) => listas.find((l) => l.id === id);
export const todasLasListas = () => [...listas].sort((a, b) => b.creada - a.creada);

export async function agregar(datos, audio, caratula) {
  const c = {
    id: nuevoId(),
    agregada: Date.now(),
    favorita: false,
    favoritaEn: 0,
    reproducciones: 0,
    ultimaVez: 0,
    ...datos,
    tieneCaratula: Boolean(caratula),
  };
  await db.agregarCancion(c, audio, caratula);
  canciones.push(c);
  porId.set(c.id, c);
  avisar('canciones');
  return c;
}

export async function actualizar(id, cambios) {
  const c = porId.get(id);
  if (!c) return;
  Object.assign(c, cambios);
  await db.guardar('canciones', c);
  avisar('canciones');
}

export function alternarFavorita(id) {
  const c = porId.get(id);
  if (!c) return;
  return actualizar(id, { favorita: !c.favorita, favoritaEn: c.favorita ? 0 : Date.now() });
}

export async function registrarReproduccion(id) {
  const c = porId.get(id);
  if (!c) return;
  c.reproducciones = (c.reproducciones || 0) + 1;
  c.ultimaVez = Date.now();
  await db.guardar('canciones', c);
  avisar('reproducciones');
}

export async function eliminar(ids) {
  const quitar = new Set(ids);
  for (const id of ids) await db.eliminarCancion(id);
  canciones = canciones.filter((c) => !quitar.has(c.id));
  for (const id of ids) porId.delete(id);
  for (const l of listas) {
    const antes = l.canciones.length;
    l.canciones = l.canciones.filter((id) => !quitar.has(id));
    if (l.canciones.length !== antes) await db.guardar('listas', l);
  }
  avisar('canciones');
  avisar('listas');
}

// ---------- Consultas ----------

const ordenAlbum = (a, b) => (a.pista || 999) - (b.pista || 999) || comparar(a.titulo, b.titulo);

export function ordenar(lista, criterio) {
  const copia = [...lista];
  if (criterio === 'titulo') return copia.sort((a, b) => comparar(a.titulo, b.titulo));
  if (criterio === 'artista') {
    return copia.sort((a, b) => comparar(a.artista, b.artista) || comparar(a.album || '', b.album || '') || ordenAlbum(a, b));
  }
  return copia.sort((a, b) => b.agregada - a.agregada);
}

function agrupar(clave) {
  const grupos = new Map();
  for (const c of canciones) {
    const k = (clave(c) || '').trim();
    if (!k) continue;
    if (!grupos.has(k)) grupos.set(k, []);
    grupos.get(k).push(c);
  }
  return grupos;
}

const muestra = (cs) => cs.find((c) => c.tieneCaratula) || cs[0];

export function artistas() {
  return [...agrupar((c) => c.artista)]
    .map(([nombre, cs]) => ({ nombre, canciones: cs, muestra: muestra(cs) }))
    .sort((a, b) => comparar(a.nombre, b.nombre));
}

export function albumes() {
  return [...agrupar((c) => c.album)]
    .map(([nombre, cs]) => {
      const nombres = new Set(cs.map((c) => c.artista));
      return {
        nombre,
        artista: nombres.size === 1 ? cs[0].artista : 'Varios artistas',
        canciones: cs.sort(ordenAlbum),
        muestra: muestra(cs),
      };
    })
    .sort((a, b) => comparar(a.nombre, b.nombre));
}

export function deArtista(nombre) {
  return canciones
    .filter((c) => c.artista === nombre)
    .sort((a, b) => comparar(a.album || '\uffff', b.album || '\uffff') || ordenAlbum(a, b));
}

export function deAlbum(nombre) {
  return canciones.filter((c) => c.album === nombre).sort(ordenAlbum);
}

export const favoritas = () => canciones.filter((c) => c.favorita).sort((a, b) => (b.favoritaEn || 0) - (a.favoritaEn || 0));
export const recientes = (n = 50) => canciones.filter((c) => c.ultimaVez).sort((a, b) => b.ultimaVez - a.ultimaVez).slice(0, n);
export const masEscuchadas = (n = 50) => canciones.filter((c) => c.reproducciones).sort((a, b) => b.reproducciones - a.reproducciones || b.ultimaVez - a.ultimaVez).slice(0, n);
export const recienAgregadas = (n = 12) => [...canciones].sort((a, b) => b.agregada - a.agregada).slice(0, n);
export const muestraDe = muestra;

export function cancionesDeLista(id) {
  const l = lista(id);
  return l ? l.canciones.map((x) => porId.get(x)).filter(Boolean) : [];
}

export function existeFuente(url) {
  return Boolean(url) && canciones.some((c) => c.fuente === url);
}

// La canción igual que ya está guardada (mismo tamaño, nombre y artista), o undefined.
export function igual(tamano, titulo, artista) {
  const t = normalizar(titulo);
  const a = normalizar(artista);
  return canciones.find((c) => c.tamano === tamano && normalizar(c.titulo) === t && normalizar(c.artista) === a);
}

// La misma canción por archivo (mismo nombre y tamaño): sirve para no volver a leerla entera.
export function porArchivo(tamano, nombre) {
  return canciones.find((c) => c.tamano === tamano && c.nombreArchivo === nombre);
}

// Carpetas del celular de donde vienen las canciones (solo las agregadas con «Agregar una carpeta»).
export function carpetas() {
  const grupos = new Map();
  for (const c of canciones) {
    if (!c.carpeta) continue;
    if (!grupos.has(c.carpeta)) grupos.set(c.carpeta, []);
    grupos.get(c.carpeta).push(c);
  }
  return [...grupos].map(([ruta, lista]) => {
    const partes = ruta.split('/');
    return { ruta, nombre: partes.at(-1), padre: partes.slice(0, -1).join(' / '), canciones: lista, muestra: muestraDe(lista) };
  }).sort((a, b) => comparar(a.nombre, b.nombre) || comparar(a.ruta, b.ruta));
}

// Las canciones de una carpeta, en el orden en que las muestra el administrador de archivos.
export function deCarpeta(ruta) {
  return canciones.filter((c) => c.carpeta === ruta).sort((a, b) => comparar(a.nombreArchivo || a.titulo, b.nombreArchivo || b.titulo));
}

export function duplicada(tamano, titulo, artista) {
  return Boolean(igual(tamano, titulo, artista));
}

export function buscar(texto) {
  const palabras = normalizar(texto).split(/\s+/).filter(Boolean);
  const coincide = (...campos) => {
    const todo = normalizar(campos.join(' '));
    return palabras.every((p) => todo.includes(p));
  };
  if (!palabras.length) return { canciones: [], artistas: [], albumes: [], listas: [] };
  return {
    canciones: canciones.filter((c) => coincide(c.titulo, c.artista, c.album)).sort((a, b) => comparar(a.titulo, b.titulo)),
    artistas: artistas().filter((a) => coincide(a.nombre)),
    albumes: albumes().filter((a) => coincide(a.nombre, a.artista)),
    listas: todasLasListas().filter((l) => coincide(l.nombre)),
  };
}

// ---------- Listas ----------

export async function crearLista(nombre) {
  const l = { id: nuevoId(), nombre: nombre.trim(), canciones: [], creada: Date.now() };
  await db.guardar('listas', l);
  listas.push(l);
  avisar('listas');
  return l;
}

export async function renombrarLista(id, nombre) {
  const l = lista(id);
  if (!l) return;
  l.nombre = nombre.trim();
  await db.guardar('listas', l);
  avisar('listas');
}

export async function eliminarLista(id) {
  await db.borrar('listas', id);
  listas = listas.filter((l) => l.id !== id);
  avisar('listas');
}

export async function agregarALista(id, ids) {
  const l = lista(id);
  if (!l) return 0;
  const nuevas = ids.filter((x) => !l.canciones.includes(x));
  if (!nuevas.length) return 0;
  l.canciones.push(...nuevas);
  await db.guardar('listas', l);
  avisar('listas');
  return nuevas.length;
}

export async function quitarDeLista(id, idCancion) {
  const l = lista(id);
  if (!l) return;
  l.canciones = l.canciones.filter((x) => x !== idCancion);
  await db.guardar('listas', l);
  avisar('listas');
}
