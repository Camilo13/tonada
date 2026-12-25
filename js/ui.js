// Piezas de interfaz: avisos, hojas que suben desde abajo, confirmaciones, formularios
// y carátulas. El botón «atrás» del celular cierra la hoja o el reproductor abierto.

import * as db from './db.js';
import { h, tono } from './util.js';
import { icono } from './iconos.js';

// ---------- Capas y botón atrás ----------

const capas = [];
let alTerminarCierre = null;

export function abrirCapa(cerrar) {
  capas.push(cerrar);
  history.pushState({ capa: capas.length }, '');
}

export function cerrarCapa() {
  return new Promise((resolver) => {
    if (!capas.length) return resolver();
    alTerminarCierre = resolver;
    history.back();
  });
}

export const hayCapas = () => capas.length > 0;

window.addEventListener('popstate', () => {
  if (capas.length) capas.pop()();
  if (alTerminarCierre) {
    const r = alTerminarCierre;
    alTerminarCierre = null;
    r();
  }
});

document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape' && capas.length) cerrarCapa();
});

// La app la reemplaza al arrancar: vuelve a dibujar la pantalla actual.
export let refrescarVista = () => {};
export function definirRefresco(fn) {
  refrescarVista = fn;
}

// Cuántas pantallas de la app hay detrás de la actual: así «Volver» nunca saca de la app.
let profundidad = 0;

export function iniciarNavegacion() {
  const s = history.state;
  if (s && typeof s.profundidad === 'number') profundidad = s.profundidad;
  else history.replaceState({ ...(s || {}), profundidad: 0 }, '');
}

export function registrarNavegacion() {
  const s = history.state;
  if (s && typeof s.profundidad === 'number') profundidad = s.profundidad;
  else {
    profundidad += 1;
    history.replaceState({ ...(s || {}), profundidad }, '');
  }
}

export function volver(porDefecto = '#/inicio') {
  if (profundidad > 0) history.back();
  else location.hash = porDefecto;
}

// ---------- Avisos ----------

export function aviso(texto, { accion, duracion = 3500, tipo } = {}) {
  const cont = document.getElementById('avisos');
  const mensaje = h('span', { class: 'aviso-texto' }, texto);
  const el = h('div', { class: `aviso${tipo ? ' aviso-' + tipo : ''}` }, mensaje);
  let temporizador = null;
  const quitar = () => {
    clearTimeout(temporizador);
    el.classList.remove('visible');
    setTimeout(() => el.remove(), 250);
  };
  if (accion) {
    el.append(
      h(
        'button',
        {
          class: 'aviso-accion',
          onclick: () => {
            quitar();
            accion.fn();
          },
        },
        accion.texto,
      ),
    );
  }
  while (cont.children.length >= 3) cont.firstElementChild.remove();
  cont.append(el);
  requestAnimationFrame(() => el.classList.add('visible'));
  if (duracion) temporizador = setTimeout(quitar, duracion);
  return {
    quitar,
    actualizar: (t) => {
      mensaje.textContent = t;
    },
  };
}

// ---------- Hojas ----------

export function hoja(contenido, { titulo, subtitulo, portada, alCerrar, etiqueta } = {}) {
  const capa = document.getElementById('capa-hoja');
  const cabecera =
    titulo || portada
      ? h(
          'div',
          { class: 'hoja-cabecera' },
          portada,
          h('div', { class: 'hoja-titulos' }, titulo && h('p', { class: 'hoja-titulo' }, titulo), subtitulo && h('p', { class: 'hoja-sub' }, subtitulo)),
        )
      : null;
  const panel = h('div', { class: 'hoja', role: 'dialog', 'aria-modal': 'true', 'aria-label': etiqueta || titulo || 'Opciones' }, cabecera, contenido);
  const fondo = h('div', { class: 'hoja-fondo', onclick: () => cerrarCapa() });
  const cont = h('div', { class: 'hoja-cont' }, fondo, panel);
  const focoPrevio = document.activeElement;
  capa.append(cont);
  requestAnimationFrame(() => cont.classList.add('abierta'));

  let cerrada = false;
  abrirCapa(() => {
    if (cerrada) return;
    cerrada = true;
    cont.classList.remove('abierta');
    setTimeout(() => cont.remove(), 260);
    if (focoPrevio?.isConnected) focoPrevio.focus({ preventScroll: true });
    alCerrar?.();
  });
  setTimeout(() => {
    const primero = panel.querySelector('input, button, a[href]');
    if (primero && primero.tagName !== 'INPUT') primero.focus({ preventScroll: true });
  }, 60);
  return panel;
}

export function menu({ titulo, subtitulo, portada, opciones }) {
  const lista = h(
    'div',
    { class: 'menu' },
    opciones.filter(Boolean).map((o) =>
      h(
        'button',
        {
          class: `menu-opcion${o.peligro ? ' peligro' : ''}`,
          onclick: async () => {
            await cerrarCapa();
            o.accion();
          },
        },
        icono(o.icono),
        h('span', {}, o.texto),
      ),
    ),
  );
  return hoja(lista, { titulo, subtitulo, portada });
}

export function confirmar({ titulo, texto, boton = 'Aceptar', peligro = false }) {
  return new Promise((resolver) => {
    let respuesta = false;
    const cuerpo = h(
      'div',
      { class: 'confirmacion' },
      h('p', {}, texto),
      h(
        'div',
        { class: 'formulario-acciones' },
        h('button', { class: 'boton boton-sec', onclick: () => cerrarCapa() }, 'Cancelar'),
        h(
          'button',
          {
            class: `boton${peligro ? ' boton-peligro' : ''}`,
            onclick: async () => {
              respuesta = true;
              await cerrarCapa();
            },
          },
          boton,
        ),
      ),
    );
    hoja(cuerpo, { titulo, alCerrar: () => resolver(respuesta) });
  });
}

