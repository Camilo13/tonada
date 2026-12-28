// Música libre de Internet Archive (archive.org). No necesita cuenta ni clave.
// Solo se busca en colecciones donde publican los propios artistas y sellos: Jamendo,
// Free Music Archive y los sellos netlabel. En «Community Audio» cualquiera sube
// cualquier cosa y le pone la licencia que quiera (hay discos comerciales marcados
// como Creative Commons), por eso queda fuera aunque diga tener licencia.

import { desdeNombre } from './etiquetas.js';
import { comparar } from './util.js';

const BASE = 'https://archive.org';
const CURADAS = ['jamendo-albums', 'freemusicarchive', 'netlabels'];
const GENERICOS = /^(vv\.?\s?aa\.?|varios( artistas)?|various( artists)?|va|desconocido|unknown)$/i;

function conLimite(ms) {
  return typeof AbortSignal !== 'undefined' && AbortSignal.timeout ? AbortSignal.timeout(ms) : undefined;
}

function texto(valor) {
  if (Array.isArray(valor)) return [...new Set(valor.filter(Boolean))].join(', ');
  return valor ? String(valor) : '';
}

// Algunos artistas de Jamendo aparecen con su correo como nombre: no se muestra.
function sinCorreo(valor) {
  return texto(valor)
    .replace(/\S+@\S+\.[a-z]{2,}/gi, '')
    .replace(/^[\s,·–-]+|[\s,·–-]+$/g, '')
    .trim();
}

