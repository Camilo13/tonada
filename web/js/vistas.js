// Las pantallas de la app. Cada una devuelve { el, titulo } y, si hace falta,
// refrescar() para actualizarse sola y alSalir() para limpiar al irse.

import { h, agregarHijos, formatoTiempo, formatoTamano, plural, retrasar } from './util.js';
import { icono } from './iconos.js';
import * as db from './db.js';
import * as bib from './biblioteca.js';
import * as rep from './reproductor.js';
import * as desc from './descargas.js';
import * as ia from './archive.js';
import * as sis from './sistema.js';
import { aviso, confirmar, formulario, hoja, portada, refrescarVista, volver } from './ui.js';
import {
  arteCarpeta,
  botonMezclar,
  arteLista,
  botonVolver,
  cabeceraColeccion,
  cargando,
  carrusel,
  crearLista,
  elegirArchivos,
  elegirCarpeta,
  puedeElegirCarpeta,
  elegirLista,
  eliminarCanciones,
  filaEnlace,
  ids,
  listaCanciones,
  listaConLetras,
  resumen,
  seccion,
  tarjeta,
  vacio,
} from './componentes.js';

// replaceChildren(...lista) escribe «null» si algún elemento falta; así se saltan.
const poner = (el, hijos) => agregarHijos((el.replaceChildren(), el), hijos);

const franjaSinRed = () => h('div', { class: 'franja-red', role: 'status' }, icono('sinRed'), h('span', {}, 'Sin internet. Tu música sigue sonando igual.'));

function saludo() {
  const hora = new Date().getHours();
  if (hora >= 5 && hora < 12) return 'Buenos días';
  if (hora >= 12 && hora < 19) return 'Buenas tardes';
  return 'Buenas noches';
}

// El logo con el nombre «Tonada» (el nombre es un dibujo: ver .letras en app.css).
const marca = (clase) =>
  h(
    'div',
    { class: `marca ${clase}` },
    h('img', { src: '../icons/logo.webp', alt: '', width: '36', height: '36' }),
    h('span', { class: 'letras', role: 'img', 'aria-label': 'Tonada' }),
  );

const enlaceArtista = (nombre) => '#/artista/' + encodeURIComponent(nombre);
const enlaceAlbum = (nombre) => '#/album/' + encodeURIComponent(nombre);

// ---------- Inicio ----------

export function inicio() {
  const todas = bib.todas();
  const el = h(
    'div',
    { class: 'vista' },
    h(
      'header',
      { class: 'cabecera cabecera-inicio' },
      h('div', { class: 'cabecera-titulo' }, marca('marca-inicio'), h('h1', {}, saludo())),
      h(
        'div',
        { class: 'cabecera-acciones' },
        sis.puedeInstalar() && h('button', { class: 'boton boton-chico', onclick: () => sis.instalar() }, icono('instalar'), 'Instalar'),
        h('a', { class: 'boton-icono', href: '#/ajustes', 'aria-label': 'Ajustes' }, icono('ajustes')),
      ),
    ),
    franjaSinRed(),
  );

  if (!todas.length) {
    el.append(bienvenida());
    return { el, titulo: 'Inicio' };
  }

  const recientes = bib.recientes(50);
  const mas = bib.masEscuchadas(50);
  const accesos = [
    { href: '#/lista/favoritas', arte: arteLista('favoritas'), titulo: 'Me gusta' },
    recientes.length && { href: '#/lista/recientes', arte: arteLista('recientes'), titulo: 'Escuchadas hace poco' },
    mas.length && { href: '#/lista/mas', arte: arteLista('mas'), titulo: 'Las que más escuchas' },
    ...bib.todasLasListas().map((l) => ({ href: '#/lista/' + l.id, arte: arteLista(l), titulo: l.nombre })),
  ]
    .filter(Boolean)
    .slice(0, 6);
  el.append(h('nav', { class: 'accesos', 'aria-label': 'Accesos rápidos' }, accesos.map((a) => h('a', { class: 'acceso', href: a.href }, a.arte, h('span', { class: 'acceso-texto' }, a.titulo)))));

  const nuevas = bib.recienAgregadas(12);
  el.append(
    seccion(
      'Agregadas hace poco',
      carrusel(
        nuevas.map((c, i) =>
          tarjeta({
            arte: portada(c, { tamano: 'grande' }),
            titulo: c.titulo,
            sub: c.artista,
            alTocar: () => rep.reproducirLista(ids(nuevas), i, { origen: 'Agregadas hace poco' }),
          }),
        ),
      ),
      { href: '#/biblioteca/recientes', texto: 'Ver todas' },
    ),
  );

  const artistas = bib
    .artistas()
    .sort((a, b) => b.canciones.length - a.canciones.length)
    .slice(0, 12);
  if (artistas.length > 1) {
    el.append(
      seccion(
        'Tus artistas',
        carrusel(
          artistas.map((a) =>
            tarjeta({
              arte: portada(a.muestra, { tamano: 'grande', redonda: true }),
              titulo: a.nombre,
              sub: plural(a.canciones.length, 'canción', 'canciones'),
              href: enlaceArtista(a.nombre),
              redonda: true,
            }),
          ),
        ),
        { href: '#/biblioteca/artistas', texto: 'Ver todos' },
      ),
    );
  }

  if (recientes.length > 3) {
    const pocas = recientes.slice(0, 12);
    el.append(
      seccion(
        'Volver a escuchar',
        carrusel(
          pocas.map((c, i) =>
            tarjeta({
              arte: portada(c, { tamano: 'grande' }),
              titulo: c.titulo,
              sub: c.artista,
              alTocar: () => rep.reproducirLista(ids(pocas), i, { origen: 'Escuchadas hace poco' }),
            }),
          ),
        ),
      ),
    );
  }

  const peso = todas.reduce((s, c) => s + (c.tamano || 0), 0);
  el.append(h('p', { class: 'pie' }, `${plural(todas.length, 'canción guardada', 'canciones guardadas')} en el celular · ${formatoTamano(peso)}`));
  return { el, titulo: 'Inicio' };
}

function bienvenida() {
  return h(
    'section',
    { class: 'bienvenida' },
    h('img', { class: 'bienvenida-logo', src: '../icons/logo.webp', alt: '', width: '148', height: '148' }),
    h('h2', {}, 'Tu música, siempre contigo'),
    h('p', {}, 'Tonada guarda las canciones dentro del celular. Suenan sin internet, sin cuentas y sin publicidad.'),
    h(
      'div',
      { class: 'vacio-acciones' },
      h('button', { class: 'boton boton-grande', onclick: elegirArchivos }, icono('celular'), 'Agregar canciones del celular'),
      h('a', { class: 'boton boton-sec boton-grande', href: '#/descargar' }, icono('descargar'), 'Descargar música libre'),
    ),
    h(
      'ol',
      { class: 'pasos' },
      h('li', {}, h('strong', {}, 'Agrega tus canciones'), ' — las que ya tienes en el celular, o descárgalas cuando tengas señal.'),
      h('li', {}, h('strong', {}, 'Instala la app'), ' — desde el menú de Chrome, para abrirla como cualquier otra.'),
      h('li', {}, h('strong', {}, 'Escucha donde sea'), ' — en el campo, sin internet, con el celular bloqueado.'),
    ),
  );
}

