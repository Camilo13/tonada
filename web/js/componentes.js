// Componentes que se repiten en varias pantallas: filas de canciones, menús de canción,
// cabeceras de álbum o lista, tarjetas y el flujo de agregar canciones.

import { h, formatoTiempo, formatoDuracionLarga, plural } from './util.js';
import { icono } from './iconos.js';
import * as bib from './biblioteca.js';
import * as rep from './reproductor.js';
import * as sis from './sistema.js';
import { esAudio, importarArchivos } from './importar.js';
import { aviso, cerrarCapa, confirmar, formulario, hoja, menu, olvidarCaratula, portada, volver } from './ui.js';

export const ids = (canciones) => canciones.map((c) => c.id);

export function resumen(canciones) {
  const total = canciones.reduce((s, c) => s + (c.duracion || 0), 0);
  return `${plural(canciones.length, 'canción', 'canciones')}${total ? ' · ' + formatoDuracionLarga(total) : ''}`;
}

const irA = (hash) => {
  location.hash = hash;
};

// ---------- Filas ----------

export function filaCancion(c, { alTocar, numero = null, contexto = {} } = {}) {
  const sub = [c.artista, c.duracion ? formatoTiempo(c.duracion) : ''].filter(Boolean).join(' · ');
  const fila = h(
    'div',
    { class: 'fila', dataset: { cancion: c.id } },
    h(
      'button',
      { class: 'fila-principal', onclick: alTocar, 'aria-label': `Reproducir ${c.titulo}, de ${c.artista}` },
      numero != null ? h('span', { class: 'fila-numero' }, numero) : portada(c),
      h(
        'span',
        { class: 'fila-texto' },
        h('span', { class: 'fila-titulo' }, c.titulo),
        h('span', { class: 'fila-sub' }, c.favorita ? icono('corazonLleno', 'fila-fav') : null, h('span', { class: 'recorte' }, sub)),
      ),
    ),
    h(
      'button',
      {
        class: 'boton-icono fila-menu',
        'aria-label': `Opciones de ${c.titulo}`,
        onclick: () => menuCancion(c, contexto),
      },
      icono('mas'),
    ),
  );
  // Mantener presionada la fila también abre las opciones.
  fila.addEventListener('contextmenu', (e) => {
    e.preventDefault();
    menuCancion(c, contexto);
  });
  if (rep.estado().id === c.id) fila.classList.add('sonando');
  return fila;
}

export function listaCanciones(canciones, { origen = '', contexto = {}, numerada = false } = {}) {
  const lista = ids(canciones);
  const cont = h('div', { class: 'lista-canciones' });
  const frag = document.createDocumentFragment();
  canciones.forEach((c, i) => {
    frag.append(
      filaCancion(c, {
        numero: numerada ? c.pista || i + 1 : null,
        contexto,
        alTocar: () => rep.reproducirLista(lista, i, { origen }),
      }),
    );
  });
  cont.append(frag);
  return cont;
}

// ---------- Lista con barra de letras a la derecha (deslizar para saltar) ----------

function letraDe(texto) {
  const ch = [...(texto || '').trim()][0] || '';
  if (ch === 'ñ' || ch === 'Ñ') return 'Ñ';
  const base = ch.normalize('NFD')[0]?.toUpperCase() || '';
  return /[A-Z]/.test(base) ? base : '#';
}

