// Lee el título, el artista, el álbum y la carátula que vienen dentro del archivo de audio.
// Formatos: MP3 (ID3v1 y ID3v2.2/2.3/2.4), M4A/MP4, FLAC y OGG/Opus.
// Si el archivo no trae nada, se saca lo que se pueda del nombre del archivo.

const latin1 = new TextDecoder('latin1');
const utf8 = new TextDecoder('utf-8');
const utf16le = new TextDecoder('utf-16le');
const utf16be = new TextDecoder('utf-16be');

export async function leerEtiquetas(blob) {
  try {
    const cabeza = new Uint8Array(await blob.slice(0, 12).arrayBuffer());
    let info = {};
    if (ascii(cabeza, 0, 3) === 'ID3') info = await leerId3v2(blob);
    else if (ascii(cabeza, 0, 4) === 'fLaC') info = await leerFlac(blob);
    else if (ascii(cabeza, 4, 4) === 'ftyp') info = await leerMp4(blob);
    else if (ascii(cabeza, 0, 4) === 'OggS') info = await leerOgg(blob);
    if (!info.titulo && !info.artista && blob.size > 128) {
      const v1 = await leerId3v1(blob);
      info = { ...v1, ...info, titulo: info.titulo || v1.titulo, artista: info.artista || v1.artista };
    }
    if (!info.artista && info.artistaAlbum) info.artista = info.artistaAlbum;
    for (const k of ['titulo', 'artista', 'album']) if (info[k]) info[k] = limpiar(info[k]);
    return info;
  } catch (e) {
    console.warn('No se pudieron leer las etiquetas', e);
    return {};
  }
}

// «01 - Diomedes Díaz - La gota fría (Video Oficial).mp3» → artista y título.
export function desdeNombre(nombre = '') {
  let base = String(nombre).replace(/\.[a-z0-9]{2,5}$/i, '');
  base = base.replace(/_/g, ' ').replace(/\s+/g, ' ').trim();
  base = base.replace(/^\d{1,3}\s*[-.)]\s*/, '');
  base = base.replace(/\s*[([][^)\]]*(video|audio|letra|lyric|oficial|official|\bhd\b|\bhq\b)[^)\]]*[)\]]/gi, '').trim();
  const partes = base.split(/\s+[-–—]\s+/);
  if (partes.length >= 2 && partes[0] && partes[1]) {
    return { artista: partes[0].trim(), titulo: partes.slice(1).join(' - ').trim() };
  }
  return { titulo: base };
}

function limpiar(texto) {
  return String(texto).replace(/\u0000/g, '').replace(/\s+/g, ' ').trim();
}

function ascii(b, i, n) {
  let s = '';
  for (let k = 0; k < n && i + k < b.length; k++) s += String.fromCharCode(b[i + k]);
  return s;
}

function sincronizado(b, i) {
  return ((b[i] & 0x7f) << 21) | ((b[i + 1] & 0x7f) << 14) | ((b[i + 2] & 0x7f) << 7) | (b[i + 3] & 0x7f);
}

function u32(b, i) {
  return ((b[i] << 24) >>> 0) + (b[i + 1] << 16) + (b[i + 2] << 8) + b[i + 3];
}

function quitarDesincronizacion(b) {
  const salida = new Uint8Array(b.length);
  let j = 0;
  for (let i = 0; i < b.length; i++) {
    salida[j++] = b[i];
    if (b[i] === 0xff && b[i + 1] === 0x00) i++;
  }
  return salida.subarray(0, j);
}

function decodificar(codificacion, b) {
  if (codificacion === 1) {
    if (b[0] === 0xfe && b[1] === 0xff) return utf16be.decode(b.subarray(2));
    if (b[0] === 0xff && b[1] === 0xfe) return utf16le.decode(b.subarray(2));
    return utf16le.decode(b);
  }
  if (codificacion === 2) return utf16be.decode(b);
  if (codificacion === 3) return utf8.decode(b);
  return latin1.decode(b);
}

function textoMarco(b) {
  if (!b.length) return '';
  const texto = decodificar(b[0], b.subarray(1));
  // En ID3v2.4 puede haber varios valores separados por un carácter nulo: se toma el primero.
  return (texto.split('\u0000').find((x) => x.trim()) || '').trim();
}

function tipoImagen(datos, mime) {
  if (mime && mime.startsWith('image/')) return mime === 'image/jpg' ? 'image/jpeg' : mime;
  if (datos[0] === 0xff && datos[1] === 0xd8) return 'image/jpeg';
  if (datos[0] === 0x89 && datos[1] === 0x50) return 'image/png';
  return 'image/jpeg';
}