// ---------- Buscar ----------

let ultimaBusqueda = '';

export function buscar() {
  const entrada = h('input', {
    type: 'search',
    class: 'entrada',
    placeholder: '¿Qué quieres escuchar?',
    'aria-label': 'Buscar en tu música',
    autocomplete: 'off',
    enterkeyhint: 'search',
    value: ultimaBusqueda,
  });
  const resultados = h('div', { class: 'resultados' });
  const pintar = () => {
    ultimaBusqueda = entrada.value;
    poner(resultados, contenidoBusqueda(entrada.value.trim()));
  };
  entrada.addEventListener('input', retrasar(pintar, 150));
  entrada.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') entrada.blur();
  });
  pintar();
  if (matchMedia('(pointer: fine)').matches) setTimeout(() => entrada.focus(), 50);

  const el = h(
    'div',
    { class: 'vista' },
    h('header', { class: 'cabecera' }, h('h1', {}, 'Buscar')),
    h('form', { class: 'buscador', role: 'search', onsubmit: (e) => e.preventDefault() }, icono('buscar'), entrada),
    resultados,
  );
  return { el, titulo: 'Buscar', refrescar: pintar };
}

function contenidoBusqueda(q) {
  if (!bib.todas().length) {
    return [
      vacio({
        icono: 'buscar',
        titulo: 'Todavía no hay canciones',
        texto: 'Cuando agregues música, aquí podrás buscarla por nombre, artista o álbum.',
        acciones: [h('button', { class: 'boton', onclick: elegirArchivos }, icono('agregar'), 'Agregar canciones')],
      }),
    ];
  }
  if (!q) {
    const artistas = bib
      .artistas()
      .sort((a, b) => b.canciones.length - a.canciones.length)
      .slice(0, 30);
    return [
      seccion('Tus artistas', h('div', { class: 'chips chips-envolver' }, artistas.map((a) => h('a', { class: 'chip', href: enlaceArtista(a.nombre) }, a.nombre)))),
    ];
  }
  const r = bib.buscar(q);
  const partes = [];
  if (r.artistas.length) {
    partes.push(
      seccion(
        'Artistas',
        h(
          'div',
          { class: 'lista-canciones' },
          r.artistas.slice(0, 5).map((a) =>
            filaEnlace({ href: enlaceArtista(a.nombre), arte: portada(a.muestra, { redonda: true }), titulo: a.nombre, sub: plural(a.canciones.length, 'canción', 'canciones') }),
          ),
        ),
      ),
    );
  }
  if (r.canciones.length) partes.push(seccion('Canciones', listaCanciones(r.canciones.slice(0, 100), { origen: `Búsqueda «${q}»` })));
  if (r.albumes.length) {
    partes.push(
      seccion(
        'Álbumes',
        h(
          'div',
          { class: 'lista-canciones' },
          r.albumes.slice(0, 5).map((a) => filaEnlace({ href: enlaceAlbum(a.nombre), arte: portada(a.muestra), titulo: a.nombre, sub: a.artista })),
        ),
      ),
    );
  }
  if (r.listas.length) {
    partes.push(
      seccion(
        'Listas',
        h(
          'div',
          { class: 'lista-canciones' },
          r.listas.map((l) => filaEnlace({ href: '#/lista/' + l.id, arte: arteLista(l), titulo: l.nombre, sub: plural(l.canciones.length, 'canción', 'canciones') })),
        ),
      ),
    );
  }
  if (!partes.length) {
    partes.push(
      vacio({
        icono: 'buscar',
        titulo: `No tienes «${q}» guardada`,
        texto: 'Si la tienes en el celular, agrégala. Con internet también puedes buscar entre la música libre, aunque ahí casi nunca están los artistas famosos.',
        acciones: [
          h('button', { class: 'boton', onclick: elegirArchivos }, icono('celular'), 'Agregar del celular'),
          h('a', { class: 'boton boton-sec', href: '#/descargar?q=' + encodeURIComponent(q) }, icono('mundo'), 'Buscar en música libre'),
        ],
      }),
    );
  }
  return partes;
}

// ---------- Biblioteca ----------

const PESTANAS = [
  ['recientes', 'Recientes'],
  ['canciones', 'Canciones'],
  ['artistas', 'Artistas'],
  ['albumes', 'Álbumes'],
  ['listas', 'Listas'],
  ['carpetas', 'Carpetas'],
];

// Contador a la izquierda; mezclar y reproducir todas a la derecha.
function barraTodas(canciones, origen) {
  return h(
    'div',
    { class: 'barra-acciones' },
    h('p', { class: 'contador' }, resumen(canciones)),
    h('span', { class: 'espaciador' }),
    botonMezclar(canciones, origen, 'Reproducir todas en orden aleatorio'),
    h('button', { class: 'boton-play', 'aria-label': 'Reproducir todas', onclick: () => rep.reproducirLista(ids(canciones), 0, { origen }) }, icono('play')),
  );
}

function pestanaCarpetas() {
  const carpetas = bib.carpetas();
  const sinCarpeta = bib.todas().filter((c) => !c.carpeta).length;
  const partes = [];
  if (sinCarpeta) {
    partes.push(
      h(
        'div',
        { class: 'sin-libre' },
        h('p', {}, carpetas.length ? `${plural(sinCarpeta, 'canción no dice', 'canciones no dicen')} de qué carpeta ${sinCarpeta === 1 ? 'viene' : 'vienen'}.` : 'Tus canciones todavía no dicen de qué carpeta vienen.'),
        h('p', {}, 'Toca «Agregar una carpeta» y elige la carpeta del celular donde están. Tonada solo anota de dónde es cada una: no las repite ni ocupa más espacio.'),
        puedeElegirCarpeta() && h('div', { class: 'vacio-acciones' }, h('button', { class: 'boton', onclick: elegirCarpeta }, icono('carpeta'), 'Agregar una carpeta')),
      ),
    );
  }
  if (carpetas.length) {
    partes.push(
      h(
        'div',
        { class: 'lista-canciones' },
        carpetas.map((c) =>
          filaEnlace({
            href: '#/carpeta/' + encodeURIComponent(c.ruta),
            arte: arteCarpeta(),
            titulo: c.nombre,
            sub: c.padre ? `${plural(c.canciones.length, 'canción', 'canciones')} · en ${c.padre}` : plural(c.canciones.length, 'canción', 'canciones'),
          }),
        ),
      ),
    );
  }
  return partes;
}

