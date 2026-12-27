# Plan: buscar en internet desde Tonada

> **Estado:** borrador para decidir (27 dic 2026). Es la idea número 1 del análisis del
> 26 dic: buscar música en internet sin salir de Tonada, escucharla y guardarla con un toque.
> Al final están las preguntas que tienes que responder antes de empezar. La maqueta con las
> pantallas está en Claude: [Tonada: buscar en internet](https://claude.ai/artifact/4onBJkYSgmvRRt7JWzXPB4)
> (solo la abre tu cuenta).

## En pocas palabras

- En **Buscar** sigue primero lo tuyo, como hoy. Debajo aparece una sección nueva,
  **«En internet»**, con canciones de YouTube Music.
- Cada canción de internet tiene dos botones: **▶ escuchar** sin bajarla y **⬇ guardar** en tu
  música, con la misma calidad, nombre limpio y carátula que lo que hoy llega por *Compartir*.
- Si ya la tienes, dice **«Ya la tienes»** y al tocarla suena la tuya, sin gastar internet.
- **Sin internet** la sección no aparece: Buscar queda como hoy.
- Ya no hace falta abrir YouTube ni Snaptube para buscar una canción.

## Por qué esta primero

Las otras ideas usan las mismas piezas: buscar en YouTube Music, escuchar en línea y una cola
de bajadas. El *Inicio con internet*, las playlists de Spotify y las listas de YouTube se
arman encima de esto.

## Cómo se usaría

1. Abres **Buscar** y escribes, por ejemplo, «fantasmas del caribe».
2. Arriba sale **«En tu celular»**: tus canciones que coinciden, como hoy.
3. Debajo sale **«En internet»**: unas 20 canciones con carátula, nombre, artista y duración.
   Abajo, **«Ver más»** trae otras 20.
4. **Tocar la canción** la hace sonar en línea (hecho en la Etapa B, paso 2: suena la lista de
   «En internet» desde ella, y las que ya tienes suenan del celular). El mini reproductor dice
   **«En línea»** y trae un botón **⬇** para quedarte con ella. El reproductor grande y su cola
   también (hecho en el paso siguiente).
5. **Tocar ⬇** la guarda. Sale la tarjeta de siempre: «Bajando «Muchacha Triste»… 48 %».
   Si tocas ⬇ en varias, se ponen en fila: «1 de 3».
6. Al terminar, la canción queda en tu música (en `Música/Tonada`). Su ⬇ cambia a **✓** y sale
   el aviso «Guardada en tu música» con *Escuchar*.
7. **Si se va el internet** (hecho) mientras escuchas en línea, suena hasta donde alcanzó a cargar y
   avisa «Se fue el internet». Lo tuyo sigue sonando normal.

## Qué ya existe y se reutiliza

| Pieza | Dónde está hoy | Para qué sirve aquí |
|---|---|---|
| La librería de NewPipe | `youtube/LectorDeYouTube.kt` | Ya trae la búsqueda de YouTube Music. La probé el 26 dic: «Los Fantasmas del Caribe Carmín» da *Carmín · 4:37* de primera |
| Guardar un video de YouTube | `importar/DesdeYouTube.kt` | Bajar, nombre limpio, carátula, Opus sin volver a codificar |
| «Ya tienes…» | `datos/` (`parecida`) | Marcar las que ya tienes |
| Una bajada a la vez | `importar/Importador.kt` (`turno`) | La base de la fila |
| La tarjeta y el aviso «Bajando…» | `ui/MainActivity.kt`, `avisos/` | Se usan igual |
| Saber si hay internet | permiso `ACCESS_NETWORK_STATE` | Esconder la sección sin conexión |

## Lo nuevo, por dentro

1. **Buscador en línea** (`youtube/BuscadorEnLinea.kt`): pregunta a YouTube Music por
   *canciones* (no videos, para que salga el audio oficial). Espera a que dejes de escribir
   (≈0,6 s) y a que haya al menos 2 letras, y si sigues escribiendo cancela la búsqueda
   anterior. Guarda las últimas búsquedas un rato, para que volver atrás no gaste internet.
2. **Escuchar en línea** (hecho): la canción entra a la cola del reproductor con una dirección propia
   (`tonada-yt://ID`). Al empezar a sonar, Tonada le pide a YouTube la dirección del audio, que
   dura unas 6 horas, y la lee por pedazos como la bajada, porque YouTube frena a quien pide
   el archivo entero. Si la cola se recupera al otro día, la pide de nuevo.
3. **Una fila de bajadas que se ve y se guarda**: hoy las bajadas ya van una a la vez, pero la
   fila solo vive en la memoria. Se guarda en el celular (con los ajustes), para que siga si
   HiOS congela o cierra la app (HiOS la congela unos segundos después de que sales; la bajada sigue cuando
   vuelves).
4. **Internet sí o no**: Tonada escucha los cambios de conexión. Sin internet esconde la
   sección y deja la línea «Sin internet: buscas solo en tu música».
5. **Ajuste nuevo** (hecho), en *Ajustes → Internet*: «Escuchar en línea con datos móviles». Escuchar
   en línea gasta alrededor de **1 MB por minuto**; una canción guardada son unos 4 MB.

## Etapas

| Etapa | Qué trae | Versión | Se da por buena cuando |
|---|---|---|---|
| **A. Buscar y guardar** | La sección «En internet», ⬇ con la fila de bajadas, «Ya la tienes», «Ver más» y sin internet | 2.4 | Buscas 5 canciones que no tienes, las guardas seguidas y quedan bien en tu música, con nombre y carátula |
| **B. Escuchar en línea** | ▶ sin bajar, «En línea» en los reproductores, ⬇ desde el reproductor, el ajuste de datos móviles | 2.5 | 30 minutos en línea con la pantalla apagada sin cortes, y si se va el internet, avisa y no se traba |

Cada etapa lleva sus pruebas en el computador (las reglas de búsqueda y de la fila) y la
prueba en el TECNO antes de etiquetar la versión, como siempre.

## Riesgos y cosas a vigilar

- **YouTube cambia seguido.** Cuando rompe algo, NewPipe saca arreglo, y Tonada necesita una
  versión nueva con la librería al día (el aviso de versión nueva ya existe).
- **Muchas búsquedas seguidas** pueden hacer que YouTube pida comprobar que no eres un robot.
  Por eso se espera a que dejes de escribir y se guardan las búsquedas recientes. Si pasa,
  sale el aviso que ya existe.
- **HiOS congela la app al salir.** Las bajadas siguen cuando vuelves a Tonada (ya pasa
  hoy). Escuchar en línea debería aguantar porque va en el servicio de música, pero hay que
  comprobarlo en el TECNO.
- **Privacidad.** Hoy Tonada promete que nada sale del celular. Lo que escribes en Buscar
  iría a YouTube, sin tu cuenta, igual que en Snaptube. Las canciones, las listas y los
  ajustes siguen sin salir. Hay que poner al día el README y el texto de permisos.
- **Las reglas de YouTube** no permiten bajar sus videos. Es lo mismo que ya hace Tonada con
  *Compartir*, y el repositorio es público.

## Lo que tienes que decidir

1. **¿Tocar una canción de internet la escucha o la guarda?** Sugerencia: tocarla la escucha,
   y ⬇ la guarda.
2. **¿Escuchar en línea con datos móviles?** Sugerencia: sí, y la primera vez con datos un
   aviso de cuánto gasta, con la opción de dejarlo solo para Wi-Fi.
3. **¿Las que escuchas en línea cuentan en «Las que más escuchas» y «Volver a escuchar»?**
   Sugerencia: no; empiezan a contar cuando la guardas.
4. **¿Mostrar también artistas y álbumes de internet?** Sugerencia: en la Etapa A solo
   canciones; artistas y álbumes después, con el *Inicio con internet*.

## ¿Hace falta el celular conectado?

- **Para este plan y la maqueta, no.**
- **Para construir y probar la Etapa A, sí**: el cable para instalar *Tonada (prueba)* y
  probar las búsquedas y las bajadas en el TECNO.
