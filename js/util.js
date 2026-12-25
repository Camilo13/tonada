// Utilidades pequeñas que usa toda la app.

// Crea un elemento HTML. Los textos se insertan siempre como texto, nunca como HTML,
// así que un nombre de canción raro no puede romper la página.
export function h(etiqueta, props, ...hijos) {
  const el = document.createElement(etiqueta);
  if (props) {
    for (const [clave, valor] of Object.entries(props)) {
      if (valor == null || valor === false) continue;
      if (clave === 'class') el.className = valor;
      else if (clave === 'dataset') Object.assign(el.dataset, valor);
      else if (clave === 'style') for (const [p, v] of Object.entries(valor)) el.style.setProperty(p, v);
      else if (clave.startsWith('on') && typeof valor === 'function') el.addEventListener(clave.slice(2), valor);
      else if (['value', 'checked', 'disabled', 'hidden', 'selected'].includes(clave)) el[clave] = valor;
      else el.setAttribute(clave, valor === true ? '' : String(valor));
    }
  }
  agregarHijos(el, hijos);
  return el;
}

export function agregarHijos(el, hijos) {
  for (const hijo of hijos.flat(Infinity)) {
    if (hijo == null || hijo === false || hijo === '') continue;
    el.append(hijo instanceof Node ? hijo : String(hijo));
  }
  return el;
}

const numero = new Intl.NumberFormat('es-CO');
const unDecimal = new Intl.NumberFormat('es-CO', { maximumFractionDigits: 1 });

export function plural(n, uno, varios) {
  return `${numero.format(n)} ${n === 1 ? uno : varios}`;
}

export function formatoTiempo(segundos) {
  let s = Number.isFinite(segundos) && segundos > 0 ? Math.floor(segundos) : 0;
  const horas = Math.floor(s / 3600);
  s -= horas * 3600;
  const min = Math.floor(s / 60);
  const seg = String(s % 60).padStart(2, '0');
  return horas ? `${horas}:${String(min).padStart(2, '0')}:${seg}` : `${min}:${seg}`;
}

export function formatoDuracionLarga(segundos) {
  const min = Math.round((segundos || 0) / 60);
  if (min < 60) return `${min} min`;
  const horas = Math.floor(min / 60);
  const resto = min % 60;
  return resto ? `${horas} h ${resto} min` : `${horas} h`;
}

export function formatoTamano(bytes) {
  if (!bytes || bytes < 0) return '0 MB';
  if (bytes < 1024 * 1024) return `${unDecimal.format(bytes / 1024)} KB`;
  if (bytes < 1024 ** 3) return `${unDecimal.format(bytes / 1024 ** 2)} MB`;
  return `${unDecimal.format(bytes / 1024 ** 3)} GB`;
}

// Quita tildes y mayúsculas para buscar: «canción» y «CANCION» son lo mismo.
export function normalizar(texto) {
  return (texto || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim();
}

export const comparar = new Intl.Collator('es', { sensitivity: 'base', numeric: true }).compare;

// Un tono de color estable para cada texto: la misma canción siempre tiene el mismo color.
export function tono(texto) {
  let x = 7;
  for (const ch of texto || '') x = (x * 31 + ch.codePointAt(0)) >>> 0;
  return x % 360;
}

export function nuevoId() {
  if (crypto.randomUUID) return crypto.randomUUID();
  return Date.now().toString(36) + Math.random().toString(36).slice(2, 10);
}

export function retrasar(fn, ms) {
  let t = null;
  return (...args) => {
    clearTimeout(t);
    t = setTimeout(() => fn(...args), ms);
  };
}

export function limitar(fn, ms) {
  let ultimo = 0;
  let pendiente = null;
  return (...args) => {
    const ahora = Date.now();
    clearTimeout(pendiente);
    if (ahora - ultimo >= ms) {
      ultimo = ahora;
      fn(...args);
    } else {
      pendiente = setTimeout(() => {
        ultimo = Date.now();
        fn(...args);
      }, ms - (ahora - ultimo));
    }
  };
}

export function mezclar(arreglo) {
  for (let i = arreglo.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [arreglo[i], arreglo[j]] = [arreglo[j], arreglo[i]];
  }
  return arreglo;
}

export function comoDataUrl(blob) {
  return new Promise((resolver, rechazar) => {
    const lector = new FileReader();
    lector.onload = () => resolver(lector.result);
    lector.onerror = () => rechazar(lector.error);
    lector.readAsDataURL(blob);
  });
}