export function biblioteca(pestana) {
  if (pestana) sis.guardarPreferencia('pestana', pestana);
  else pestana = sis.preferencia('pestana', 'recientes');
  if (!PESTANAS.some(([clave]) => clave === pestana)) pestana = 'recientes';
  const el = h(
    'div',
    { class: 'vista' },
    h(
      'header',
      { class: 'cabecera' },
      h('h1', {}, 'Tu biblioteca'),
      h('div', { class: 'cabecera-acciones' }, h('button', { class: 'boton-icono', 'aria-label': 'Agregar canciones del celular', onclick: elegirArchivos }, icono('agregar'))),
    ),
    h(
      'nav',
      { class: 'chips chips-secciones chips-envolver', 'aria-label': 'Secciones de la biblioteca' },
      PESTANAS.map(([clave, texto]) => h('a', { class: `chip${clave === pestana ? ' activo' : ''}`, href: '#/biblioteca/' + clave, 'aria-current': clave === pestana ? 'page' : null }, texto)),
    ),
  );
  const todas = bib.todas();
  if (!todas.length && pestana !== 'listas') {
    el.append(
      vacio({
        icono: 'biblioteca',
        titulo: 'Todavía no hay canciones',
        texto: 'Agrega las que tienes en el celular o descarga música libre cuando tengas señal.',
        acciones: [
          h('button', { class: 'boton', onclick: elegirArchivos }, icono('celular'), 'Agregar del celular'),
          h('a', { class: 'boton boton-sec', href: '#/descargar' }, icono('descargar'), 'Descargar música'),
        ],
      }),
    );
    return { el, titulo: 'Biblioteca' };
  }

  if (pestana === 'recientes') {
    const ordenadas = bib.ordenar(todas, 'recientes');
    el.append(barraTodas(ordenadas, 'Agregadas hace poco'), listaCanciones(ordenadas, { origen: 'Agregadas hace poco' }));
  } else if (pestana === 'canciones') {
    const ordenadas = bib.ordenar(todas, 'titulo');
    el.append(barraTodas(ordenadas, 'Tus canciones'), listaConLetras(ordenadas, { origen: 'Tus canciones' }));
  } else if (pestana === 'carpetas') {
    el.append(...pestanaCarpetas());
  } else if (pestana === 'artistas') {
    el.append(
      h(
        'div',
        { class: 'lista-canciones' },
        bib.artistas().map((a) => filaEnlace({ href: enlaceArtista(a.nombre), arte: portada(a.muestra, { redonda: true }), titulo: a.nombre, sub: plural(a.canciones.length, 'canción', 'canciones') })),
      ),
    );
  } else if (pestana === 'albumes') {
    const albumes = bib.albumes();
    el.append(
      albumes.length
        ? h(
            'div',
            { class: 'rejilla' },
            albumes.map((a) => tarjeta({ arte: portada(a.muestra, { tamano: 'grande' }), titulo: a.nombre, sub: a.artista, href: enlaceAlbum(a.nombre) })),
          )
        : vacio({ icono: 'disco', titulo: 'Sin álbumes', texto: 'Las canciones que traen el nombre del álbum aparecen aquí.' }),
    );
  } else {
    el.append(
      h(
        'div',
        { class: 'lista-canciones' },
        h(
          'button',
          {
            class: 'fila fila-enlace',
            onclick: async () => {
              const l = await crearLista();
              if (l) location.hash = '#/lista/' + l.id;
            },
          },
          h('div', { class: 'arte-lista nueva' }, icono('agregar')),
          h('span', { class: 'fila-texto' }, h('span', { class: 'fila-titulo' }, 'Crear una lista')),
        ),
        filaEnlace({ href: '#/lista/favoritas', arte: arteLista('favoritas'), titulo: 'Me gusta', sub: plural(bib.favoritas().length, 'canción', 'canciones') }),
        bib.todasLasListas().map((l) => filaEnlace({ href: '#/lista/' + l.id, arte: arteLista(l), titulo: l.nombre, sub: plural(l.canciones.length, 'canción', 'canciones') })),
      ),
    );
  }
  return { el, titulo: 'Biblioteca' };
}

// ---------- Artista, álbum y lista ----------

function noEncontrado(texto) {
  return {
    el: h('div', { class: 'vista' }, h('div', { class: 'barra-superior' }, botonVolver('#/biblioteca')), vacio({ icono: 'buscar', titulo: texto, texto: 'Puede que se haya borrado.' })),
    titulo: 'No encontrado',
  };
}

function degradado(semilla) {
  const el = h('div', { class: 'degradado', 'aria-hidden': 'true' });
  el.style.setProperty('--tono', String([...String(semilla)].reduce((x, ch) => (x * 31 + ch.codePointAt(0)) >>> 0, 7) % 360));
  return el;
}

function opcionesGrupo(canciones) {
  return () => [
    { icono: 'cola', texto: 'Añadir todas a la cola', accion: () => (rep.agregarACola(ids(canciones)), aviso('Añadidas a la cola')) },
    { icono: 'listaMas', texto: 'Agregar todas a una lista', accion: () => elegirLista(ids(canciones)) },
    { icono: 'basura', texto: 'Eliminar todas del celular', peligro: true, accion: () => eliminarCanciones(ids(canciones)) },
  ];
}

export function artista(nombre) {
  const canciones = bib.deArtista(nombre);
  if (!canciones.length) return noEncontrado('No hay canciones de este artista');
  const muestra = bib.muestraDe(canciones);
  const el = h(
    'div',
    { class: 'vista vista-coleccion' },
    degradado(nombre),
    h('div', { class: 'barra-superior' }, botonVolver('#/biblioteca/artistas')),
    cabeceraColeccion({
      tipo: 'Artista',
      titulo: nombre,
      sub: resumen(canciones),
      arte: portada(muestra, { tamano: 'grande', redonda: true, inmediata: true }),
      canciones,
      origen: nombre,
      opciones: opcionesGrupo(canciones),
    }),
  );
  const albumes = bib.albumes().filter((a) => a.canciones.some((c) => c.artista === nombre));
  if (albumes.length > 1) {
    el.append(seccion('Álbumes', carrusel(albumes.map((a) => tarjeta({ arte: portada(a.muestra, { tamano: 'grande' }), titulo: a.nombre, sub: plural(a.canciones.length, 'canción', 'canciones'), href: enlaceAlbum(a.nombre) })))));
  }
  el.append(seccion('Canciones', listaCanciones(canciones, { origen: nombre })));
  return { el, titulo: nombre };
}

export function carpeta(ruta) {
  const canciones = bib.deCarpeta(ruta);
  if (!canciones.length) return noEncontrado('Esta carpeta ya no tiene canciones');
  const partes = ruta.split('/');
  const nombre = partes.at(-1);
  const el = h(
    'div',
    { class: 'vista vista-coleccion' },
    degradado(ruta),
    h('div', { class: 'barra-superior' }, botonVolver('#/biblioteca/carpetas')),
    cabeceraColeccion({
      tipo: 'Carpeta',
      titulo: nombre,
      sub: partes.length > 1 ? `En ${partes.slice(0, -1).join(' / ')} · ${resumen(canciones)}` : resumen(canciones),
      arte: arteCarpeta(),
      canciones,
      origen: nombre,
      opciones: opcionesGrupo(canciones),
    }),
    listaCanciones(canciones, { origen: nombre }),
  );
  return { el, titulo: nombre };
}

export function album(nombre) {
  const canciones = bib.deAlbum(nombre);
  if (!canciones.length) return noEncontrado('Este álbum ya no está');
  const artistas = new Set(canciones.map((c) => c.artista));
  const quien = artistas.size === 1 ? canciones[0].artista : 'Varios artistas';
  const el = h(
    'div',
    { class: 'vista vista-coleccion' },
    degradado(nombre),
    h('div', { class: 'barra-superior' }, botonVolver('#/biblioteca/albumes')),
    cabeceraColeccion({
      tipo: 'Álbum',
      titulo: nombre,
      sub: `${quien} · ${resumen(canciones)}`,
      arte: portada(bib.muestraDe(canciones), { tamano: 'grande', inmediata: true }),
      canciones,
      origen: nombre,
      opciones: opcionesGrupo(canciones),
    }),
    listaCanciones(canciones, { origen: nombre, numerada: true }),
  );
  return { el, titulo: nombre };
}

