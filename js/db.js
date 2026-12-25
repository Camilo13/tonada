// Base de datos local del celular (IndexedDB). Aquí viven las canciones: nada sale a internet.
//
// Si cambias ESQUEMA o VERSION_DB, cambia también la copia que hay en sw.js:
// el service worker abre esta misma base para recibir audios compartidos.

export const NOMBRE_DB = 'tonada';
export const VERSION_DB = 1;

const ESQUEMA = {
  canciones: { keyPath: 'id' }, // datos de cada canción (título, artista, duración…)
  audios: { keyPath: 'id' }, // el archivo de audio, aparte para que listar sea rápido
  caratulas: { keyPath: 'id' }, // carátula reducida: mini (160 px) y grande (640 px)
  listas: { keyPath: 'id' },
  ajustes: { keyPath: 'clave' },
  parciales: { keyPath: ['tarea', 'n'] }, // trozos de descargas a medias, para seguir donde iban
  entrantes: { keyPath: 'id', autoIncrement: true }, // audios compartidos desde otras apps
};

let promesa = null;

export function abrir() {
  if (!promesa) {
    promesa = new Promise((resolver, rechazar) => {
      const pedido = indexedDB.open(NOMBRE_DB, VERSION_DB);
      pedido.onupgradeneeded = () => {
        const db = pedido.result;
        for (const [nombre, opciones] of Object.entries(ESQUEMA)) {
          if (!db.objectStoreNames.contains(nombre)) db.createObjectStore(nombre, opciones);
        }
      };
      pedido.onsuccess = () => {
        const db = pedido.result;
        db.onversionchange = () => {
          db.close();
          promesa = null;
        };
        resolver(db);
      };
      pedido.onerror = () => rechazar(pedido.error);
    });
    promesa.catch(() => {
      promesa = null;
    });
  }
  return promesa;
}

function resultado(pedido) {
  return new Promise((resolver, rechazar) => {
    pedido.onsuccess = () => resolver(pedido.result);
    pedido.onerror = () => rechazar(pedido.error);
  });
}

function terminar(t) {
  return new Promise((resolver, rechazar) => {
    t.oncomplete = () => resolver();
    t.onerror = () => rechazar(t.error);
    t.onabort = () => rechazar(t.error || new DOMException('Transacción cancelada', 'AbortError'));
  });
}

export async function obtener(almacen, clave) {
  const db = await abrir();
  return resultado(db.transaction(almacen).objectStore(almacen).get(clave));
}

export async function todos(almacen) {
  const db = await abrir();
  return resultado(db.transaction(almacen).objectStore(almacen).getAll());
}

export async function guardar(almacen, valor) {
  const db = await abrir();
  const t = db.transaction(almacen, 'readwrite');
  t.objectStore(almacen).put(valor);
  return terminar(t);
}

export async function borrar(almacen, clave) {
  const db = await abrir();
  const t = db.transaction(almacen, 'readwrite');
  t.objectStore(almacen).delete(clave);
  return terminar(t);
}

// La canción, su audio y su carátula se guardan juntos: o quedan los tres o ninguno.
export async function agregarCancion(cancion, audio, caratula) {
  const db = await abrir();
  const t = db.transaction(['canciones', 'audios', 'caratulas'], 'readwrite');
  t.objectStore('canciones').put(cancion);
  t.objectStore('audios').put({ id: cancion.id, blob: audio });
  if (caratula) t.objectStore('caratulas').put({ id: cancion.id, ...caratula });
  return terminar(t);
}

export async function eliminarCancion(id) {
  const db = await abrir();
  const t = db.transaction(['canciones', 'audios', 'caratulas'], 'readwrite');
  for (const almacen of ['canciones', 'audios', 'caratulas']) t.objectStore(almacen).delete(id);
  return terminar(t);
}

export async function vaciarMusica() {
  const db = await abrir();
  const almacenes = ['canciones', 'audios', 'caratulas', 'listas', 'parciales', 'entrantes'];
  const t = db.transaction(almacenes, 'readwrite');
  for (const almacen of almacenes) t.objectStore(almacen).clear();
  return terminar(t);
}

export async function leerAjuste(clave, porDefecto) {
  try {
    const fila = await obtener('ajustes', clave);
    return fila ? fila.valor : porDefecto;
  } catch {
    return porDefecto;
  }
}

export function guardarAjuste(clave, valor) {
  return guardar('ajustes', { clave, valor });
}

const rangoTarea = (tarea) => IDBKeyRange.bound([tarea, 0], [tarea, Infinity]);

export async function partes(tarea) {
  const db = await abrir();
  return resultado(db.transaction('parciales').objectStore('parciales').getAll(rangoTarea(tarea)));
}

export async function borrarPartes(tarea) {
  const db = await abrir();
  const t = db.transaction('parciales', 'readwrite');
  t.objectStore('parciales').delete(rangoTarea(tarea));
  return terminar(t);
}