function imagenId3(b, esV22) {
  const codificacion = b[0];
  let p;
  let mime = '';
  if (esV22) {
    const formato = ascii(b, 1, 3).toUpperCase();
    mime = formato === 'PNG' ? 'image/png' : 'image/jpeg';
    p = 4;
  } else {
    const fin = b.indexOf(0, 1);
    if (fin < 0) return null;
    mime = latin1.decode(b.subarray(1, fin)).toLowerCase();
    p = fin + 1;
  }
  const tipo = b[p];
  p += 1;
  if (codificacion === 1 || codificacion === 2) {
    while (p + 1 < b.length && !(b[p] === 0 && b[p + 1] === 0)) p += 2;
    p += 2;
  } else {
    while (p < b.length && b[p] !== 0) p++;
    p += 1;
  }
  if (p >= b.length) return null;
  const datos = b.slice(p);
  return { blob: new Blob([datos], { type: tipoImagen(datos, mime) }), portada: tipo === 3 };
}

async function leerId3v2(blob) {
  const cab = new Uint8Array(await blob.slice(0, 10).arrayBuffer());
  const version = cab[3];
  const banderas = cab[5];
  const tamano = sincronizado(cab, 6);
  let datos = new Uint8Array(await blob.slice(10, 10 + tamano).arrayBuffer());
  if (banderas & 0x80 && version < 4) datos = quitarDesincronizacion(datos);

  let pos = 0;
  if (banderas & 0x40) {
    if (version === 3) pos = 4 + u32(datos, 0);
    else if (version === 4) pos = sincronizado(datos, 0);
  }

  const r = {};
  let mejorImagen = null;
  const largoId = version === 2 ? 3 : 4;
  const largoCabecera = version === 2 ? 6 : 10;

  while (pos + largoCabecera <= datos.length) {
    const id = ascii(datos, pos, largoId);
    if (!/^[A-Z0-9]+$/.test(id)) break;
    let largo;
    if (version === 2) largo = (datos[pos + 3] << 16) | (datos[pos + 4] << 8) | datos[pos + 5];
    else if (version === 4) largo = sincronizado(datos, pos + 4);
    else largo = u32(datos, pos + 4);
    const inicio = pos + largoCabecera;
    const fin = inicio + largo;
    if (largo <= 0 || fin > datos.length) break;
    pos = fin;

    let cuerpo = datos.subarray(inicio, fin);
    if (version === 3) {
      const formato = datos[inicio - 1];
      if (formato & 0xc0) continue; // comprimido o cifrado
      if (formato & 0x20) cuerpo = cuerpo.subarray(1);
    } else if (version === 4) {
      const formato = datos[inicio - 1];
      if (formato & 0x0c) continue;
      if (formato & 0x40) cuerpo = cuerpo.subarray(1);
      if (formato & 0x02) cuerpo = quitarDesincronizacion(cuerpo);
      if (formato & 0x01) cuerpo = cuerpo.subarray(4);
    }

    switch (id) {
      case 'TIT2':
      case 'TT2':
        r.titulo = textoMarco(cuerpo);
        break;
      case 'TPE1':
      case 'TP1':
        r.artista = textoMarco(cuerpo);
        break;
      case 'TPE2':
      case 'TP2':
        r.artistaAlbum = textoMarco(cuerpo);
        break;
      case 'TALB':
      case 'TAL':
        r.album = textoMarco(cuerpo);
        break;
      case 'TRCK':
      case 'TRK':
        r.pista = parseInt(textoMarco(cuerpo), 10) || undefined;
        break;
      case 'APIC':
      case 'PIC': {
        const img = imagenId3(cuerpo, version === 2);
        if (img && (!mejorImagen || (img.portada && !mejorImagen.portada))) mejorImagen = img;
        break;
      }
    }
  }
  if (mejorImagen) r.caratula = mejorImagen.blob;
  return r;
}

async function leerId3v1(blob) {
  const b = new Uint8Array(await blob.slice(blob.size - 128).arrayBuffer());
  if (ascii(b, 0, 3) !== 'TAG') return {};
  const campo = (i, n) => latin1.decode(b.subarray(i, i + n)).replace(/\u0000.*$/, '').trim();
  return { titulo: campo(3, 30), artista: campo(33, 30), album: campo(63, 30) };
}

function comentarioVorbis(clave, valor, r) {
  const k = clave.toUpperCase();
  if (k === 'TITLE') r.titulo ??= valor;
  else if (k === 'ARTIST') r.artista ??= valor;
  else if (k === 'ALBUMARTIST' || k === 'ALBUM ARTIST') r.artistaAlbum ??= valor;
  else if (k === 'ALBUM') r.album ??= valor;
  else if (k === 'TRACKNUMBER') r.pista ??= parseInt(valor, 10) || undefined;
}

function comentariosVorbis(d, inicio, r) {
  const dv = new DataView(d.buffer, d.byteOffset, d.byteLength);
  let p = inicio;
  if (p + 4 > d.length) return;
  p += 4 + dv.getUint32(p, true);
  if (p + 4 > d.length) return;
  const cantidad = dv.getUint32(p, true);
  p += 4;
  for (let i = 0; i < cantidad && i < 500 && p + 4 <= d.length; i++) {
    const largo = dv.getUint32(p, true);
    p += 4;
    if (p + largo > d.length) break;
    const texto = utf8.decode(d.subarray(p, p + largo));
    p += largo;
    const igual = texto.indexOf('=');
    if (igual > 0) comentarioVorbis(texto.slice(0, igual), texto.slice(igual + 1), r);
  }
}