export function formulario({ titulo, campos, boton = 'Guardar' }) {
  return new Promise((resolver) => {
    let resultado = null;
    const form = h(
      'form',
      {
        class: 'formulario',
        novalidate: true,
        onsubmit: async (e) => {
          e.preventDefault();
          const datos = {};
          for (const c of campos) datos[c.nombre] = form.elements[c.nombre].value.trim();
          const falta = campos.find((c) => c.requerido && !datos[c.nombre]);
          if (falta) {
            form.elements[falta.nombre].focus();
            form.elements[falta.nombre].classList.add('con-error');
            return;
          }
          resultado = datos;
          await cerrarCapa();
        },
      },
      campos.map((c) =>
        h(
          'label',
          { class: 'campo' },
          h('span', {}, c.etiqueta),
          h('input', {
            class: 'entrada',
            name: c.nombre,
            value: c.valor || '',
            placeholder: c.ayuda || null,
            maxlength: '200',
            autocomplete: 'off',
            enterkeyhint: 'done',
          }),
        ),
      ),
      h(
        'div',
        { class: 'formulario-acciones' },
        h('button', { type: 'button', class: 'boton boton-sec', onclick: () => cerrarCapa() }, 'Cancelar'),
        h('button', { type: 'submit', class: 'boton' }, boton),
      ),
    );
    hoja(form, { titulo, alCerrar: () => resolver(resultado) });
    setTimeout(() => form.querySelector('input')?.focus(), 80);
  });
}

// ---------- Carátulas ----------

const urls = new Map();
const enCamino = new Map();

export function urlCaratula(id, tamano = 'mini') {
  const clave = `${id}:${tamano}`;
  if (urls.has(clave)) return Promise.resolve(urls.get(clave));
  if (enCamino.has(clave)) return enCamino.get(clave);
  const promesa = db
    .obtener('caratulas', id)
    .then((fila) => {
      const blob = fila && (fila[tamano] || fila.mini || fila.grande);
      const url = blob ? URL.createObjectURL(blob) : null;
      urls.set(clave, url);
      return url;
    })
    .catch(() => null)
    .finally(() => enCamino.delete(clave));
  enCamino.set(clave, promesa);
  return promesa;
}

export function olvidarCaratula(id) {
  for (const tamano of ['mini', 'grande']) {
    const clave = `${id}:${tamano}`;
    const url = urls.get(clave);
    if (url) URL.revokeObjectURL(url);
    urls.delete(clave);
  }
}

async function pintarPortada(el) {
  const url = await urlCaratula(el.dataset.portada, el.dataset.tamano);
  if (!url || !el.isConnected || el.querySelector('img')) return;
  const img = h('img', { src: url, alt: '', decoding: 'async', draggable: 'false' });
  img.addEventListener('load', () => el.classList.add('con-imagen'), { once: true });
  el.append(img);
}

const observador =
  'IntersectionObserver' in window
    ? new IntersectionObserver(
        (entradas) => {
          for (const e of entradas) {
            if (!e.isIntersecting) continue;
            observador.unobserve(e.target);
            pintarPortada(e.target);
          }
        },
        { rootMargin: '400px' },
      )
    : null;

export function portada(c, { tamano = 'mini', clase = '', redonda = false, inmediata = false } = {}) {
  const el = h('div', { class: `portada${redonda ? ' redonda' : ''}${clase ? ' ' + clase : ''}`, 'aria-hidden': 'true' }, icono(redonda ? 'persona' : 'nota', 'portada-icono'));
  el.style.setProperty('--tono', String(tono(c ? c.album || c.artista || c.titulo : '')));
  if (c?.tieneCaratula) {
    el.dataset.portada = c.id;
    el.dataset.tamano = tamano;
    const yaCargada = urls.get(`${c.id}:${tamano}`);
    if (yaCargada) {
      // Ya se vio antes: se pone enseguida, sin el ícono ni el fundido, para que la
      // pantalla no parpadee cuando se vuelve a dibujar.
      el.append(h('img', { src: yaCargada, alt: '', decoding: 'async', draggable: 'false' }));
      el.classList.add('con-imagen');
    } else if (observador && !inmediata) observador.observe(el);
    else pintarPortada(el);
  }
  return el;
}

// Color promedio de la carátula, para teñir el reproductor.
export async function colorDeCaratula(id) {
  const url = await urlCaratula(id, 'mini');
  if (!url) return null;
  try {
    const img = new Image();
    img.src = url;
    await img.decode();
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = 12;
    const ctx = canvas.getContext('2d', { willReadFrequently: true });
    ctx.drawImage(img, 0, 0, 12, 12);
    const d = ctx.getImageData(0, 0, 12, 12).data;
    let r = 0;
    let g = 0;
    let b = 0;
    let peso = 0;
    for (let i = 0; i < d.length; i += 4) {
      const max = Math.max(d[i], d[i + 1], d[i + 2]);
      const min = Math.min(d[i], d[i + 1], d[i + 2]);
      const w = 1 + (max - min) / 32; // los colores vivos pesan más que los grises
      r += d[i] * w;
      g += d[i + 1] * w;
      b += d[i + 2] * w;
      peso += w;
    }
    return [r / peso, g / peso, b / peso];
  } catch {
    return null;
  }
}
