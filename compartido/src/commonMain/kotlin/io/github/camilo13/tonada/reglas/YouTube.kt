package io.github.camilo13.tonada.reglas

/*
 * Lo que se decide con lo que llega de YouTube por Compartir: de qué video es el enlace, cómo
 * se llama la canción y quién la canta, y los textos de los avisos. Sin Android, para probarlo
 * en el computador.
 */

private val ENLACE =
  Regex(
    // Sin letras pegadas antes ni después: «noyoutube.com» y «youtube.com.otro.co» no son YouTube.
    "(?:https?://)?(?<![a-z0-9.-])((?:[a-z0-9-]+\\.)*(?:youtube\\.com|youtu\\.be|youtube-nocookie\\.com))(?![a-z0-9.-])(/[^\\s]*)?",
    RegexOption.IGNORE_CASE,
  )
private val ID = Regex("^[A-Za-z0-9_-]{11}$")

/**
 * El id del video (las 11 letras) del primer enlace de YouTube que trae el texto, o null si no
 * trae ninguno. La app de YouTube manda «https://youtu.be/ID?si=…», a veces con el título antes;
 * los navegadores mandan «youtube.com/watch?v=ID», «/shorts/ID», «music.youtube.com/watch?v=ID»…
 * Una lista o un canal sin un video elegido no sirven: no se sabe qué canción guardar.
 */
fun idDeVideo(texto: String?): String? {
  for (m in ENLACE.findAll(texto.orEmpty())) {
    val dominio = m.groupValues[1].lowercase()
    val resto = m.groupValues[2]
    val camino = resto.substringBefore('?').substringBefore('#')
    val consulta = resto.substringAfter('?', "").substringBefore('#')
    val trozos = camino.split('/').filter { it.isNotEmpty() }
    val id =
      when {
        dominio == "youtu.be" || dominio.endsWith(".youtu.be") -> trozos.firstOrNull()
        trozos.firstOrNull() == "watch" ->
          consulta.split('&').firstOrNull { it.startsWith("v=") }?.substringAfter("v=")
        trozos.size >= 2 && trozos[0] in CAMINOS_CON_ID -> trozos[1]
        else -> null
      }
    if (id != null && ID.matches(id)) return id
  }
  return null
}

private val CAMINOS_CON_ID = setOf("shorts", "live", "embed", "v", "e")

private val ID_DE_LISTA = Regex("^[A-Za-z0-9_-]{10,64}$")

/**
 * El id de la lista o el álbum del primer enlace de YouTube que trae el texto, si no es el de un
 * video: «youtube.com/playlist?list=PL…», «music.youtube.com/playlist?list=OLAK5uy_…». Un video
 * dentro de una lista («watch?v=…&list=…») es ese video ([idDeVideo]). Las listas que solo ve su
 * dueño («Me gusta», «Ver más tarde») no sirven sin su cuenta: tampoco cuentan.
 */
fun listaDeYouTube(texto: String?): String? {
  if (idDeVideo(texto) != null) return null
  for (m in ENLACE.findAll(texto.orEmpty())) {
    val consulta = m.groupValues[2].substringAfter('?', "").substringBefore('#')
    val lista = consulta.split('&').firstOrNull { it.startsWith("list=") }?.substringAfter("list=") ?: continue
    if (ID_DE_LISTA.matches(lista)) return lista
  }
  return null
}

private val PREFIJO_DE_ALBUM = Regex("^(?:album|álbum|ep|single|sencillo)\\s*[-–—:]\\s*", RegexOption.IGNORE_CASE)

/** El nombre de una lista o un álbum sin lo que le pone YouTube adelante: «Album – The Last» es «The Last». */
fun nombreDeLista(nombre: String): String = PREFIJO_DE_ALBUM.replace(nombre.trim(), "").trim().ifEmpty { nombre.trim() }

/** Quién hizo un álbum que no lo dice: el artista que más se repite en sus canciones. */
fun artistaDeLasCanciones(artistas: List<String?>): String? =
  artistas.mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

/** Los álbumes de YouTube Music son listas que empiezan así. */
fun esAlbumDeYouTube(lista: String): Boolean = lista.startsWith("OLAK5uy_")

/** La dirección de la lista, la que entiende la librería que la lee. */
fun enlaceDeLista(lista: String): String = "https://www.youtube.com/playlist?list=$lista"

/** Una lista compartida que YouTube no deja ver sin la cuenta de su dueño. */
const val LISTA_QUE_NO_SE_VE = "YouTube no deja ver esa lista: es privada o ya no está. Si es tuya, ponla «No listada» o «Pública» en YouTube y compártela otra vez."

/** Debajo de una lista compartida que tiene más de las que se traen. */
fun soloLasPrimerasDeYouTube(n: Int): String = "La lista tiene más canciones: aquí están las primeras $n."