const VIRTUALES = {
  favoritas: { titulo: 'Me gusta', canciones: () => bib.favoritas(), vacio: 'Toca el corazón de una canción para guardarla aquí.' },
  recientes: { titulo: 'Escuchadas hace poco', canciones: () => bib.recientes(100), vacio: 'Aquí aparecen las últimas canciones que escuchaste.' },
  mas: { titulo: 'Las que más escuchas', canciones: () => bib.masEscuchadas(100), vacio: 'Aquí aparecen tus canciones más escuchadas.' },
};

export function lista(id) {
  const virtual = VIRTUALES[id];
  const l = virtual ? null : bib.lista(id);
  if (!virtual && !l) return noEncontrado('Esta lista ya no existe');
  const canciones = virtual ? virtual.canciones() : bib.cancionesDeLista(id);
  const titulo = virtual ? virtual.titulo : l.nombre;

  const opciones = l
    ? () => [
        { icono: 'agregar', texto: 'Agregar canciones', accion: () => agregarCanciones(l) },
        {
          icono: 'editar',
          texto: 'Cambiar el nombre',
          accion: async () => {
            const d = await formulario({ titulo: 'Cambiar el nombre', campos: [{ nombre: 'nombre', etiqueta: 'Nombre de la lista', valor: l.nombre, requerido: true }] });
            if (d) bib.renombrarLista(l.id, d.nombre);
          },
        },
        {
          icono: 'basura',
          texto: 'Eliminar la lista',
          peligro: true,
          accion: async () => {
            const ok = await confirmar({ titulo: `¿Eliminar «${l.nombre}»?`, texto: 'Solo se borra la lista. Las canciones siguen en el celular.', boton: 'Eliminar', peligro: true });
            if (!ok) return;
            await bib.eliminarLista(l.id);
            aviso('Lista eliminada');
            volver('#/biblioteca/listas');
          },
        },
      ]
    : canciones.length
      ? () => [{ icono: 'listaMas', texto: 'Agregar todas a una lista', accion: () => elegirLista(ids(canciones)) }]
      : null;

  const el = h(
    'div',
    { class: 'vista vista-coleccion' },
    degradado(titulo),
    h('div', { class: 'barra-superior' }, botonVolver('#/biblioteca/listas')),
    cabeceraColeccion({
      tipo: 'Lista',
      titulo,
      sub: canciones.length ? resumen(canciones) : 'Vacía',
      arte: virtual ? arteLista(id) : arteLista(l),
      canciones,
      origen: titulo,
      opciones,
    }),
  );
  if (l) el.append(h('button', { class: 'boton boton-sec boton-chico boton-agregar', onclick: () => agregarCanciones(l) }, icono('agregar'), 'Agregar canciones'));
  if (canciones.length) el.append(listaCanciones(canciones, { origen: titulo, contexto: l ? { lista: l.id } : {} }));
  else el.append(vacio({ icono: virtual ? 'corazon' : 'lista', titulo: 'Todavía está vacía', texto: virtual ? virtual.vacio : 'Agrega canciones con el botón de arriba o desde el menú de cualquier canción.' }));
  return { el, titulo };
}

function agregarCanciones(l) {
  const entrada = h('input', { type: 'search', class: 'entrada', placeholder: 'Buscar en tu música', 'aria-label': 'Buscar canciones para agregar', autocomplete: 'off' });
  const resultados = h('div', { class: 'lista-agregar' });
  const pintar = () => {
    const q = entrada.value.trim();
    const canciones = (q ? bib.buscar(q).canciones : bib.ordenar(bib.todas(), 'titulo')).slice(0, 300);
    if (!canciones.length) {
      resultados.replaceChildren(h('p', { class: 'nota' }, q ? 'No hay canciones con ese nombre.' : 'Todavía no hay canciones en el celular.'));
      return;
    }
    resultados.replaceChildren(
      ...canciones.map((c) => {
        const boton = h('button', { class: 'boton-icono' });
        const pintarBoton = () => {
          const esta = bib.lista(l.id)?.canciones.includes(c.id);
          boton.replaceChildren(icono(esta ? 'checkCirculo' : 'agregar'));
          boton.classList.toggle('activo', Boolean(esta));
          boton.setAttribute('aria-label', esta ? `Quitar ${c.titulo} de la lista` : `Agregar ${c.titulo} a la lista`);
        };
        boton.addEventListener('click', async () => {
          if (bib.lista(l.id)?.canciones.includes(c.id)) await bib.quitarDeLista(l.id, c.id);
          else await bib.agregarALista(l.id, [c.id]);
          pintarBoton();
        });
        pintarBoton();
        return h('div', { class: 'fila' }, h('span', { class: 'fila-principal fila-estatica' }, portada(c), h('span', { class: 'fila-texto' }, h('span', { class: 'fila-titulo' }, c.titulo), h('span', { class: 'fila-sub' }, h('span', { class: 'recorte' }, c.artista)))), boton);
      }),
    );
  };
  entrada.addEventListener('input', retrasar(pintar, 150));
  pintar();
  hoja(h('div', { class: 'agregar-canciones' }, entrada, resultados), { titulo: `Agregar a «${l.nombre}»` });
}

// ---------- Agregar música (descargas) ----------

let cacheLibre = { consulta: '', items: [], total: 0, pagina: 0 };

export function descargar(consulta) {
  const parametros = new URLSearchParams(consulta || '');
  const q = parametros.get('q');
  const tareas = h('section', { class: 'tareas', 'aria-live': 'polite' });

  const el = h(
    'div',
    { class: 'vista' },
    h('header', { class: 'cabecera' }, h('h1', {}, 'Agregar música')),
    h(
      'p',
      { class: 'estado-red' },
      h('span', { class: 'con-red' }, icono('wifi'), 'Tienes internet: puedes descargar'),
      h('span', { class: 'sin-red' }, icono('sinRed'), 'Sin internet: las descargas esperan la señal'),
    ),
    tareas,
    h(
      'section',
      { class: 'panel' },
      h('div', { class: 'panel-cabecera' }, h('div', { class: 'panel-icono' }, icono('celular')), h('h2', {}, 'Desde tu celular')),
      h('p', {}, 'Agrega canciones que ya tienes: las de WhatsApp, Bluetooth, Snaptube o la memoria. Se copian dentro de Tonada y funcionan sin internet.'),
      h(
        'div',
        { class: 'vacio-acciones' },
        h('button', { class: 'boton', onclick: elegirArchivos }, icono('agregar'), 'Elegir canciones'),
        puedeElegirCarpeta() && h('button', { class: 'boton boton-sec', onclick: elegirCarpeta }, icono('biblioteca'), 'Agregar una carpeta'),
      ),
      puedeElegirCarpeta() &&
        h('p', { class: 'nota' }, 'Con «Agregar una carpeta» eliges la carpeta donde guardas la música (por ejemplo la de Snaptube) y Tonada agrega todas las canciones que tenga. Las que ya tienes se saltan: vuelve a elegirla cuando bajes música nueva.'),
      sis.esInstalada() && h('p', { class: 'nota' }, 'Truco: en WhatsApp mantén presionado un audio, toca Compartir y elige Tonada.'),
    ),
    panelLibre(q),
    panelEnlace(),
    panelOpciones(),
  );

  let firma = '';
  const filas = new Map();
  const pintarTareas = () => {
    const lista = desc.lista();
    const nueva = lista.map((t) => t.id + t.estado).join('|');
    if (nueva === firma) {
      for (const t of lista) filas.get(t.id)?.actualizar(t);
      return;
    }
    firma = nueva;
    filas.clear();
    if (!lista.length) return tareas.replaceChildren();
    const terminadas = lista.some((t) => t.estado === 'lista');
    tareas.replaceChildren(
      h(
        'div',
        { class: 'seccion-cabecera' },
        h('h2', {}, 'Descargas'),
        terminadas && h('button', { class: 'seccion-enlace', onclick: () => desc.limpiarTerminadas() }, 'Limpiar terminadas'),
      ),
      ...lista.map((t) => {
        const fila = filaTarea(t);
        filas.set(t.id, fila);
        return fila.el;
      }),
    );
  };
  pintarTareas();
  const quitar = desc.alCambiar(pintarTareas);
  return { el, titulo: 'Agregar música', alSalir: quitar, refrescar: () => {} };
}