function limpiarConsulta(q) {
  return q
    .replace(/[\\+\-!(){}[\]^"~*?:/]|&&|\|\|/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

export const portadaDe = (id) => `${BASE}/services/img/${encodeURIComponent(id)}`;

export function fuenteDe(colecciones) {
  const c = [].concat(colecciones || []);
  if (c.includes('jamendo-albums')) return 'Jamendo';
  if (c.includes('freemusicarchive')) return 'Free Music Archive';
  if (c.includes('netlabels')) return 'Sello netlabel';
  return '';
}

export function nombreLicencia(url, fuente = '') {
  // Todo lo de Jamendo es Creative Commons, aunque el archivo no lo diga.
  if (!url) return fuente === 'Jamendo' ? 'Creative Commons (Jamendo)' : 'Licencia libre';
  const u = url.toLowerCase();
  if (u.includes('fma_license')) return 'Licencia Free Music Archive';
  if (u.includes('publicdomain/zero')) return 'Dominio público (CC0)';
  if (u.includes('publicdomain')) return 'Dominio público';
  const m = u.match(/licenses\/([a-z-]+)/);
  if (m) return `Creative Commons ${m[1].toUpperCase()}`;
  return 'Licencia libre';
}

export async function buscar(consulta, pagina = 1) {
  const palabras = limpiarConsulta(consulta).split(' ').filter(Boolean);
  if (!palabras.length) return { total: 0, items: [] };
  const q = `(${palabras.join(' AND ')}) AND mediatype:(audio) AND collection:(${CURADAS.join(' OR ')})`;
  const p = new URLSearchParams({ q, rows: '20', page: String(pagina), output: 'json' });
  for (const campo of ['identifier', 'title', 'creator', 'licenseurl', 'collection']) p.append('fl[]', campo);
  const r = await fetch(`${BASE}/advancedsearch.php?${p}`, { signal: conLimite(25000) });
  if (!r.ok) throw new Error(`Internet Archive respondió ${r.status}`);
  const j = await r.json();
  const docs = j.response?.docs || [];
  return {
    total: j.response?.numFound || 0,
    items: docs.map((d) => ({
      id: d.identifier,
      titulo: sinCorreo(d.title) || d.identifier,
      artista: sinCorreo(d.creator),
      licencia: d.licenseurl ? texto(d.licenseurl) : '',
      fuente: fuenteDe(d.collection),
      portada: portadaDe(d.identifier),
    })),
  };
}

function duracion(valor) {
  if (!valor) return 0;
  const s = String(valor);
  if (s.includes(':')) return s.split(':').map(Number).reduce((total, x) => total * 60 + (x || 0), 0);
  return Number(s) || 0;
}

function textoPlano(html) {
  if (!html) return '';
  const doc = new DOMParser().parseFromString(`<body>${texto(html)}</body>`, 'text/html');
  return (doc.body.textContent || '').replace(/\s+\n/g, '\n').replace(/\n{3,}/g, '\n\n').trim();
}

// La portada para guardar junto a la canción. /services/img/ sirve para mostrarla con <img>,
// pero no deja leerla desde otra página (CORS); los archivos de /download/ sí.
function imagenDelAlbum(id, archivos) {
  const imagenes = archivos.filter((f) => /\.(jpe?g|png)$/i.test(f.name) && !/spectrogram|waveform|^__ia_thumb/i.test(`${f.format} ${f.name}`));
  const originales = imagenes.filter((f) => f.source === 'original' && Number(f.size || 0) < 4e6);
  const elegida =
    originales.find((f) => /cover|front|folder|portada|caratula|carátula|tapa/i.test(f.name)) ||
    originales[0] ||
    imagenes.find((f) => /thumb/i.test(f.format || ''));
  return elegida ? `${BASE}/download/${encodeURIComponent(id)}/${elegida.name.split('/').map(encodeURIComponent).join('/')}` : '';
}

const esLigero = (f) => /\.(mp3|ogg|opus|m4a)$/i.test(f.name);
const esMp3 = (f) => /\.mp3$/i.test(f.name);

// ahorro = true elige el archivo más liviano (normalmente el Ogg, unas 3 veces menos datos).
export async function detalle(id, { ahorro = false } = {}) {
  const r = await fetch(`${BASE}/metadata/${encodeURIComponent(id)}`, { signal: conLimite(25000) });
  if (!r.ok) throw new Error(`Internet Archive respondió ${r.status}`);
  const m = await r.json();
  if (!m?.metadata) throw new Error('No se encontró esa música.');
  const md = m.metadata;
  const creador = sinCorreo(md.creator);
  const audios = (m.files || []).filter((f) => /\.(mp3|ogg|opus|m4a|flac|wav)$/i.test(f.name));

  // Un mismo tema suele venir en varios formatos: se agrupan por el archivo original.
  const grupos = new Map();
  for (const f of audios) {
    const clave = f.source === 'derivative' && f.original ? f.original : f.name;
    if (!grupos.has(clave)) grupos.set(clave, []);
    grupos.get(clave).push(f);
  }

  const pistas = [];
  for (const archivos of grupos.values()) {
    const ligeros = archivos.filter(esLigero);
    let f;
    if (ligeros.length) {
      f = ahorro
        ? ligeros.reduce((a, b) => (Number(b.size) < Number(a.size) ? b : a))
        : ligeros.find((x) => /vbr mp3/i.test(x.format || '')) || ligeros.find(esMp3) || ligeros[0];
    } else f = archivos[0];

    const base = f.title ? { titulo: texto(f.title) } : desdeNombre(f.name.split('/').pop());
    let artista = sinCorreo(f.artist) || sinCorreo(f.creator) || '';
    let titulo = base.titulo || f.name;
    const porNombre = desdeNombre(titulo);
    if ((!artista || GENERICOS.test(artista)) && porNombre.artista) {
      artista = porNombre.artista;
      titulo = porNombre.titulo;
    } else if (!f.title) titulo = porNombre.titulo || titulo;
    if (!artista || GENERICOS.test(artista)) artista = base.artista || (GENERICOS.test(creador) ? '' : creador);

    pistas.push({
      nombre: f.name,
      titulo: titulo.replace(/^\d{1,3}\s*[-.)]\s*/, '').trim() || f.name,
      artista: artista || 'Artista desconocido',
      album: texto(f.album) || texto(md.title),
      pista: parseInt(f.track, 10) || null,
      duracion: duracion(f.length),
      tamano: Number(f.size) || 0,
      pesado: !esLigero(f),
      url: `${BASE}/download/${encodeURIComponent(id)}/${f.name.split('/').map(encodeURIComponent).join('/')}`,
    });
  }
  pistas.sort((a, b) => (a.pista || 9999) - (b.pista || 9999) || comparar(a.nombre, b.nombre));

  return {
    id,
    titulo: sinCorreo(md.title) || id,
    artista: creador,
    descripcion: textoPlano(md.description).slice(0, 1500),
    licencia: texto(md.licenseurl),
    fuente: fuenteDe(md.collection),
    fecha: texto(md.date || md.year),
    portada: portadaDe(id),
    portadaParaGuardar: imagenDelAlbum(id, m.files || []),
    pagina: `${BASE}/details/${encodeURIComponent(id)}`,
    pistas,
  };
}