export function listaConLetras(canciones, opciones) {
  const lista = listaCanciones(canciones, opciones);
  const filas = [...lista.children];
  const primera = new Map();
  canciones.forEach((c, i) => {
    const l = letraDe(c.titulo);
    if (!primera.has(l)) primera.set(l, filas[i]);
  });
  const letras = [...primera.keys()];
  if (letras.length < 3) return lista;

  const burbuja = h('div', { class: 'abecedario-burbuja', 'aria-hidden': 'true' });
  const botones = letras.map((l) => h('button', { class: 'abecedario-letra', 'aria-label': l === '#' ? 'Ir a las que empiezan con número o signo' : `Ir a la ${l}`, onclick: () => ir(l) }, l));
  const barra = h('div', { class: 'abecedario', role: 'group', 'aria-label': 'Saltar a una letra' }, botones);
  const cont = h('div', { class: 'con-abecedario' }, barra, burbuja, lista);

  let arrastrando = null;
  let ultima = '';
  let ocultar = null;
  const margenArriba = () => parseFloat(getComputedStyle(document.querySelector('main')).paddingTop) || 8;

  function ir(l) {
    const fila = primera.get(l);
    if (!fila) return;
    window.scrollTo({ top: fila.getBoundingClientRect().top + window.scrollY - margenArriba(), behavior: 'instant' });
  }

  // La barra va fija a la derecha: empieza donde empieza la lista y termina antes del mini reproductor.
  function acomodar() {
    if (arrastrando || !cont.isConnected) return;
    const r = cont.getBoundingClientRect();
    const main = document.querySelector('main');
    const derecha = Math.min(window.innerWidth, r.right + (parseFloat(getComputedStyle(main).paddingRight) || 16));
    let piso = window.innerHeight;
    for (const el of [document.querySelector('.nav'), document.getElementById('mini')]) {
      if (!el || el.hidden) continue;
      const t = el.getBoundingClientRect().top;
      if (t > window.innerHeight / 2) piso = Math.min(piso, t);
    }
    const arriba = Math.max(r.top, margenArriba());
    const abajo = Math.min(piso - 10, r.bottom);
    const alto = abajo - arriba;
    barra.style.left = `${derecha - barra.offsetWidth}px`;
    barra.style.top = `${arriba}px`;
    barra.style.height = `${Math.max(0, alto)}px`;
    barra.classList.toggle('oculta', alto < letras.length * 11);
  }

  function letraEn(y) {
    const r = arrastrando;
    const i = Math.min(letras.length - 1, Math.max(0, Math.floor(((y - r.top) / r.height) * letras.length)));
    return letras[i];
  }

  function mover(e) {
    const l = letraEn(e.clientY);
    burbuja.textContent = l;
    burbuja.style.top = `${Math.min(Math.max(e.clientY, arrastrando.top), arrastrando.bottom)}px`;
    if (l === ultima) return;
    ultima = l;
    botones.forEach((b) => b.classList.toggle('activa', b.textContent === l));
    ir(l);
  }

  barra.addEventListener('pointerdown', (e) => {
    arrastrando = barra.getBoundingClientRect();
    ultima = '';
    clearTimeout(ocultar);
    try {
      barra.setPointerCapture(e.pointerId);
    } catch {}
    barra.classList.add('tocando');
    burbuja.style.left = `${arrastrando.left - 14 - 64}px`;
    burbuja.classList.add('visible');
    mover(e);
  });
  barra.addEventListener('pointermove', (e) => arrastrando && mover(e));
  const soltar = () => {
    if (!arrastrando) return;
    arrastrando = null;
    barra.classList.remove('tocando');
    botones.forEach((b) => b.classList.remove('activa'));
    ocultar = setTimeout(() => burbuja.classList.remove('visible'), 350);
    acomodar();
  };
  barra.addEventListener('pointerup', soltar);
  barra.addEventListener('pointercancel', soltar);

  let pedido = 0;
  let estuvo = false;
  const alMover = () => {
    if (cont.isConnected) estuvo = true;
    else if (estuvo) {
      window.removeEventListener('scroll', alMover);
      window.removeEventListener('resize', alMover);
      return;
    }
    cancelAnimationFrame(pedido);
    pedido = requestAnimationFrame(acomodar);
  };
  window.addEventListener('scroll', alMover, { passive: true });
  window.addEventListener('resize', alMover);
  // Al abrir la pantalla hay una animación de entrada: se acomoda en cada cuadro hasta que termine.
  let cuadros = 0;
  const arrancar = () => {
    if (cont.isConnected) {
      estuvo = true;
      acomodar();
    }
    if (cuadros++ < 60) requestAnimationFrame(arrancar);
  };
  requestAnimationFrame(arrancar);
  return cont;
}

export function filaEnlace({ href, arte, titulo, sub, alTocar }) {
  return h(
    href ? 'a' : 'button',
    { class: 'fila fila-enlace', href, onclick: alTocar },
    arte,
    h('span', { class: 'fila-texto' }, h('span', { class: 'fila-titulo' }, titulo), sub && h('span', { class: 'fila-sub' }, h('span', { class: 'recorte' }, sub))),
    icono('adelante', 'fila-flecha'),
  );
}

