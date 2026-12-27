# Plan: más rápido, sin «robot» e Inicio con internet

> **Estado:** aprobado el 27 dic 2026 con las 6 sugerencias de abajo y una más tuya: que el
> color que eliges en *Ajustes* se vea donde sea prudente (ver «El color de Ajustes»). Se empieza
> por la Etapa A. Junta lo que notaste probando la 2.5 (bajadas
> lentas, «se fue la conexión» con internet, el aviso del robot, escuchar en línea que tarda) con
> el *Inicio con internet* y tu idea de **Explorar**. Al final están las preguntas que tienes que
> responder antes de empezar. La maqueta con las pantallas está en Claude:
> [Tonada: Inicio con internet](https://claude.ai/artifact/MjTjDmgKFw96sBagJN9Hvf) (solo la abre tu cuenta).

## En pocas palabras

- **Primero lo que molesta hoy (2.6).** Escuchar en línea y bajar más rápido, que «Se fue la
  conexión» salga solo cuando de verdad no hay internet, y que YouTube casi nunca pida comprobar
  que no eres un robot.
- **Después el Inicio con internet (2.7).** Con internet, Inicio trae mezclas hechas con lo que
  escuchas, canciones que no tienes de tus artistas, artistas parecidos y **Explorar**:
  *Sorpréndeme*, *Géneros*, *Artistas* y *Momentos*.
- **Sin internet,** Inicio queda como hoy: solo lo que tienes en el celular.
- Va en ese orden porque el Inicio le pregunta más cosas a YouTube. Si no se arregla antes lo
  del robot, el Inicio lo empeora.

## Lo que encontré (medido en el PC el 27 dic, con la misma librería de la app)

| Lo que notaste | Lo que pasa por dentro |
|---|---|
| **«Se fue la conexión» teniendo internet** | Lo reproduje. A la mitad de una bajada YouTube respondió **403**: la dirección del audio ya no servía. Tonada reintentó 4 veces con la misma dirección y luego dijo «sin internet». Escuchar en línea sí pide una dirección nueva en ese caso. Bajar no lo hace. |
| **«YouTube pidió comprobar que no eres un robot»** | Lo reproduje sin querer: con **unas 8 canciones leídas en 6 minutos**, YouTube bloqueó la IP de tu casa («Sign in to confirm that you're not a bot»). Cada canción le cuesta a Tonada **5 pedidos a YouTube** (2 de ellos de los que cuentan para el robot) y unos **440 KB**. Bajar una canción que ya está sonando la vuelve a leer desde cero, y cada «Reintentar» también. |
| **Bajar tarda a veces** | Se baja por pedazos de 1 MB, **uno detrás de otro**, y cada pedazo abre una conexión segura nueva. En el Wi-Fi del TECNO, que pierde paquetes, cada conexión nueva puede costar segundos. En el PC un pedazo de 1 MB tardó entre 2 y 9 s. |
| **Escuchar en línea tarda con buena conexión** | Antes de sonar, Tonada le pregunta a YouTube por la canción: **1,7 a 3,2 s** en el PC, con 374 KB que no se usan (comentarios, videos relacionados). Al tocar «Siguiente» vuelve a preguntar desde cero: en el TECNO fueron unos 6 s. |

> **Ojo:** por esas pruebas, el Wi-Fi de tu casa puede tener hoy el aviso del robot un rato,
> también en el celular. Suele quitarse solo en minutos u horas. Ya paré las pruebas.

## Etapa A · Más rápido y sin «robot» (2.6)

1. **Una sola lectura por canción, compartida y guardada.** Escuchar, bajar y adelantar usan la
   misma lectura, y queda guardada en el celular mientras sirve (unas 6 horas). Bajar la que
   está sonando ya no le pregunta nada a YouTube, y si HiOS cierra Tonada, al volver tampoco.
2. **Lectura liviana.** Tonada le pide a YouTube solo el audio: **2 pedidos y unos 60 KB en
   vez de 5 y 440 KB**, y la mitad de los pedidos que cuentan para el robot. Si algún día esa
   forma falla, usa la de hoy.
3. **Una guardia contra el robot.** Tonada lleva la cuenta de lo que le pide a YouTube y no pasa
   de un ritmo seguro: si tocas «Siguiente» muchas veces seguidas, espera un poco en vez de
   pedirlas todas. Si YouTube igual pide comprobar, **Tonada para sola 10 minutos** (30 o 60
   si se repite) y el aviso dice hasta qué hora: *«YouTube pidió una pausa. Tonada vuelve a
   probar sola a las 5:32 p. m.»*. Lo que estaba en fila para bajar sigue solo al terminar la
   pausa. No hay botón de reintentar, porque reintentar es lo que alarga el bloqueo.
4. **Bajadas que no se rinden y dicen la verdad.**
   - Si YouTube rechaza la dirección (403), se pide una nueva y se sigue desde donde iba.
   - **«Se fue el internet» solo sale si Android dice que no hay red.** Si hay red pero va mal,
     sigue intentando hasta 2 minutos desde donde iba, con *«La conexión está lenta, sigo
     intentando…»*.
   - **3 pedazos a la vez,** como hace la app de NewPipe, y las conexiones se reutilizan en vez
     de abrir una nueva por pedazo.
5. **Escuchar más rápido.**
   - Mientras suena una canción, Tonada deja lista la siguiente. Lo hace a los 20 s de
     escucharla, con Wi-Fi (o con datos si los dejaste) y contando para la guardia. «Siguiente»
     pasaría de unos 6 s a 1 o 2.
   - Las conexiones se reutilizan.
   - Para las canciones en línea guarda 2 minutos por delante en vez de 50 s, así un Wi-Fi que
     falla a ratos no corta la canción.
6. **Lo que ya sonó no se baja dos veces.** Lo que escuchas en línea queda guardado un tiempo en
   el celular, hasta 150 MB, y lo viejo se borra solo.
   - Volver a oírla no gasta internet y suena al instante.
   - **⬇ en una canción que ya sonó entera la guarda al momento,** sin bajarla otra vez.
   - En *Ajustes → Internet* se ve cuánto ocupa, con *Borrar*.
7. **Buscar, los pendientes.**
   - Espera 0,8 s después de la última letra (hoy 0,6) antes de preguntarle a YouTube.
   - Si Android dice que no hay red, no le pregunta nada.

**Se da por buena cuando,** en el TECNO con tu Wi-Fi, con las mismas 5 canciones antes y
después:

| | Hoy (2.5) | Meta (2.6) |
|---|---|---|
| Tocar una de internet hasta que suena | ~8 s | menos de 4 s |
| «Siguiente» en línea | ~6 s | menos de 2 s |
| Bajar una canción de 4 MB | a veces más de 1 min | menos de 20 s |
| «Se fue el internet» con el Wi-Fi prendido | a veces | nunca |
| 30 canciones seguidas, escuchando y saltando | robot | sin robot |

## Etapa B · Inicio con internet y Explorar (2.7)

Con internet, debajo de los accesos de siempre (Me gusta, Escuchadas, Las que más escuchas y
tus listas), Inicio trae lo de abajo.

### Para ti (sale de lo que escuchas)

- **Tus mezclas.** Hasta 6 tarjetas, cada una hecha con una de las que más escuchas, tus ♥ o
  lo que agregaste hace poco. Cada mezcla es la *radio* de YouTube Music de esa canción.
  Medido: «Celos» trae **25 canciones de 15 artistas** (Rhapsodia, Los Melódicos, Rossy War,
  La Inmensa…) en 1 s. Al tocarla se abre con *Escuchar*, *Al azar* y *Guardar las que no
  tengo*, y marca las que ya tienes.
- **Canciones que no tienes.** Lo nuevo de esas mezclas, sin lo que ya está en tu celular.
- **Artistas que te pueden gustar.** Al buscar a uno de tus artistas, YouTube Music trae
  parecidos. Medido: *Jhonny Rivera* trae a Giovanny Ayala, Alzate y Yeison Jiménez, con foto.
- **Te faltan de tus artistas.** Por ejemplo, «De Jhonny Rivera te faltan 14». Medido: de 20
  canciones que trae buscarlo, 19 son de él.

### Explorar (tu idea: para cuando estás aburrido)

- **🎲 Sorpréndeme.** Un toque y suena algo que no elegiste: un género o un artista al azar
  (también de los que nunca oyes), en una mezcla al azar. La tarjeta dice qué salió, por
  ejemplo *«Salió: Champeta»*. Otro toque, otra cosa.
- **Géneros.** Cuadros de colores: Cumbia, Vallenato, Popular, Salsa, Merengue, Bachata,
  Reguetón, Rancheras, Champeta, Baladas, Rock en español y Tropical. Cada uno abre su página.
  - *Canciones* de muchos artistas. Medido: «cumbia» trae 20 canciones de 19 artistas.
  - *Artistas* del género.
  - *Mezcla al azar* del género.
  - *Listas* que armó la gente en YouTube Music.
- **Artistas.** Buscas uno, o tocas *Uno al azar*, y se abre su página en internet.
  - *Mezcla del artista*.
  - Sus canciones, marcando las que ya tienes.
  - Sus álbumes. Medido: de Jhonny Rivera salen *El Intenso*, *Soy Soltero*…
  - Artistas parecidos.
- **Momentos.** Para bailar, Despecho, Para relajarse, De viaje, Fiesta y Para trabajar, más las
  décadas: 80, 90 y 2000.

### Sin internet

- Inicio queda como hoy: accesos, Agregadas hace poco, Tus artistas y Volver a escuchar. No
  sale nada de internet.
- Con datos móviles y «Escuchar en línea con datos móviles» apagado, igual, con una línea que
  lleva a *Ajustes*.

### Cómo se arma por dentro

- **`youtube/Descubrir.kt`** junta todas las fuentes:
  - la radio de una canción (`list=RDAMVM<id>`, la de YouTube Music, más variada que `RD<id>`);
  - artistas (`MUSIC_ARTISTS`);
  - canciones de un artista o un género (`MUSIC_SONGS`);
  - álbumes (`MUSIC_ALBUMS`);
  - listas (`MUSIC_PLAYLISTS`).

  Las tendencias no se usan: YouTube las quitó en 2025.
- **Tu canción en YouTube, una sola vez.** Para hacer la mezcla de una canción tuya, Tonada la
  busca una vez en YouTube Music (artista, nombre y duración con 3 s de margen) y guarda el id
  en la base (una tabla nueva, con su migración). No la vuelve a buscar.
- **El Inicio se guarda.** Lo que trae internet queda en el celular con su fecha. Inicio abre al
  instante con eso y se renueva solo:
  - como mucho cada 12 horas, con Wi-Fi y en segundo plano;
  - con unos 12 pedidos a YouTube, ninguno de los que cuentan para el robot;
  - gastando unos 4 MB, con las carátulas.

  Bajar el dedo arriba lo renueva a mano. Las páginas de géneros y artistas se guardan 24 horas.
- **Carátulas en el celular.** Hoy las de internet viven solo en la memoria. Con el Inicio
  serían unas 40 cada vez, así que se guardan en la caché (30 MB como mucho, lo viejo se borra
  solo).
- **Todo pasa por la guardia** de la Etapa A.

**Se da por buena cuando:**

- con Wi-Fi, Inicio abre en menos de 1 s con lo guardado;
- las mezclas suenan y casi ninguna canción repite lo que ya tienes;
- Sorpréndeme da algo distinto 5 veces seguidas;
- sin internet, Inicio es el de hoy.

## El color de Ajustes

Lo pediste al aprobar: el color que eliges (Azul, Naranja, Verde, Morado, Rosa o Turquesa) se
usa donde tiene sentido, como ya pasa con Me gusta, Escuchadas y las carpetas.

- **Etapa A:** los avisos y la tarjeta de bajada nuevos («La conexión está lenta…», «YouTube pidió
  una pausa…») van con el color de la app. La nota verde de *Ajustes* («Tonada puede sonar con la
  pantalla apagada») pasa a tu color, y las notificaciones de bajadas y avisos de YouTube también
  lo llevan, donde Android lo muestra.
- **Etapa B:** la tarjeta *Sorpréndeme*, los botones de *Escuchar* y la etiqueta «Mezcla» van de tu
  color. Los cuadros de géneros salen de tu color corrido unos grados cada uno (lo mismo que
  `girarTono` hace con Me gusta), para que se distingan sin salirse de él.
- **No cambian:** las carátulas de verdad, el color del reproductor grande (sale de la carátula),
  el ícono del celular (negro sobre blanco, como lo pediste) y los avisos de error en rojo.

## Qué ya existe y se reutiliza

| Pieza | Dónde está | Para qué sirve aquí |
|---|---|---|
| Buscar en YouTube Music | `youtube/BuscadorEnLinea.kt` | Canciones de un artista o un género, y las búsquedas recientes |
| Escuchar en línea | `youtube/FuenteDeYouTube.kt`, `DireccionesDeAudio` | Las mezclas suenan igual que Buscar |
| «Ya la tienes» | `datos/Consultas.kt` (`parecida`) | Quitar o marcar lo que ya tienes |
| La fila de bajadas | `importar/Importador.kt` | *Guardar las que no tengo* |
| Las tarjetas y carruseles | `ui/Componentes.kt` (`Seccion`, `Carrusel`, `Tarjeta`) | Las secciones nuevas del Inicio |
| Saber si hay internet o datos | `youtube/Red.kt`, `rememberHayInternet` | Mostrar o esconder lo de internet |

## Riesgos y cosas a vigilar

- **La lectura liviana usa una parte de NewPipe que no es la de siempre.** Si al subir la
  librería se rompe, Tonada vuelve sola a la lectura completa. Las pruebas en vivo lo avisan.
- **El límite de YouTube no se sabe.** Lo que se vio: 8 canciones en 6 minutos desde una IP.
  La guardia empieza con un ritmo prudente y se ajusta con lo que veamos en el TECNO.
- **Tu Wi-Fi y tu celular comparten la IP.** Lo que hagas en YouTube o en Snaptube también
  cuenta para el robot.
- **Privacidad.** Para las mezclas, Tonada le pregunta a YouTube por el nombre de algunas de
  tus canciones, sin tu cuenta. Las listas, tus ♥ y lo que escuchas no salen del celular. Hay
  que poner esto al día en el README.
- **HiOS congela la app al salir.** La renovación del Inicio se hace cuando la abres.

## Lo que tienes que decidir

1. **¿El orden: primero lo de ir más rápido (2.6) y después el Inicio (2.7)?**
   Sugerencia: sí.
2. **¿Explorar dentro de Inicio, o en su propia pestaña abajo?** Sugerencia: dentro de Inicio,
   debajo de *Para ti*. Los cuadros de géneros también saldrían en Buscar cuando la caja está
   vacía.
3. **¿El Inicio se renueva con datos móviles?** Sugerencia: solo con Wi-Fi. Con datos muestra
   lo guardado, y suena si dejaste escuchar con datos.
4. **¿Guardar lo que suena en línea (punto 6 de la Etapa A)?** Sugerencia: sí, hasta 150 MB.
5. **¿La lista de géneros y momentos está bien?** Cambia, quita o agrega los que quieras.
6. **¿Sorpréndeme puede sacar géneros que nunca escuchas?** Sugerencia: sí, para eso es.

## ¿Hace falta el celular conectado?

- **Para este plan y la maqueta, no.**
- **Para la Etapa A, sí, en una sola sesión,** cuando tenga lista la primera parte. Así mido
  antes y después con las mismas canciones. Te aviso para que lo conectes.
- **Para la Etapa B, sí,** al final, para probar el Inicio. También te aviso.