/** La dirección de siempre del video, la que entiende la librería que lo lee. */
fun enlaceDeVideo(id: String): String = "https://www.youtube.com/watch?v=$id"

private val ESPACIOS = Regex("\\s+")
/**
 * Entre el artista y la canción: un guion, una raya «|» o una «l» suelta, que algunos canales usan
 * como raya («Yeison Jimenez, Luis Alfonso l Destino Final»). Solo la minúscula: «L» puede ser algo.
 */
private val GUION = Regex("\\s+(?:[-–—|]|l)\\s+")

/** «(Video Oficial)», «[Official Music Video]», «(Lyric Video)», «(Audio)», «[4K]»… */
private val ADORNO_ENTRE_PARENTESIS =
  Regex(
    "\\s*[(\\[【][^)\\]】]*(video|vídeo|audio|letra|lyric|oficial|official|visuali[sz]er|videoclip|clip|\\bhd\\b|\\bhq\\b|\\b4k\\b)[^)\\]】]*[)\\]】]",
    RegexOption.IGNORE_CASE,
  )

/** Lo mismo pero suelto al final: «… Video Oficial», «… | Official Video». */
private val ADORNO_AL_FINAL =
  Regex(
    "\\s*[|/–—-]?\\s*((video|vídeo)\\s*(clip\\s*)?(oficial|official|musical)|(official|oficial)\\s*(music\\s*)?(video|audio|vídeo)|lyrics?\\s*video|audio\\s*oficial|con\\s*letra|letra\\s*oficial)\\s*$",
    RegexOption.IGNORE_CASE,
  )

/** Los canales que hace YouTube solo («Alzate - Topic») o de discográfica («ShakiraVEVO»). */
private val CANAL_ADORNOS = Regex("(\\s+-\\s+topic|\\s*vevo|\\s+(oficial|official)|\\s+music)$", RegexOption.IGNORE_CASE)

private val COMILLAS = Regex("^[\"“”'‘’«»]+|[\"“”'‘’«»]+$")

/**
 * El nombre y el artista de la canción, sacados del título del video y del nombre del canal.
 * «Muy Bandida - ALZATE (Video Oficial)» del canal «Alzate» → «Muy Bandida», «Alzate».
 * Si el título trae un guion, el artista es el lado que se parece al canal; si ninguno se
 * parece, el de la izquierda («Artista - Canción», que es lo más común). Sin guion, el artista
 * es el canal.
 */
fun nombreDeVideo(tituloVideo: String, canal: String?): DesdeNombre {
  var titulo = ESPACIOS.replace(tituloVideo, " ").trim()
  titulo = ADORNO_ENTRE_PARENTESIS.replace(titulo, "").trim()
  titulo = ADORNO_AL_FINAL.replace(titulo, "").trim()
  titulo = titulo.trim('-', '–', '—', '|', ' ')
  val artistaCanal = canal?.let { ESPACIOS.replace(it, " ").trim() }?.let { CANAL_ADORNOS.replace(it, "").trim() }?.takeIf { it.isNotEmpty() }
  val partes = titulo.split(GUION).map { it.trim() }.filter { it.isNotEmpty() }
  if (partes.size >= 2) {
    val primero = partes.first()
    val ultimo = partes.last()
    val (artista, cancion) =
      when {
        artistaCanal != null && seParecen(ultimo, artistaCanal) && !seParecen(primero, artistaCanal) ->
          artistaDe(ultimo, artistaCanal) to partes.dropLast(1).joinToString(" - ")
        else -> artistaDe(primero, artistaCanal) to partes.drop(1).joinToString(" - ")
      }
    return DesdeNombre(titulo = sinComillas(cancion).ifEmpty { tituloVideo.trim() }, artista = artista)
  }
  return DesdeNombre(titulo = sinComillas(titulo).ifEmpty { tituloVideo.trim() }, artista = artistaCanal)
}

/**
 * Para mostrar una canción de una mezcla o una lista (muchas son videos): sin «(Video Oficial)» ni
 * «- Video Lyric», y sin el artista cuando el título es justo «Artista - Canción» o «Canción -
 * Artista» y ese lado es el canal. Más prudente que [nombreDeVideo]: con tres partes o si ningún lado
 * es el canal, no se parte.
 */
fun tituloParaMostrar(tituloVideo: String, canal: String?): String {
  var titulo = ESPACIOS.replace(tituloVideo, " ").trim()
  titulo = ADORNO_ENTRE_PARENTESIS.replace(titulo, "").trim()
  titulo = ADORNO_AL_FINAL.replace(titulo, "").trim()
  titulo = titulo.trim('-', '–', '—', '|', ' ')
  val artistaCanal = canal?.let { ESPACIOS.replace(it, " ").trim() }?.let { CANAL_ADORNOS.replace(it, "").trim() }?.takeIf { it.isNotEmpty() }
  val partes = titulo.split(GUION).map { it.trim() }.filter { it.isNotEmpty() }
  if (artistaCanal != null && partes.size == 2) {
    val (a, b) = partes
    if (seParecen(a, artistaCanal) && !seParecen(b, artistaCanal)) titulo = b
    else if (seParecen(b, artistaCanal) && !seParecen(a, artistaCanal)) titulo = a
  }
  return sinComillas(titulo).ifEmpty { tituloVideo.trim() }
}