// ---------- Menú de una canción ----------

export function menuCancion(c, contexto = {}) {
  menu({
    titulo: c.titulo,
    subtitulo: c.artista,
    portada: portada(c, { inmediata: true }),
    opciones: [
      {
        icono: 'despues',
        texto: 'Que suene después de la actual',
        accion: () => {
          rep.reproducirSiguiente([c.id]);
          aviso('Sonará después de la actual');
        },
      },
      {
        icono: 'cola',
        texto: 'Añadir a la cola',
        accion: () => {
          rep.agregarACola([c.id]);
          aviso('Añadida a la cola');
        },
      },
      { icono: 'listaMas', texto: 'Agregar a una lista', accion: () => elegirLista([c.id]) },
      {
        icono: c.favorita ? 'corazonLleno' : 'corazon',
        texto: c.favorita ? 'Quitar de Me gusta' : 'Me gusta',
        accion: () => bib.alternarFavorita(c.id),
      },
      contexto.lista && {
        icono: 'quitar',
        texto: 'Quitar de esta lista',
        accion: async () => {
          await bib.quitarDeLista(contexto.lista, c.id);
          aviso('Quitada de la lista');
        },
      },
      { icono: 'persona', texto: 'Ver artista', accion: () => irA('#/artista/' + encodeURIComponent(c.artista)) },
      c.album && { icono: 'disco', texto: 'Ver álbum', accion: () => irA('#/album/' + encodeURIComponent(c.album)) },
      { icono: 'editar', texto: 'Cambiar nombre o artista', accion: () => editarCancion(c) },
      c.pagina && {
        icono: 'info',
        texto: 'De dónde viene y su licencia',
        accion: () => window.open(c.pagina, '_blank', 'noopener'),
      },
      { icono: 'basura', texto: 'Eliminar del celular', peligro: true, accion: () => eliminarCanciones([c.id]) },
    ],
  });
}

export async function editarCancion(c) {
  const datos = await formulario({
    titulo: 'Cambiar nombre o artista',
    campos: [
      { nombre: 'titulo', etiqueta: 'Nombre de la canción', valor: c.titulo, requerido: true },
      { nombre: 'artista', etiqueta: 'Artista', valor: c.artista, requerido: true },
      { nombre: 'album', etiqueta: 'Álbum (opcional)', valor: c.album || '' },
    ],
  });
  if (!datos) return;
  await bib.actualizar(c.id, datos);
  if (rep.estado().id === c.id) rep.actualizarMetadatos();
  aviso('Cambios guardados');
}

export async function eliminarCanciones(lista) {
  const una = lista.length === 1;
  const ok = await confirmar({
    titulo: una ? '¿Eliminar esta canción?' : `¿Eliminar ${plural(lista.length, 'canción', 'canciones')}?`,
    texto: una
      ? 'Se borra del celular. Si la quieres otra vez tendrás que volver a agregarla.'
      : 'Se borran del celular. Si las quieres otra vez tendrás que volver a agregarlas.',
    boton: 'Eliminar',
    peligro: true,
  });
  if (!ok) return;
  rep.quitarCanciones(lista);
  await bib.eliminar(lista);
  lista.forEach(olvidarCaratula);
  aviso(una ? 'Canción eliminada' : `${plural(lista.length, 'canción eliminada', 'canciones eliminadas')}`);
}

export function elegirLista(lista) {
  const mensaje = (n, l) => {
    if (!n) return lista.length === 1 ? `Ya estaba en «${l.nombre}»` : `Ya estaban en «${l.nombre}»`;
    return lista.length === 1 ? `Agregada a «${l.nombre}»` : `${plural(n, 'canción agregada', 'canciones agregadas')} a «${l.nombre}»`;
  };
  const cont = h(
    'div',
    { class: 'menu' },
    h(
      'button',
      {
        class: 'menu-opcion',
        onclick: async () => {
          await cerrarCapa();
          const l = await crearLista();
          if (l) aviso(mensaje(await bib.agregarALista(l.id, lista), l));
        },
      },
      h('span', { class: 'menu-arte nueva' }, icono('agregar')),
      h('span', {}, 'Nueva lista'),
    ),
    bib.todasLasListas().map((l) =>
      h(
        'button',
        {
          class: 'menu-opcion',
          onclick: async () => {
            await cerrarCapa();
            aviso(mensaje(await bib.agregarALista(l.id, lista), l));
          },
        },
        arteLista(l, 'menu-arte'),
        h('span', {}, l.nombre),
        h('small', {}, plural(l.canciones.length, 'canción', 'canciones')),
      ),
    ),
  );
  hoja(cont, { titulo: 'Agregar a una lista' });
}