function textoTarea(t) {
  if (t.estado === 'esperando') return 'En espera';
  if (t.estado === 'descargando') {
    if (!t.total) return `Descargando… ${formatoTamano(t.recibidos)}`;
    return `${Math.floor((t.recibidos / t.total) * 100)} % · ${formatoTamano(t.recibidos)} de ${formatoTamano(t.total)}`;
  }
  if (t.estado === 'lista') return t.resultado === 'repetida' ? 'Ya la tenías guardada' : 'Lista para escuchar sin internet';
  return t.error || 'En pausa';
}

function filaTarea(t) {
  const estado = h('span', { class: 'tarea-estado' }, textoTarea(t));
  const lleno = h('div', { class: 'barra-lleno' });
  const conBarra = t.estado === 'descargando' || t.estado === 'pausada';
  const acciones = [];
  if (t.estado === 'error') acciones.push(h('button', { class: 'boton-icono', 'aria-label': 'Reintentar descarga', onclick: () => desc.reintentar(t.id) }, icono('reintentar')));
  if (t.estado === 'lista' && t.cancionId && bib.cancion(t.cancionId)) {
    acciones.push(h('button', { class: 'boton-icono', 'aria-label': `Escuchar ${t.titulo}`, onclick: () => rep.reproducirLista([t.cancionId], 0, { origen: 'Descargas' }) }, icono('play')));
  } else if (t.estado !== 'lista') {
    acciones.push(h('button', { class: 'boton-icono', 'aria-label': `Cancelar descarga de ${t.titulo || 'la canción'}`, onclick: () => desc.cancelar(t.id) }, icono('cerrar')));
  }
  const el = h(
    'div',
    { class: `tarea tarea-${t.estado}` },
    h('div', { class: 'tarea-icono' }, icono({ esperando: 'recientes', descargando: 'descargar', pausada: 'sinRed', error: 'info', lista: 'checkCirculo' }[t.estado] || 'descargar')),
    h(
      'div',
      { class: 'tarea-texto' },
      h('span', { class: 'tarea-titulo' }, t.titulo || 'Canción'),
      t.artista && h('span', { class: 'tarea-artista' }, t.artista),
      estado,
      conBarra && h('div', { class: 'barra' }, lleno),
    ),
    acciones,
  );
  const actualizar = (x) => {
    estado.textContent = textoTarea(x);
    if (x.total) lleno.style.width = `${Math.min(100, (x.recibidos / x.total) * 100)}%`;
  };
  actualizar(t);
  return { el, actualizar };
}

// Sin resultados: casi siempre es un artista famoso, cuya música no es libre. Se explica y se
// ofrece agregar la que la persona ya tenga en el celular.
function sinMusicaLibre(consulta) {
  return h(
    'div',
    { class: 'sin-libre' },
    h('p', {}, h('strong', {}, `«${consulta}» no está en la música libre.`)),
    h('p', {}, 'Aquí solo hay música que los mismos artistas regalan (Jamendo, Free Music Archive y sellos netlabel). Los artistas famosos casi nunca están, porque su música tiene dueño y no se puede bajar gratis.'),
    h('p', {}, 'Si ya tienes sus canciones en el celular, agrégalas aquí. O busca por género o instrumento: cumbia, salsa, guitarra…'),
    h(
      'div',
      { class: 'vacio-acciones' },
      h('button', { class: 'boton boton-chico', onclick: elegirArchivos }, icono('celular'), 'Agregar del celular'),
      puedeElegirCarpeta() && h('button', { class: 'boton boton-sec boton-chico', onclick: elegirCarpeta }, icono('biblioteca'), 'Agregar una carpeta'),
    ),
  );
}

function panelLibre(qInicial) {
  const entrada = h('input', { type: 'search', class: 'entrada', name: 'q', placeholder: 'Ej.: cumbia, guitarra, vallenato', 'aria-label': 'Buscar música libre', autocomplete: 'off', enterkeyhint: 'search', value: qInicial || cacheLibre.consulta });
  const resultados = h('div', { class: 'resultados-libre' });

  const pintarResultados = () => {
    const { items, total, consulta } = cacheLibre;
    if (!consulta) return resultados.replaceChildren();
    if (!items.length) return resultados.replaceChildren(sinMusicaLibre(consulta));
    resultados.replaceChildren(
      h('p', { class: 'contador' }, `${plural(total, 'resultado', 'resultados')} para «${consulta}»`),
      h(
        'div',
        { class: 'lista-canciones' },
        items.map((it) =>
          filaEnlace({
            href: '#/libre/' + encodeURIComponent(it.id),
            arte: imagenWeb(it.portada),
            titulo: it.titulo,
            sub: [it.artista, it.fuente || ia.nombreLicencia(it.licencia)].filter(Boolean).join(' · '),
          }),
        ),
      ),
      items.length < total && h('button', { class: 'boton boton-sec boton-chico', onclick: (e) => buscarLibre(cacheLibre.consulta, cacheLibre.pagina + 1, e.currentTarget) }, 'Ver más'),
    );
  };

  const buscarLibre = async (consulta, pagina = 1, boton = null) => {
    if (!consulta) return;
    if (!navigator.onLine) {
      aviso('Necesitas internet para buscar música nueva.', { tipo: 'error' });
      return;
    }
    if (pagina === 1) resultados.replaceChildren(cargando('Buscando…'));
    if (boton) {
      boton.disabled = true;
      boton.textContent = 'Cargando…';
    }
    try {
      const r = await ia.buscar(consulta, pagina);
      cacheLibre = pagina === 1 ? { consulta, items: r.items, total: r.total, pagina } : { ...cacheLibre, items: [...cacheLibre.items, ...r.items], pagina };
      pintarResultados();
    } catch (e) {
      console.error(e);
      resultados.replaceChildren(h('p', { class: 'nota nota-error' }, 'Internet Archive no respondió. Revisa la señal e intenta otra vez.'));
    }
  };

  const form = h(
    'form',
    {
      class: 'buscador',
      role: 'search',
      onsubmit: (e) => {
        e.preventDefault();
        entrada.blur();
        buscarLibre(entrada.value.trim());
      },
    },
    icono('buscar'),
    entrada,
  );

  if (qInicial && qInicial !== cacheLibre.consulta) setTimeout(() => buscarLibre(qInicial), 0);
  else pintarResultados();

  const panel = h(
    'section',
    { class: 'panel' },
    h('div', { class: 'panel-cabecera' }, h('div', { class: 'panel-icono' }, icono('mundo')), h('h2', {}, 'Música libre')),
    h('p', {}, 'Música que artistas y sellos independientes regalan con licencia libre (Jamendo, Free Music Archive y sellos netlabel, guardados en archive.org). Es legal descargarla.'),
    form,
    resultados,
  );
  // Si llega desde «Buscar», que se vean los resultados sin tener que bajar.
  if (qInicial) setTimeout(() => panel.scrollIntoView({ block: 'start' }), 120);
  return panel;
}