/** «ALZATE» y «Alzate», o «Diomedes Díaz y El Grupo…» y «Diomedes Díaz»: son el mismo. */
private fun seParecen(a: String, b: String): Boolean {
  val x = normalizar(a).replace(" ", "")
  val y = normalizar(b).replace(" ", "")
  if (x.isEmpty() || y.isEmpty()) return false
  return x == y || (minOf(x.length, y.length) >= 4 && (x.contains(y) || y.contains(x)))
}

/** Si el título lo trae en mayúsculas sostenidas y el canal es el mismo nombre, mejor el del canal. */
private fun artistaDe(delTitulo: String, canal: String?): String {
  val limpio = sinComillas(delTitulo)
  if (canal != null && limpio == limpio.uppercase() && limpio != limpio.lowercase() && seParecen(limpio, canal)) return canal
  return limpio
}

private fun sinComillas(t: String): String = COMILLAS.replace(t.trim(), "").trim()

/** El aviso mientras baja: primero busca el video, después cuenta el porcentaje. */
fun textoBajando(titulo: String?, porcentaje: Int?): String =
  when {
    titulo == null -> "Buscando el video en YouTube…"
    porcentaje == null -> "Bajando «$titulo»…"
    else -> "Bajando «$titulo»… ${porcentaje.coerceIn(0, 100)} %"
  }

/** El porcentaje de lo bajado, o null si YouTube no dijo cuánto pesa. */
fun porcentaje(bajados: Long, total: Long?): Int? =
  if (total == null || total <= 0) null else ((bajados * 100) / total).toInt().coerceIn(0, 100)

const val VIDEO_QUE_NO_SE_PUEDE = "Ese video no se puede bajar: es en vivo, privado, para niños o tiene restricciones."
const val YOUTUBE_PIDE_COMPROBAR = "YouTube pidió comprobar que no eres un robot. Prueba otra vez más tarde."

/*
 * La pausa que pide YouTube. Tonada no reintenta antes de la hora (reintentar es lo que alarga el
 * bloqueo), así que no hay botón: dice a qué hora vuelve a probar sola.
 */

/** Al pararse lo que sonaba en línea. [hora] como la dice el celular («5:32 p. m.»). */
fun avisoDePausa(hora: String?): String =
  if (hora == null) YOUTUBE_PIDE_COMPROBAR
  else "YouTube pidió una pausa por muchas canciones seguidas. Tonada vuelve a probar sola a las $hora. Lo de tu celular suena normal."

/** Lo mismo en el computador y en el iPhone, donde se vuelve a probar a mano. [hasta]: cuándo termina, si se sabe. */
fun textoDePausa(hasta: Long?): String =
  if (hasta == null) YOUTUBE_PIDE_COMPROBAR else "YouTube pidió una pausa por muchas canciones seguidas. Prueba otra vez a las ${horaDe(hasta)} Tu música suena normal."

/** En la tarjeta de bajada, mientras espera la pausa. */
fun textoEnPausa(titulo: String?, hora: String): String =
  if (titulo == null) "YouTube pidió una pausa. Tonada sigue sola a las $hora." else "YouTube pidió una pausa. «$titulo» sigue sola a las $hora."

/** Si YouTube vuelve a pedir otra pausa después de dos: ahí sí se rinde. */
const val YOUTUBE_SIGUE_EN_PAUSA = "YouTube sigue pidiendo una pausa. Prueba otra vez más tarde."

/** Debajo de «Bajando…» cuando hay red pero no llega nada: sigue sola. */
const val CONEXION_LENTA_SIGO = "La conexión está lenta, sigo intentando…"

/** Debajo de «Bajando…» mientras la guardia espera su turno. */
const val ESPERANDO_TURNO = "Espero un momento para no pedirle de más a YouTube…"

/** Hay red, pero en 2 minutos no llegó nada. */
fun muyLenta(titulo: String?): String =
  if (titulo == null) "La conexión está muy lenta: no se pudo buscar el video." else "La conexión está muy lenta y no se pudo bajar «$titulo»."
const val SE_CANCELO = "Listo, no se guardó."
const val YOUTUBE_CAMBIO = "YouTube cambió algo y esta Tonada no pudo bajarlo. Puede haber una versión nueva."

fun sinInternet(titulo: String?): String =
  if (titulo == null) "No hay internet: no se pudo buscar el video." else "Se cortó el internet y no se pudo bajar «$titulo»."