export async function crearLista() {
  const datos = await formulario({
    titulo: 'Nueva lista',
    campos: [{ nombre: 'nombre', etiqueta: 'Nombre de la lista', ayuda: 'Por ejemplo: Para el trabajo', requerido: true }],
    boton: 'Crear',
  });
  if (!datos) return null;
  return bib.crearLista(datos.nombre);
}

// ---------- Cabeceras, tarjetas y secciones ----------

const ESPECIALES = {
  favoritas: { icono: 'corazonLleno', clase: 'arte-favoritas' },
  recientes: { icono: 'recientes', clase: 'arte-recientes' },
  mas: { icono: 'estrella', clase: 'arte-mas' },
};

export function arteLista(l, clase = '') {
  if (typeof l === 'string') {
    const e = ESPECIALES[l];
    return h('div', { class: `arte-lista ${e.clase} ${clase}`, 'aria-hidden': 'true' }, icono(e.icono));
  }
  const primera = bib.muestraDe(bib.cancionesDeLista(l.id));
  if (primera?.tieneCaratula) return portada(primera, { tamano: 'grande', clase });
  return h('div', { class: `arte-lista ${clase}`, 'aria-hidden': 'true' }, icono('lista'));
}

export function arteCarpeta(clase = '') {
  return h('div', { class: `arte-lista arte-carpeta ${clase}`, 'aria-hidden': 'true' }, icono('carpeta'));
}

export function botonVolver(porDefecto) {
  return h('button', { class: 'boton-icono boton-volver', 'aria-label': 'Volver', onclick: () => volver(porDefecto) }, icono('atras'));
}

// Mezclar: se ve prendido si el aleatorio está prendido (igual que en el mini reproductor).
// Prendido y sonando de aquí mismo, tocarlo lo apaga; si no, pone a sonar esto mezclado.
export function botonMezclar(canciones, origen, etiqueta = 'Reproducir en orden aleatorio') {
  const lista = ids(canciones);
  const b = h(
    'button',
    {
      class: 'boton-icono boton-icono-grande boton-mezclar',
      'aria-label': etiqueta,
      disabled: !lista.length,
      onclick: () => {
        const e = rep.estado();
        if (e.aleatorio && e.origen === origen) {
          rep.alternarAleatorio();
          aviso('En orden', { duracion: 1600 });
        } else rep.reproducirLista(lista, 0, { mezclar: true, origen });
      },
    },
    icono('aleatorio'),
  );
  pintarUno(b);
  return b;
}

function pintarUno(b) {
  const prendido = rep.estado().aleatorio;
  b.classList.toggle('activo', prendido);
  b.setAttribute('aria-pressed', String(prendido));
}

export function pintarMezclar() {
  document.querySelectorAll('.boton-mezclar').forEach(pintarUno);
}

export function cabeceraColeccion({ tipo, titulo, sub, arte, canciones, origen, opciones }) {
  const lista = ids(canciones);
  const hayCanciones = lista.length > 0;
  return h(
    'header',
    { class: 'coleccion' },
    h('div', { class: 'coleccion-arte' }, arte),
    h('div', { class: 'coleccion-info' }, h('span', { class: 'coleccion-tipo' }, tipo), h('h1', {}, titulo), sub && h('p', { class: 'coleccion-sub' }, sub)),
    h(
      'div',
      { class: 'coleccion-acciones' },
      opciones && h('button', { class: 'boton-icono', 'aria-label': 'Más opciones', onclick: () => menu({ titulo, opciones: opciones() }) }, icono('mas')),
      h('span', { class: 'espaciador' }),
      botonMezclar(canciones, origen),
      h(
        'button',
        {
          class: 'boton-play',
          'aria-label': `Reproducir ${titulo}`,
          disabled: !hayCanciones,
          onclick: () => rep.reproducirLista(lista, 0, { origen }),
        },
        icono('play'),
      ),
    ),
  );
}