function imagenWeb(src, clase = 'portada') {
  const caja = h('div', { class: `${clase} portada-web`, 'aria-hidden': 'true' }, icono('nota', 'portada-icono'));
  caja.style.setProperty('--tono', '35');
  const img = h('img', { src, alt: '', loading: 'lazy', decoding: 'async', referrerpolicy: 'no-referrer' });
  img.addEventListener('load', () => caja.classList.add('con-imagen'), { once: true });
  img.addEventListener('error', () => img.remove(), { once: true });
  caja.append(img);
  return caja;
}

function panelEnlace() {
  const entrada = h('input', { type: 'url', class: 'entrada', name: 'url', placeholder: 'https://…/cancion.mp3', 'aria-label': 'Enlace directo a un archivo de audio', autocomplete: 'off', inputmode: 'url', enterkeyhint: 'go' });
  const form = h(
    'form',
    {
      class: 'fila-formulario',
      onsubmit: (e) => {
        e.preventDefault();
        let url;
        try {
          url = new URL(entrada.value.trim());
        } catch {
          aviso('Ese enlace no está bien escrito.', { tipo: 'error' });
          return;
        }
        if (url.protocol !== 'https:') {
          aviso('El enlace tiene que empezar por https://', { tipo: 'error' });
          return;
        }
        if (bib.existeFuente(url.href)) {
          aviso('Esa canción ya está guardada.');
          return;
        }
        desc.encolar({ url: url.href, titulo: decodeURIComponent(url.pathname.split('/').pop() || 'Canción').replace(/\.[a-z0-9]{2,5}$/i, ''), origen: 'enlace' });
        entrada.value = '';
        aviso('Descarga en camino');
      },
    },
    entrada,
    h('button', { class: 'boton', type: 'submit' }, 'Descargar'),
  );
  return h(
    'section',
    { class: 'panel' },
    h('div', { class: 'panel-cabecera' }, h('div', { class: 'panel-icono' }, icono('enlace')), h('h2', {}, 'Desde un enlace')),
    h('p', {}, 'Pega el enlace directo de un archivo de audio. Muchas páginas no lo permiten: en ese caso descárgalo con el navegador y agrégalo desde tu celular.'),
    form,
  );
}

function interruptor({ titulo, texto, clave, alCambiar }) {
  const casilla = h('input', { type: 'checkbox', role: 'switch', checked: sis.preferencia(clave) === '1' });
  casilla.addEventListener('change', () => {
    sis.guardarPreferencia(clave, casilla.checked ? '1' : '0');
    alCambiar?.(casilla.checked);
  });
  return h('label', { class: 'interruptor' }, h('span', { class: 'interruptor-texto' }, h('strong', {}, titulo), h('span', {}, texto)), casilla);
}

function panelOpciones() {
  return h(
    'section',
    { class: 'panel' },
    h('div', { class: 'panel-cabecera' }, h('div', { class: 'panel-icono' }, icono('ajustes')), h('h2', {}, 'Para descargar mejor')),
    interruptor({
      titulo: 'Ahorrar datos',
      texto: 'Baja la versión más liviana de la música libre: hasta 3 veces menos datos, con un sonido un poco menor.',
      clave: 'ahorro',
    }),
    interruptor({
      titulo: 'Pantalla encendida al descargar',
      texto: 'Si el celular se bloquea, la descarga puede detenerse. Así no se bloquea mientras haya descargas.',
      clave: 'pantalla',
      alCambiar: (si) => sis.pantallaEncendida(si && desc.pendientes() > 0),
    }),
  );
}

// ---------- Detalle de un álbum de música libre ----------

const muestra = new Audio();
let muestraBoton = null;

function pararMuestra() {
  muestra.pause();
  muestra.removeAttribute('src');
  if (muestraBoton) {
    muestraBoton.replaceChildren(icono('auriculares'));
    muestraBoton.classList.remove('activo');
    muestraBoton.setAttribute('aria-label', 'Escuchar sin descargar');
  }
  muestraBoton = null;
}

rep.alCambiar((tipo) => {
  if (tipo === 'estado' && rep.estado().reproduciendo) pararMuestra();
});
muestra.addEventListener('ended', pararMuestra);
muestra.addEventListener('error', () => {
  if (muestra.getAttribute('src')) {
    pararMuestra();
    aviso('No se pudo escuchar. Revisa la señal.', { tipo: 'error' });
  }
});

function escucharMuestra(url, boton) {
  if (muestraBoton === boton) return pararMuestra();
  pararMuestra();
  rep.pausar();
  muestraBoton = boton;
  boton.replaceChildren(icono('detener'));
  boton.classList.add('activo');
  boton.setAttribute('aria-label', 'Dejar de escuchar');
  muestra.src = url;
  muestra.play().catch(() => {});
}

export function libre(id) {
  const cuerpo = h('div', { class: 'vista-cuerpo' }, cargando());
  const el = h('div', { class: 'vista vista-coleccion' }, degradado(id), h('div', { class: 'barra-superior' }, botonVolver('#/descargar')), cuerpo);
  let vivo = true;
  let quitar = null;
  const ahorro = sis.preferencia('ahorro') === '1';

  ia.detalle(id, { ahorro })
    .then((d) => {
      if (!vivo) return;
      poner(cuerpo, detalleLibre(d));
      quitar = desc.alCambiar(() => actualizarBotones(cuerpo, d));
    })
    .catch((e) => {
      if (!vivo) return;
      console.error(e);
      const conRed = navigator.onLine;
      cuerpo.replaceChildren(
        vacio({
          icono: conRed ? 'mundo' : 'sinRed',
          titulo: conRed ? 'No se pudo abrir' : 'Necesitas internet',
          texto: conRed ? 'Internet Archive no respondió. Intenta otra vez en un momento.' : 'Conéctate para ver y descargar esta música.',
          acciones: [h('button', { class: 'boton', onclick: () => refrescarVista() }, icono('reintentar'), 'Reintentar')],
        }),
      );
    });

  return {
    el,
    titulo: 'Música libre',
    alSalir: () => {
      vivo = false;
      quitar?.();
      pararMuestra();
    },
    refrescar: () => {},
  };
}