function imagenFlac(d) {
  const dv = new DataView(d.buffer, d.byteOffset, d.byteLength);
  let p = 4;
  const largoMime = dv.getUint32(p);
  p += 4;
  const mime = latin1.decode(d.subarray(p, p + largoMime));
  p += largoMime;
  p += 4 + dv.getUint32(p);
  p += 16;
  const largo = dv.getUint32(p);
  p += 4;
  const datos = d.slice(p, p + largo);
  return new Blob([datos], { type: tipoImagen(datos, mime) });
}

async function leerFlac(blob) {
  const r = {};
  let pos = 4;
  for (let i = 0; i < 64 && pos + 4 <= blob.size; i++) {
    const cab = new Uint8Array(await blob.slice(pos, pos + 4).arrayBuffer());
    const ultimo = cab[0] & 0x80;
    const tipo = cab[0] & 0x7f;
    const largo = (cab[1] << 16) | (cab[2] << 8) | cab[3];
    if (tipo === 4 || (tipo === 6 && !r.caratula)) {
      const d = new Uint8Array(await blob.slice(pos + 4, pos + 4 + largo).arrayBuffer());
      try {
        if (tipo === 4) comentariosVorbis(d, 0, r);
        else r.caratula = imagenFlac(d);
      } catch {
        /* bloque dañado: se ignora */
      }
    }
    pos += 4 + largo;
    if (ultimo) break;
  }
  return r;
}

function buscarBytes(b, patron) {
  fuera: for (let i = 0; i <= b.length - patron.length; i++) {
    for (let j = 0; j < patron.length; j++) if (b[i + j] !== patron[j]) continue fuera;
    return i;
  }
  return -1;
}

async function leerOgg(blob) {
  const b = new Uint8Array(await blob.slice(0, 65536).arrayBuffer());
  const r = {};
  let i = buscarBytes(b, [0x03, 0x76, 0x6f, 0x72, 0x62, 0x69, 0x73]); // \x03vorbis
  if (i >= 0) {
    comentariosVorbis(b, i + 7, r);
    return r;
  }
  i = buscarBytes(b, [0x4f, 0x70, 0x75, 0x73, 0x54, 0x61, 0x67, 0x73]); // OpusTags
  if (i >= 0) comentariosVorbis(b, i + 8, r);
  return r;
}

function cajas(d, inicio, fin, alEncontrar) {
  let p = inicio;
  while (p + 8 <= fin) {
    const tamano = u32(d, p);
    const tipo = ascii(d, p + 4, 4);
    if (tamano < 8 || p + tamano > fin) break;
    alEncontrar(tipo, p + 8, p + tamano);
    p += tamano;
  }
}

async function leerMp4(blob) {
  let pos = 0;
  while (pos + 8 <= blob.size) {
    const c = new Uint8Array(await blob.slice(pos, pos + 16).arrayBuffer());
    const dv = new DataView(c.buffer);
    let tamano = dv.getUint32(0);
    const tipo = ascii(c, 4, 4);
    let cabecera = 8;
    if (tamano === 1) {
      tamano = Number(dv.getBigUint64(8));
      cabecera = 16;
    } else if (tamano === 0) tamano = blob.size - pos;
    if (tamano < 8) break;
    if (tipo === 'moov') {
      const moov = new Uint8Array(await blob.slice(pos + cabecera, pos + tamano).arrayBuffer());
      return etiquetasMp4(moov);
    }
    pos += tamano;
  }
  return {};
}

function etiquetasMp4(moov) {
  const r = {};
  cajas(moov, 0, moov.length, (t1, i1, f1) => {
    if (t1 !== 'udta') return;
    cajas(moov, i1, f1, (t2, i2, f2) => {
      if (t2 !== 'meta') return;
      // En ISO «meta» trae 4 bytes de versión antes de sus cajas; en QuickTime no.
      const inicio = ascii(moov, i2 + 4, 4) === 'hdlr' ? i2 : i2 + 4;
      cajas(moov, inicio, f2, (t3, i3, f3) => {
        if (t3 !== 'ilst') return;
        cajas(moov, i3, f3, (clave, i4, f4) => {
          cajas(moov, i4, f4, (t5, i5, f5) => {
            if (t5 !== 'data') return;
            const tipoDato = u32(moov, i5) & 0xffffff;
            const valor = moov.subarray(i5 + 8, f5);
            const texto = () => utf8.decode(valor).trim();
            if (clave === '\u00a9nam') r.titulo = texto();
            else if (clave === '\u00a9ART') r.artista = texto();
            else if (clave === 'aART') r.artistaAlbum = texto();
            else if (clave === '\u00a9alb') r.album = texto();
            else if (clave === 'trkn' && valor.length >= 4) r.pista = ((valor[2] << 8) | valor[3]) || undefined;
            else if (clave === 'covr' && !r.caratula) {
              const tipo = tipoDato === 14 ? 'image/png' : tipoImagen(valor, tipoDato === 13 ? 'image/jpeg' : '');
              r.caratula = new Blob([valor.slice()], { type: tipo });
            }
          });
        });
      });
    });
  });
  return r;
}