export function tarjeta({ arte, titulo, sub, href, alTocar, redonda = false }) {
  return h(
    href ? 'a' : 'button',
    { class: `tarjeta${redonda ? ' tarjeta-redonda' : ''}`, href, onclick: alTocar },
    arte,
    h('span', { class: 'tarjeta-titulo' }, titulo),
    sub && h('span', { class: 'tarjeta-sub' }, sub),
  );
}

export function carrusel(elementos) {
  return h('div', { class: 'carrusel' }, elementos);
}

export function seccion(titulo, contenido, enlace) {
  return h(
    'section',
    { class: 'seccion' },
    h('div', { class: 'seccion-cabecera' }, h('h2', {}, titulo), enlace && h('a', { class: 'seccion-enlace', href: enlace.href }, enlace.texto)),
    contenido,
  );
}

export function vacio({ icono: nombre = 'nota', titulo, texto, acciones = [] }) {
  return h(
    'div',
    { class: 'vacio' },
    h('div', { class: 'vacio-icono' }, icono(nombre)),
    h('h2', {}, titulo),
    texto && h('p', {}, texto),
    acciones.length ? h('div', { class: 'vacio-acciones' }, acciones) : null,
  );
}

export const cargando = (texto = 'Cargando…') => h('div', { class: 'cargando', role: 'status' }, h('span', { class: 'girando' }), h('span', {}, texto));

// ---------- Agregar canciones del celular ----------

export function elegirArchivos() {
  document.getElementById('selector').click();
}

// Elegir una carpeta entera (la de Snaptube, la de Música…). Chrome para Android lo permite
// desde la versión 143; en las anteriores solo dejaba escoger archivos sueltos o se cerraba.
export function puedeElegirCarpeta() {
  if (!('webkitdirectory' in HTMLInputElement.prototype)) return false;
  const m = navigator.userAgent.match(/Android.*Chrome\/(\d+)/);
  return !m || Number(m[1]) >= 143;
}

export function elegirCarpeta() {
  document.getElementById('selector-carpeta').click();
}

export function mostrarResumen(res) {
  if (!res) return;
  const partes = [];
  if (res.ok) partes.push(plural(res.ok, 'canción nueva', 'canciones nuevas'));
  if (res.repetidas) partes.push(res.repetidas === 1 ? '1 ya la tenías' : `${res.repetidas} ya las tenías`);
  if (res.conCarpeta) partes.push(`${res.conCarpeta} ${res.conCarpeta === 1 ? 'quedó' : 'quedaron'} en Carpetas`);
  if (res.incompatibles.length) partes.push(`${res.incompatibles.length} no se pueden reproducir`);
  if (res.noAudio) partes.push(res.noAudio === 1 ? '1 no era audio' : `${res.noAudio} no eran audio`);
  if (res.sinEspacio) {
    aviso('No queda espacio en el celular. Borra algunas canciones o fotos y vuelve a intentar.', { tipo: 'error', duracion: 8000 });
  }
  aviso(partes.length ? `Listo: ${partes.join(' · ')}` : 'No se agregó ninguna canción', { tipo: res.ok ? 'exito' : '', duracion: 5000 });
  if (res.ok) sis.protegerAlmacenamiento();
}

export async function importarConAviso(archivos, { carpeta = false } = {}) {
  if (carpeta) {
    // Una carpeta trae de todo (carátulas, textos…): se toman solo las canciones, sin avisar del resto.
    archivos = archivos.filter((a) => esAudio(a) && !a.name.startsWith('.'));
    if (!archivos.length) return aviso('En esa carpeta no encontré canciones. Prueba con otra.', { duracion: 6000 });
  }
  if (!archivos.length) return;
  const a = aviso(`Agregando ${plural(archivos.length, 'canción', 'canciones')}…`, { duracion: 0 });
  const res = await importarArchivos(archivos, (i, n) => a.actualizar(`Agregando ${i} de ${n}…`));
  a.quitar();
  mostrarResumen(res);
}
