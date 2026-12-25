// Lo que tiene que ver con el celular: instalar la app, proteger el almacenamiento,
// el tema de colores, la señal de internet y mantener la pantalla encendida.

let eventoInstalar = null;
const oyentesInstalar = new Set();

window.addEventListener('beforeinstallprompt', (e) => {
  e.preventDefault();
  eventoInstalar = e;
  oyentesInstalar.forEach((fn) => fn());
});

window.addEventListener('appinstalled', () => {
  eventoInstalar = null;
  oyentesInstalar.forEach((fn) => fn());
});

export const alCambiarInstalacion = (fn) => (oyentesInstalar.add(fn), () => oyentesInstalar.delete(fn));
export const puedeInstalar = () => Boolean(eventoInstalar);
export const esInstalada = () => matchMedia('(display-mode: standalone)').matches || navigator.standalone === true;

export async function instalar() {
  if (!eventoInstalar) return false;
  eventoInstalar.prompt();
  const { outcome } = await eventoInstalar.userChoice;
  eventoInstalar = null;
  oyentesInstalar.forEach((fn) => fn());
  return outcome === 'accepted';
}

// Pide al navegador que no borre la música cuando el celular se esté quedando sin espacio.
export async function protegerAlmacenamiento() {
  try {
    if (!navigator.storage?.persist) return false;
    if (await navigator.storage.persisted()) return true;
    return await navigator.storage.persist();
  } catch {
    return false;
  }
}

export async function estaProtegido() {
  try {
    return Boolean(await navigator.storage?.persisted?.());
  } catch {
    return false;
  }
}

export async function espacio() {
  try {
    return await navigator.storage.estimate();
  } catch {
    return null;
  }
}

// ---------- Tema ----------

const COLOR_BARRA = { oscuro: '#121210', sol: '#f7f4ec' };

export const temaGuardado = () => localStorage.getItem('tonada-tema') || 'oscuro';

export function temaEfectivo(t = temaGuardado()) {
  if (t === 'auto') return matchMedia('(prefers-color-scheme: light)').matches ? 'sol' : 'oscuro';
  return t;
}

export function aplicarTema(t) {
  localStorage.setItem('tonada-tema', t);
  document.documentElement.dataset.tema = t;
  pintarBarra();
}

export function pintarBarra() {
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.setAttribute('content', COLOR_BARRA[temaEfectivo()]);
}

matchMedia('(prefers-color-scheme: light)').addEventListener?.('change', pintarBarra);

// ---------- Preferencias pequeñas ----------

export const preferencia = (clave, porDefecto = '') => localStorage.getItem(`tonada-${clave}`) ?? porDefecto;
export const guardarPreferencia = (clave, valor) => localStorage.setItem(`tonada-${clave}`, valor);

// ---------- Pantalla encendida mientras descarga ----------

let bloqueo = null;
let quiere = false;

export async function pantallaEncendida(si) {
  quiere = si;
  if (!('wakeLock' in navigator)) return;
  if (si && !bloqueo && document.visibilityState === 'visible') {
    try {
      bloqueo = await navigator.wakeLock.request('screen');
      bloqueo.addEventListener('release', () => {
        bloqueo = null;
      });
    } catch {
      bloqueo = null;
    }
  } else if (!si && bloqueo) {
    const b = bloqueo;
    bloqueo = null;
    b.release().catch(() => {});
  }
}

document.addEventListener('visibilitychange', () => {
  if (quiere && document.visibilityState === 'visible') pantallaEncendida(true);
});