function estadoPista(p) {
  const t = desc.tareaPorUrl(p.url);
  if (t?.estado === 'lista' || bib.existeFuente(p.url)) return { tipo: 'tengo', t };
  if (!t) return { tipo: 'nada' };
  return { tipo: t.estado, t };
}

function tareaDePista(p, d) {
  return {
    url: p.url,
    titulo: p.titulo,
    artista: p.artista,
    album: p.album,
    pista: p.pista,
    nombre: p.nombre.split('/').pop(),
    origen: 'archive',
    pagina: d.pagina,
    licencia: d.licencia,
    caratulaUrl: d.portadaParaGuardar || '',
    tamanoEsperado: p.tamano,
  };
}

function detalleLibre(d) {
  const total = d.pistas.reduce((s, p) => s + p.tamano, 0);
  const botonTodo = h('button', { class: 'boton' });
  const pintarTodo = () => {
    const tipos = d.pistas.map((p) => estadoPista(p).tipo);
    const faltan = d.pistas.filter((p, i) => tipos[i] === 'nada' || tipos[i] === 'error');
    const enCamino = tipos.filter((t) => t !== 'nada' && t !== 'error' && t !== 'tengo').length;
    const peso = faltan.reduce((s, p) => s + p.tamano, 0);
    botonTodo.disabled = !faltan.length;
    if (faltan.length) botonTodo.replaceChildren(icono('descargar'), `Descargar ${faltan.length === d.pistas.length ? 'todo' : 'las que faltan'} · ${formatoTamano(peso)}`);
    else if (enCamino) botonTodo.replaceChildren(icono('recientes'), enCamino === 1 ? 'Descargando…' : `Descargando ${enCamino} canciones…`);
    else botonTodo.replaceChildren(icono('checkCirculo'), 'Ya está todo en tu celular');
  };
  botonTodo.addEventListener('click', () => {
    const faltan = d.pistas.filter((p) => ['nada', 'error'].includes(estadoPista(p).tipo));
    for (const p of faltan) desc.encolar(tareaDePista(p, d));
    if (faltan.length) aviso(`${plural(faltan.length, 'canción', 'canciones')} en la cola de descargas`);
    sis.protegerAlmacenamiento();
  });
  botonTodo.dataset.todo = '1';
  botonTodo._pintar = pintarTodo;
  pintarTodo();

  const filas = d.pistas.map((p, i) => {
    const boton = h('button', { class: 'boton-icono boton-descarga', dataset: { url: p.url } });
    boton._pista = p;
    boton.addEventListener('click', () => {
      const e = estadoPista(p);
      if (e.tipo === 'nada') {
        desc.encolar(tareaDePista(p, d));
        sis.protegerAlmacenamiento();
      } else if (e.tipo === 'error') desc.reintentar(e.t.id);
      else if (e.tipo === 'tengo') {
        const c = bib.todas().find((x) => x.fuente === p.url) || (e.t?.cancionId && bib.cancion(e.t.cancionId));
        if (c) rep.reproducirLista([c.id], 0, { origen: d.titulo });
      } else if (e.t) desc.cancelar(e.t.id);
    });
    pintarBoton(boton);
    const escuchar = h('button', { class: 'boton-icono', 'aria-label': 'Escuchar sin descargar' }, icono('auriculares'));
    escuchar.addEventListener('click', () => {
      if (!navigator.onLine) return aviso('Necesitas internet para escuchar sin descargar.', { tipo: 'error' });
      escucharMuestra(p.url, escuchar);
    });
    const sub = [p.artista, p.duracion ? formatoTiempo(p.duracion) : '', formatoTamano(p.tamano)].filter(Boolean).join(' · ');
    return h(
      'div',
      { class: 'fila' },
      h('span', { class: 'fila-principal fila-estatica' }, h('span', { class: 'fila-numero' }, p.pista || i + 1), h('span', { class: 'fila-texto' }, h('span', { class: 'fila-titulo' }, p.titulo), h('span', { class: 'fila-sub' }, h('span', { class: 'recorte' }, sub)))),
      escuchar,
      boton,
    );
  });

  const descripcion = d.descripcion ? h('p', { class: 'descripcion' }, d.descripcion) : null;
  if (descripcion) descripcion.addEventListener('click', () => descripcion.classList.toggle('abierta'));

  return [
    h(
      'header',
      { class: 'coleccion' },
      h('div', { class: 'coleccion-arte' }, imagenWeb(d.portada)),
      h(
        'div',
        { class: 'coleccion-info' },
        h('span', { class: 'coleccion-tipo' }, 'Música libre'),
        h('h1', {}, d.titulo),
        h('p', { class: 'coleccion-sub' }, [d.artista, plural(d.pistas.length, 'canción', 'canciones'), formatoTamano(total)].filter(Boolean).join(' · ')),
      ),
    ),
    h(
      'div',
      { class: 'licencia-fila' },
      d.licencia ? h('a', { class: 'licencia', href: d.licencia, target: '_blank', rel: 'noopener' }, icono('escudo'), ia.nombreLicencia(d.licencia, d.fuente)) : h('span', { class: 'licencia' }, icono('escudo'), ia.nombreLicencia('', d.fuente)),
      d.fuente ? h('span', { class: 'licencia' }, icono('disco'), d.fuente) : null,
      h('a', { class: 'licencia', href: d.pagina, target: '_blank', rel: 'noopener' }, icono('mundo'), 'Ver en archive.org'),
    ),
    descripcion,
    d.pistas.length ? botonTodo : null,
    d.pistas.some((p) => p.pesado) ? h('p', { class: 'nota' }, 'Algunas canciones solo vienen en calidad alta y pesan bastante.') : null,
    d.pistas.length ? h('div', { class: 'lista-canciones' }, filas) : vacio({ icono: 'nota', titulo: 'Aquí no hay canciones', texto: 'Este elemento no trae archivos de audio que se puedan descargar.' }),
  ];
}

function pintarBoton(boton) {
  const e = estadoPista(boton._pista);
  const clave = e.tipo + (e.t?.estado === 'descargando' && e.t.total ? Math.floor((e.t.recibidos / e.t.total) * 100) : '');
  if (boton.dataset.clave === clave) return;
  boton.dataset.clave = clave;
  boton.classList.toggle('activo', e.tipo === 'tengo');
  const titulo = boton._pista.titulo;
  if (e.tipo === 'nada') {
    boton.replaceChildren(icono('descargar'));
    boton.setAttribute('aria-label', `Descargar ${titulo}`);
  } else if (e.tipo === 'tengo') {
    boton.replaceChildren(icono('checkCirculo'));
    boton.setAttribute('aria-label', `${titulo} ya está en tu celular. Escuchar`);
  } else if (e.tipo === 'descargando') {
    const pct = e.t.total ? Math.floor((e.t.recibidos / e.t.total) * 100) : 0;
    boton.replaceChildren(h('span', { class: 'porcentaje' }, `${pct}%`));
    boton.setAttribute('aria-label', `Descargando ${titulo}, ${pct} por ciento. Tocar para cancelar`);
  } else if (e.tipo === 'error') {
    boton.replaceChildren(icono('reintentar'));
    boton.setAttribute('aria-label', `Falló la descarga de ${titulo}. Reintentar`);
  } else {
    boton.replaceChildren(icono(e.tipo === 'pausada' ? 'sinRed' : 'recientes'));
    boton.setAttribute('aria-label', `${titulo} espera para descargarse. Tocar para cancelar`);
  }
}

