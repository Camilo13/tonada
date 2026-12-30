package io.github.camilo13.tonada.cuenta

import io.github.camilo13.tonada.datos.EstadoEnCuenta
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class SincronizadorTest {
  private val reloj = Reloj()
  private val almacen = AlmacenDeMentira()
  private val aparatos = mutableListOf<AparatoDeMentira>()

  private fun aparato(nombre: String) = AparatoDeMentira(nombre, almacen, reloj).also { aparatos += it }

  private val celular = aparato("celular")
  private val computador = aparato("computador")

  @AfterTest fun cerrar() = aparatos.forEach { it.cerrar() }

  private suspend fun AparatoDeMentira.listas() = biblioteca.vista.first { it != null }!!.let { dao.listas().associate { l -> l.nombre to titulosDe(l.id) } }

  private suspend fun AparatoDeMentira.titulosDe(lista: String): List<String> {
    val titulos = biblioteca.cancionesAhora().associate { it.id to it.titulo }
    return dao.puestos().filter { it.listaId == lista }.map { titulos.getValue(it.cancionId) }
  }

  /** ♥ y conteos por la vista, que llega un instante después de la base. */
  private suspend fun AparatoDeMentira.corazon(titulo: String) {
    val c = cancion(titulo)
    biblioteca.vista.first { it?.cancion(c.id)?.favorita == c.favorita }
    biblioteca.alternarFavorita(c.id)
  }

  @Test
  fun `lo que baja en un aparato aparece en el otro con su corazon y su lista`() = runBlocking {
    celular.poner("Celos")
    celular.poner("Carmín")
    celular.poner("nota de voz", carpeta = "/musica/WhatsApp")
    celular.corazon("Celos")
    val viaje = celular.biblioteca.crearLista("Viaje")
    celular.biblioteca.agregarALista(viaje.id, listOf(celular.cancion("Carmín").id, celular.cancion("nota de voz").id, celular.cancion("Celos").id))
    celular.biblioteca.registrarReproduccion(celular.cancion("Celos").id)
    celular.sincronizar()

    val b = computador.sincronizar()
    assertEquals(setOf("Celos", "Carmín"), computador.canciones())
    assertEquals(Balance(2, almacen.canciones.sumOf { it.g.tamano }, 0, 0, listOf("celular", "computador")), b)
    val celos = computador.cancion("Celos")
    assertTrue(celos.favorita && celos.disponible)
    assertEquals(1, celos.reproducciones)
    assertEquals(mapOf("Viaje" to listOf("Carmín", "Celos")), computador.listas())

    // Lo del computador vuelve al celular, y la que es solo del celular sigue en su lista.
    computador.corazon("Celos")
    computador.corazon("Carmín")
    computador.biblioteca.registrarReproduccion(celos.id)
    computador.biblioteca.renombrarLista(viaje.id, "Carretera")
    computador.sincronizar()
    celular.sincronizar()
    assertFalse(celular.cancion("Celos").favorita)
    assertTrue(celular.cancion("Carmín").favorita)
    assertEquals(2, celular.cancion("Celos").reproducciones)
    assertEquals(mapOf("Carretera" to listOf("Carmín", "nota de voz", "Celos")), celular.listas())

    // Sacar una de la lista, o borrar la lista, también llega al otro.
    celular.biblioteca.quitarDeLista(viaje.id, celular.cancion("Carmín").id)
    celular.sincronizar()
    computador.sincronizar()
    assertEquals(mapOf("Carretera" to listOf("Celos")), computador.listas())
    computador.biblioteca.eliminarLista(viaje.id)
    computador.sincronizar()
    celular.sincronizar()
    computador.sincronizar()
    assertEquals(emptyMap(), celular.listas())
    assertEquals(emptyMap(), computador.listas())
  }

  @Test
  fun `sincronizar otra vez no escribe nada`() = runBlocking {
    celular.poner("Celos")
    celular.sincronizar()
    computador.sincronizar()
    celular.sincronizar()
    val antes = almacen.cambios
    repeat(3) {
      celular.sincronizar()
      computador.sincronizar()
    }
    assertEquals(antes, almacen.cambios)
  }

  @Test
  fun `el mismo archivo en los dos no se sube dos veces ni se duplica`() = runBlocking {
    celular.poner("Celos.opus", "la misma")
    computador.poner("Celos (1).opus", "la misma")
    computador.corazon("Celos (1).opus")
    val lista = computador.biblioteca.crearLista("Mías")
    val idDeAntes = computador.cancion("Celos (1).opus").id
    computador.biblioteca.agregarALista(lista.id, listOf(idDeAntes))
    celular.sincronizar()
    computador.sincronizar()
    celular.sincronizar()
    assertEquals(1, almacen.canciones.size)
    assertEquals(1, computador.biblioteca.cancionesAhora().size)
    assertEquals(1, celular.biblioteca.cancionesAhora().size)
    assertEquals(celular.biblioteca.cancionesAhora().single().id, computador.biblioteca.cancionesAhora().single().id)
    assertTrue(celular.biblioteca.cancionesAhora().single().favorita)
    assertEquals(mapOf("Mías" to listOf("Celos.opus")), celular.listas())
    // La que estaba sonando se sigue encontrando por el id de antes.
    computador.biblioteca.vista.first { it?.cancion(idDeAntes) != null }
    Unit
  }

  @Test
  fun `dos copias en el mismo aparato suben una sola vez y las dos siguen ahi`() = runBlocking {
    celular.poner("Celos", "la misma")
    celular.poner("Celos (1)", "la misma")
    val ids = celular.biblioteca.cancionesAhora().map { it.id }.toSet()
    repeat(3) {
      celular.sincronizar()
      celular.biblioteca.sincronizar()
    }
    assertEquals(ids, celular.biblioteca.cancionesAhora().map { it.id }.toSet())
    assertEquals(1, almacen.canciones.size)
    assertEquals(setOf("Celos", "Celos (1)"), celular.canciones())
    assertEquals(2, celular.biblioteca.cancionesAhora().size)
  }

  @Test
  fun `borrar en un aparato no la borra en los demas ni vuelve sola`() = runBlocking {
    celular.poner("Celos")
    celular.sincronizar()
    computador.sincronizar()
    computador.borrar("Celos")
    assertEquals(1, computador.sincronizar().porBajar)
    celular.sincronizar()
    assertEquals(emptySet(), computador.canciones())
    assertEquals(setOf("Celos"), celular.canciones())
    assertEquals(1, almacen.canciones.size)
    // «Traerlas de nuevo».
    computador.dao.volverATraer()
    assertEquals(0, computador.sincronizar().porBajar)
    assertEquals(setOf("Celos"), computador.canciones())
  }

  @Test
  fun `quitarla de la cuenta no la borra de ningun aparato y no vuelve sola`() = runBlocking {
    celular.poner("Celos")
    celular.sincronizar()
    computador.sincronizar()
    celular.quitarDeLaCuenta("Celos")
    celular.sincronizar()
    assertEquals(0, almacen.canciones.size)
    repeat(2) {
      computador.sincronizar()
      celular.sincronizar()
    }
    assertEquals(0, almacen.canciones.size)
    assertEquals(setOf("Celos"), celular.canciones())
    assertEquals(setOf("Celos"), computador.canciones())
    // Uno nuevo que tiene el mismo archivo tampoco la devuelve.
    val iphone = aparato("iphone")
    iphone.poner("Celos.m4a", "Celos")
    iphone.sincronizar()
    assertEquals(0, almacen.canciones.size)

    // Pedirla sí: sale de la papelera, sin subir otra vez.
    computador.volverASubir("Celos")
    computador.sincronizar()
    celular.sincronizar()
    computador.sincronizar()
    assertEquals(1, almacen.canciones.size)
    assertEquals(1, almacen.archivos.values.count { it.g.clase == Clase.CANCION })
    assertEquals(EstadoEnCuenta.EN_LA_CUENTA, celular.dao.enCuenta().single().estado)
  }

  @Test
  fun `la que se bota desde la pagina de Drive tambien se quita`() = runBlocking {
    celular.poner("Celos")
    celular.sincronizar()
    computador.sincronizar()
    almacen.quitar(almacen.canciones.single().g)
    computador.sincronizar()
    celular.sincronizar()
    assertEquals(0, almacen.canciones.size)
    assertEquals(setOf("Celos"), celular.canciones())
    // Si desapareció sin pasar por la papelera, no fue la persona: se vuelve a subir.
    celular.poner("Carmín")
    celular.sincronizar()
    almacen.archivos.remove(almacen.canciones.single().g.ref)
    celular.sincronizar()
    assertEquals(1, almacen.canciones.size)
  }

  @Test
  fun `si los dos suben la misma a la vez queda una`() = runBlocking {
    celular.poner("Celos")
    computador.poner("Celos")
    // El computador listó antes de que el celular terminara.
    celular.sincronizar()
    val g = almacen.canciones.single().g
    almacen.archivos["r0"] = AlmacenDeMentira.Archivo(g.copy(ref = "r0"), almacen.canciones.single().contenido)
    computador.sincronizar()
    celular.sincronizar()
    assertEquals(1, almacen.canciones.size)
  }

  @Test
  fun `si se corta a la mitad sigue desde donde iba`() = runBlocking {
    celular.poner("Celos", "0123456789".repeat(100))
    celular.sincronizar()
    almacen.cortarALaMitad = true
    assertEquals(Motivo.SIN_INTERNET, assertFailsWith<FallaDeCuenta> { computador.sincronizar() }.motivo)
    assertEquals(emptySet(), computador.canciones())
    almacen.cortarALaMitad = false
    computador.sincronizar()
    val c = computador.cancion("Celos")
    assertEquals(1000, c.tamano)
    assertEquals("0123456789".repeat(100), computador.abrir(c)!!.let { okio.Buffer().apply { writeAll(it) }.readUtf8() })
  }

  @Test
  fun `sin espacio no baja y lo dice`() = runBlocking {
    celular.poner("Celos")
    celular.sincronizar()
    computador.libres = 1
    assertEquals(Motivo.APARATO_LLENO, assertFailsWith<FallaDeCuenta> { computador.sincronizar() }.motivo)
    computador.reglas = ReglasDeCuenta(bajarSola = false)
    assertEquals(1, computador.sincronizar().porBajar)
  }

  @Test
  fun `al salir de la cuenta queda la musica de aqui con lo suyo`() = runBlocking {
    celular.poner("Celos")
    celular.biblioteca.registrarReproduccion(celular.cancion("Celos").id)
    computador.poner("Carmín")
    celular.sincronizar()
    computador.reglas = ReglasDeCuenta(bajarSola = false)
    computador.sincronizar()
    computador.corazon("Carmín")
    computador.dao.olvidar()
    assertEquals(listOf("Carmín"), computador.biblioteca.cancionesAhora().map { it.titulo })
    assertTrue(computador.cancion("Carmín").favorita)
    // Y si vuelve a entrar, todo vuelve.
    computador.reglas = ReglasDeCuenta()
    computador.sincronizar()
    assertEquals(setOf("Celos", "Carmín"), computador.canciones())
    assertEquals(1, computador.cancion("Celos").reproducciones)
  }

  @Test
  fun `el nombre que viene de Drive no se sale de la carpeta`() {
    assertEquals("_.._etc_passwd.mp3", nombreSeguro("../../etc/passwd.mp3".replaceFirst("..", "")))
    assertEquals("_etc_passwd", nombreSeguro("../etc/passwd"))
    assertEquals("¿Qué_ (en vivo) _ 1.opus", nombreSeguro("¿Qué? (en vivo) : 1.opus"))
    assertEquals("Canción", nombreSeguro(" . "))
    assertEquals("Los 5.45 minutos", nombreSeguro("Los 5.45 minutos"))
    val largo = nombreSeguro("ñ".repeat(300) + ".opus")
    assertTrue(largo.endsWith(".opus") && largo.encodeToByteArray().size <= 210)
  }

  /** Tres aparatos haciendo de todo con un internet pésimo: al final los tres tienen lo mismo. */
  @Test
  fun `con cualquier desorden terminan de acuerdo`() = runBlocking {
    repeat(12) { semilla ->
      val r = Random(semilla)
      val nube = AlmacenDeMentira()
      val tres = List(3) { AparatoDeMentira("a$it", nube, reloj) }
      try {
        tres.forEach { it.sincronizar() }
        repeat(60) {
          val a = tres.random(r)
          val todas = a.biblioteca.cancionesAhora()
          val disponibles = todas.filter { it.disponible }
          val una = disponibles.randomOrNull(r)
          val listas = a.dao.listas()
          when (r.nextInt(12)) {
            0, 1 -> a.poner("c${r.nextInt(12)}", "contenido ${r.nextInt(9)}")
            2 -> una?.let { a.corazon(it.titulo) }
            3 -> una?.let { a.biblioteca.registrarReproduccion(it.id) }
            4 -> una?.let { a.biblioteca.editarCancion(it.id, "${it.titulo}'", "Y", null) }
            5 -> a.biblioteca.crearLista("l${r.nextInt(100)}")
            6 -> if (una != null && listas.isNotEmpty()) a.biblioteca.agregarALista(listas.random(r).id, listOf(una.id))
            7 -> listas.randomOrNull(r)?.let { l -> a.dao.puestos().firstOrNull { it.listaId == l.id }?.let { p -> a.biblioteca.quitarDeLista(l.id, p.cancionId) } }
            8 -> if (r.nextInt(3) == 0) listas.randomOrNull(r)?.let { a.biblioteca.eliminarLista(it.id) } else una?.let { a.borrar(it.nombreArchivo) }
            9 -> una?.let { a.quitarDeLaCuenta(it.titulo) }
            else -> a.insistir(nube) { r.nextInt(1, 12) }
          }
        }
        repeat(3) { tres.forEach { a -> a.insistir(nube) { r.nextInt(3, 30) } } }
        val cambios = nube.cambios
        tres.forEach { it.sincronizar() }
        assertEquals(cambios, nube.cambios, "sigue escribiendo, semilla $semilla")
        val cuadernos = tres.map { a -> a.dao.juntar(a.nombre, emptyList()) }
        // Cada uno sabe lo mismo de las canciones que comparten.
        for (otro in cuadernos.drop(1)) for ((id, c) in cuadernos[0].canciones) otro.canciones[id]?.let { d ->
          assertEquals(c.copy(titulo = "", artista = "", album = null, agregada = 0, editada = false, nombreEn = 0), d.copy(titulo = "", artista = "", album = null, agregada = 0, editada = false, nombreEn = 0), "semilla $semilla")
          if (c.editada) assertEquals(c.titulo, d.titulo, "semilla $semilla")
        }
        val enLaCuenta = nube.canciones.map { it.g.huella }
        assertEquals(enLaCuenta.toSet().size, enLaCuenta.size, "repetidas en la cuenta, semilla $semilla")
        // Las mismas listas, con las mismas canciones de la cuenta y en el mismo orden.
        val vivas = cuadernos.map { it.canciones.keys }.reduce { x, y -> x intersect y }
        val listas = cuadernos.map { c -> c.listas.filterValues { !it.borrada }.mapValues { (_, l) -> l.nombre to l.enOrden().map { it.first }.filter { it in vivas } } }
        assertEquals(1, listas.toSet().size, "listas distintas, semilla $semilla: $listas")
        // Y a ninguno le falta nada que no haya borrado él mismo.
        tres.forEach { assertEquals(0, it.dao.enCuenta().count { e -> e.estado == EstadoEnCuenta.POR_SUBIR }) }
      } finally {
        tres.forEach { it.cerrar() }
      }
    }
  }
}
