# Tonada

Tu música en el celular: suena sin internet, sin cuentas, sin claves y sin publicidad.
Es una app web instalable (PWA): no se baja de ninguna tienda, no manda nada a ningún
servidor y las canciones quedan guardadas dentro del celular.

**Dirección:** https://camilo13.github.io/tonada/ (ábrela en Chrome del celular e instálala).

## Qué hace

- **Suena sin señal.** Lo que agregas queda guardado en el celular; la app abre y
  reproduce aunque no haya internet, también con la pantalla bloqueada (con controles
  en la notificación).
- **Cuatro formas de agregar música:**
  1. *Elegir canciones*: las que ya tienes en el celular (WhatsApp, Bluetooth, memoria).
  2. *Compartir → Tonada*: desde WhatsApp o el administrador de archivos (con la app instalada).
  3. *Desde un enlace* directo a un archivo de audio.
  4. *Música libre*: busca y descarga música que los mismos artistas regalan
     (Jamendo, Free Music Archive y sellos netlabel, guardados en archive.org).
- **Descargas que aguantan la mala señal**: si se cae el internet, la descarga
  queda en pausa y sigue sola donde iba cuando vuelve.
- Listas, «Me gusta», aleatorio, repetir, cola, apagado programado (con la música
  bajando despacio), búsqueda, lectura de nombre, artista y carátula de MP3, M4A,
  FLAC, OGG y Opus.
- **Modo sol**: colores claros de alto contraste para ver la pantalla al aire libre.
- **Color a tu gusto** (*Ajustes → Color*): azul, naranja, verde, morado, rosa o turquesa.

## 1. Publicarla (una sola vez, gratis)

Para instalarse y funcionar sin internet tiene que estar en una dirección `https://`.
Abrir `index.html` con doble clic **no** funciona. Con GitHub Pages:

1. Crea un repositorio nuevo en GitHub, por ejemplo `tonada`. En el plan gratis
   tiene que ser público: eso publica solo el código de la app, **nunca tu música**,
   que se queda en el celular.
2. Sube esta carpeta:

   ```bash
   cd ~/Escritorio/Reproductor1.1
   git init -b main
   git add .
   git commit -m "Tonada 1.1"
   git remote add origin https://github.com/TU_USUARIO/tonada.git
   git push -u origin main
   ```

3. En GitHub: *Settings → Pages → Build and deployment → Deploy from a branch*,
   rama `main`, carpeta `/ (root)` y *Save*.
4. En uno o dos minutos queda en `https://TU_USUARIO.github.io/tonada/`.

## 2. Instalarla en el celular (Android)

1. Con internet, abre esa dirección en **Chrome**.
2. Toca **Instalar** en la pantalla de Inicio de Tonada, o en el menú ⋮ de Chrome
   «Instalar aplicación» / «Agregar a la pantalla principal».
3. Ábrela una vez con internet. Desde ahí ya funciona sin señal.
4. En *Ajustes*, toca **Proteger mi música** para que el celular no la borre si se
   queda sin espacio.

En iPhone también funciona (Safari → Compartir → «Agregar a inicio»), pero allá no
aparece en el menú *Compartir* de otras apps. Está pensada para Android con Chrome.

## 3. En el campo

- Descarga cuando tengas señal. En *Agregar → Para descargar mejor* puedes activar
  **Ahorrar datos** (archivos hasta 3 veces más livianos) y **Pantalla encendida**
  (para que la descarga no se corte mientras esperas).
- Sin señal, todo lo que ya está guardado suena igual.

## Cuidado

- **Si borras los datos de Chrome o desinstalas la app, se borra la música guardada
  en ella.** Conserva los archivos originales en otra parte.
- No descarga de YouTube ni de Spotify: sus reglas lo prohíben y Spotify cifra sus
  canciones. Lo que ya tengas como archivo en el celular sí se agrega.
- *Música libre* busca solo donde los artistas publican su propia música. La
  sección de Internet Archive donde cualquiera sube cosas queda fuera a propósito:
  ahí hay discos comerciales marcados falsamente como libres. Cada álbum muestra su
  licencia; casi todas permiten escuchar y compartir, pero no vender.

## Actualizar la app

Si cambias cualquier archivo, sube `VERSION` en `sw.js` (por ejemplo a `tonada-v2`)
antes de publicar. La app avisa «Hay una versión nueva» y se actualiza al tocar.
La música guardada no se toca.

## Probarla en el computador

```bash
cd ~/Escritorio/Reproductor1.1 && python3 -m http.server 8090
```

Y abre `http://localhost:8090` en Chrome.

## Archivos

| Archivo | Para qué |
| --- | --- |
| `index.html`, `css/app.css` | La página y su diseño |
| `js/app.js`, `js/vistas.js`, `js/componentes.js`, `js/ui.js` | Pantallas y navegación |
| `js/reproductor.js` | El reproductor, la cola y el apagado programado |
| `js/biblioteca.js`, `js/db.js` | Canciones y listas guardadas en el celular (IndexedDB) |
| `js/importar.js`, `js/etiquetas.js` | Agregar archivos y leer nombre, artista y carátula |
| `js/descargas.js`, `js/archive.js` | Descargas reanudables y música libre |
| `sw.js`, `manifest.webmanifest`, `icons/` | Funcionar sin internet, instalarse y el ícono |

Sin librerías ni servicios externos: solo archivos estáticos.