function actualizarBotones(cuerpo) {
  cuerpo.querySelectorAll('.boton-descarga').forEach(pintarBoton);
  cuerpo.querySelector('[data-todo]')?._pintar();
}

// ---------- Ajustes ----------

const APK = 'https://github.com/Camilo13/tonada/releases/latest/download/Tonada.apk';

export function ajustes() {
  const tema = sis.temaGuardado();
  const opcionesTema = h(
    'div',
    { class: 'opciones-tema', role: 'radiogroup', 'aria-label': 'Modo de la pantalla' },
    [
      ['oscuro', 'luna', 'Oscuro', 'Gasta menos batería'],
      ['sol', 'sol', 'Modo sol', 'Se ve mejor al aire libre'],
      ['auto', 'auto', 'Automático', 'Como el celular'],
    ].map(([clave, ico, nombre, ayuda]) =>
      h(
        'button',
        {
          class: 'opcion-tema',
          role: 'radio',
          'aria-checked': String(clave === tema),
          onclick: () => {
            sis.aplicarTema(clave);
            refrescarVista();
          },
        },
        icono(ico),
        h('span', {}, nombre),
        h('small', {}, ayuda),
      ),
    ),
  );

  const acento = sis.acentoGuardado();
  const opcionesAcento = h(
    'div',
    { class: 'opciones-acento', role: 'radiogroup', 'aria-label': 'Color de la app' },
    sis.ACENTOS.map(([clave, nombre]) =>
      h(
        'button',
        {
          class: 'opcion-acento',
          role: 'radio',
          'aria-checked': String(clave === acento),
          onclick: () => {
            sis.aplicarAcento(clave);
            refrescarVista();
          },
        },
        h('span', { class: 'muestra-color', dataset: { acento: clave } }, clave === acento ? icono('check') : null),
        h('span', {}, nombre),
      ),
    ),
  );

  const almacenamiento = h('div', { class: 'datos' }, cargando('Revisando el espacio…'));
  (async () => {
    const todas = bib.todas();
    const musica = todas.reduce((s, c) => s + (c.tamano || 0), 0);
    const [estimado, protegido] = await Promise.all([sis.espacio(), sis.estaProtegido()]);
    const filas = [h('div', { class: 'dato' }, h('span', {}, 'Tu música'), h('strong', {}, `${formatoTamano(musica)} · ${plural(todas.length, 'canción', 'canciones')}`))];
    if (estimado?.quota) {
      const libre = Math.max(0, estimado.quota - (estimado.usage || 0));
      filas.push(h('div', { class: 'dato' }, h('span', {}, 'Espacio que aún puede usar'), h('strong', {}, formatoTamano(libre))));
    }
    filas.push(
      protegido
        ? h('p', { class: 'nota nota-exito' }, icono('escudo'), 'Tu música está protegida: el celular no la borrará para liberar espacio.')
        : h(
            'div',
            { class: 'nota' },
            h('p', {}, 'Si el celular se queda sin espacio, podría borrar la música de las apps que no se usan. Protégela para que no pase. Funciona mejor con la app instalada.'),
            h(
              'button',
              {
                class: 'boton boton-chico',
                onclick: async () => {
                  const ok = await sis.protegerAlmacenamiento();
                  aviso(ok ? 'Listo: tu música está protegida' : 'El celular no lo permitió todavía. Instala la app y vuelve a intentar.', { tipo: ok ? 'exito' : '' });
                  refrescarVista();
                },
              },
              icono('escudo'),
              'Proteger mi música',
            ),
          ),
    );
    poner(almacenamiento, filas);
  })();

  // Desde la 2.0 la APK es la app de Android de verdad (android/), ya no esta página dentro de
  // Chrome: en Android se ofrece también a quien ya tiene la página instalada.
  const enAndroid = /Android/i.test(navigator.userAgent);
  const ofrecerApk = [
    h(
      'p',
      { class: 'nota' },
      enAndroid
        ? 'En Android hay una app de Tonada de verdad: no necesita Chrome y sigue sonando con la pantalla apagada. Las canciones del celular aparecen solas; tus listas y tus Me gusta de aquí se quedan aquí. Si tienes la APK de antes, se instala encima.'
        : 'Para Android hay una app de Tonada de verdad (la APK): no necesita Chrome y sigue sonando con la pantalla apagada.',
    ),
    h('a', { class: 'boton boton-sec boton-chico', href: APK, rel: 'noopener' }, icono('descargar'), 'Descargar Tonada.apk'),
  ];
  const instalacion = sis.esInstalada()
    ? h('div', { class: 'datos' }, h('p', { class: 'nota nota-exito' }, icono('checkCirculo'), 'Tonada está instalada en este celular.'), enAndroid && ofrecerApk)
    : h(
        'div',
        { class: 'datos' },
        sis.puedeInstalar()
          ? h('button', { class: 'boton', onclick: () => sis.instalar().then(() => refrescarVista()) }, icono('instalar'), 'Instalar Tonada')
          : h('p', { class: 'nota' }, 'En Chrome, abre el menú (los tres puntos de arriba) y toca «Instalar aplicación» o «Agregar a la pantalla principal».'),
        ofrecerApk,
      );

  const el = h(
    'div',
    { class: 'vista' },
    h('div', { class: 'barra-superior' }, botonVolver('#/inicio')),
    h('header', { class: 'cabecera' }, h('h1', {}, 'Ajustes')),
    seccion('Modo', opcionesTema),
    seccion('Color', opcionesAcento),
    seccion('Espacio en el celular', almacenamiento),
    seccion('Instalar la app', instalacion),
    seccion(
      'Empezar de cero',
      h(
        'div',
        { class: 'panel panel-peligro' },
        h('p', {}, 'Borra todas las canciones y listas de Tonada. No se puede deshacer.'),
        h(
          'button',
          {
            class: 'boton boton-peligro',
            disabled: !bib.todas().length && !bib.todasLasListas().length,
            onclick: async () => {
              const ok = await confirmar({ titulo: '¿Borrar toda la música?', texto: `Se borran ${plural(bib.todas().length, 'canción', 'canciones')} y todas las listas. No se puede deshacer.`, boton: 'Borrar todo', peligro: true });
              if (!ok) return;
              rep.detenerTodo();
              await db.vaciarMusica();
              await bib.cargar();
              aviso('Se borró toda la música');
            },
          },
          icono('basura'),
          'Borrar toda la música',
        ),
      ),
    ),
    seccion(
      'Acerca de Tonada',
      h(
        'div',
        { class: 'acerca' },
        marca('marca-acerca'),
        h('p', {}, 'Una tonada es una canción del campo. Esta app es tuya: no tiene publicidad, ni cuentas, ni rastreo. Las canciones viven en tu celular y nada sale de él, salvo cuando tú descargas música.'),
        h('p', {}, 'La música libre viene de Internet Archive (archive.org), con las licencias que eligieron sus autores.'),
        h('p', { class: 'pie' }, 'Versión 1.5'),
      ),
    ),
  );
  return { el, titulo: 'Ajustes' };
}
