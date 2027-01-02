import XCTest

/// La app de verdad en el simulador, con la música que deja preparada .github/workflows/iphone.yml:
/// cuatro tonos que suenan parecido y uno en .opus.
final class TonadaPruebas: XCTestCase {
  private let app = XCUIApplication()

  override func setUp() {
    continueAfterFailure = false
    app.launch()
  }

  func testSigueConLaOtraAunqueLaAppEsteEscondida() {
    XCTAssert(ver("Ajustes").waitForExistence(timeout: 60))
    foto("1-inicio")
    ver("Biblioteca").tap()
    ver("Canciones").tap()
    XCTAssert(ver("Llorando se fue").waitForExistence(timeout: 10))
    foto("2-canciones")
    // Dura 12 segundos y le sigue una de un minuto. En Buscar no hay canciones: el nombre es el de la que suena.
    ver("Llorando se fue").tap()
    ver("Buscar").tap()
    XCTAssert(ver("Pausa").waitForExistence(timeout: 5))
    XCTAssert(ver("Llorando se fue").exists)
    foto("3-sonando")
    XCUIDevice.shared.press(.home)
    sleep(12)
    app.activate()
    // Si el iPhone la hubiera dormido, todavía le faltaría a la primera.
    XCTAssert(ver("Lloró mi corazón").waitForExistence(timeout: 2), "No siguió con la otra")
    XCTAssert(ver("Pausa").exists, "Se quedó callada")
    foto("4-al-volver")
    // Con la pantalla bloqueada: solo la foto.
    XCUIDevice.shared.perform(NSSelectorFromString("pressLockButton"))
    sleep(2)
    XCUIDevice.shared.press(.home)
    sleep(2)
    foto("5-bloqueado")
  }

  func testUnOpusElReproductorGrandeYLosAjustes() {
    XCTAssert(ver("Ajustes").waitForExistence(timeout: 60))
    ver("Biblioteca").tap()
    ver("Canciones").tap()
    ver("Canción").tap()
    XCTAssertFalse(ver("«Canción» no se puede reproducir.").waitForExistence(timeout: 1.5), "El .opus no suena")
    ver("Lloró mi corazón").tap()
    app.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.835)).tap()
    XCTAssert(ver("Cerrar el reproductor").waitForExistence(timeout: 5))
    foto("6-reproductor")
    ver("Cerrar el reproductor").tap()
    ver("Inicio").tap()
    ver("Ajustes").tap()
    XCTAssert(ver("Tu cuenta").waitForExistence(timeout: 5))
    foto("7-ajustes")
  }

  /// Una página de YouTube en Safari, «Compartir» y Tonada: se abre con el enlace en Buscar.
  func testCompartirDesdeSafari() throws {
    guard #available(iOS 16.4, *) else { throw XCTSkip("Este iPhone no deja abrirle una página a Safari") }
    let safari = XCUIApplication(bundleIdentifier: "com.apple.mobilesafari")
    safari.open(URL(string: "https://www.youtube.com/watch?v=dQw4w9WgXcQ")!)
    sleep(8)
    foto("20-safari")
    let compartir = safari.buttons.matching(NSPredicate(format: "identifier == 'ShareButton' OR label IN %@", ["Share", "Compartir"])).firstMatch
    if !compartir.exists {
      // Desde iOS 26 está en el menú de los tres puntos.
      safari.buttons.matching(NSPredicate(format: "identifier CONTAINS 'More' OR label IN %@", ["More", "Más"])).firstMatch.tap()
      sleep(1)
    }
    XCTAssert(compartir.waitForExistence(timeout: 5), safari.debugDescription)
    compartir.tap()
    let tonada = safari.descendants(matching: .any).matching(NSPredicate(format: "label == 'Tonada'")).firstMatch
    XCTAssert(tonada.waitForExistence(timeout: 10), safari.debugDescription)
    foto("21-compartir")
    tonada.tap()
    XCTAssert(app.wait(for: .runningForeground, timeout: 15), "No abrió Tonada: \(safari.debugDescription)")
    XCTAssert(ver("Video de YouTube").waitForExistence(timeout: 10), "No abrió el enlace")
    sleep(2)
    foto("22-llego-a-tonada")
  }

  /// Las mezclas y Explorar con YouTube de verdad. A las máquinas de GitHub no siempre les contesta: solo si se pide.
  func testElInicioConInternet() throws {
    try XCTSkipUnless(ProcessInfo.processInfo.environment["TONADA_EN_VIVO"] == "1")
    let hay = ver("Tus mezclas").waitForExistence(timeout: 60)
    sleep(5)
    foto("23-mezclas")
    XCTAssert(hay, "No armó las mezclas")
    for _ in 1...8 where !ver("Cumbia").exists { app.swipeUp() }
    app.swipeUp()
    sleep(3)
    foto("24-explorar")
    ver("Cumbia").tap()
    XCTAssert(ver("Listas de la gente").waitForExistence(timeout: 30), "No abrió Cumbia")
    sleep(4)
    foto("25-cumbia")
  }

  /// Con una clave inventada Google no deja entrar, pero se ve que abre su página y que uno se puede arrepentir.
  func testEntrarConGoogleYArrepentirse() {
    XCTAssert(ver("Ajustes").waitForExistence(timeout: 60))
    ver("Ajustes").tap()
    // Que termine de entrar la pantalla: mientras se mueve no siente los toques.
    sleep(2)
    ver("Entrar con Google").tap()
    let cerrar = app.buttons.matching(NSPredicate(format: "label IN %@", ["Listo", "Cerrar", "OK", "Done", "Close"])).firstMatch
    XCTAssert(cerrar.waitForExistence(timeout: 20), "No abrió Safari")
    sleep(5)
    foto("8-google")
    // Por el punto de la pantalla, como un dedo: a Safari a pantalla completa, que es otro programa, no le llega cerrar.tap()
    // en iOS 26. Le pasa igual a una app vacía de Apple.
    let x = cerrar.frame
    app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: x.midX, dy: x.midY)).tap()
    XCTAssert(ver("No se dio el permiso.").waitForExistence(timeout: 10), "No se cerró")
    XCTAssert(ver("Entrar con Google").exists)
    foto("9-se-arrepintio")
  }

  /// Con YouTube de verdad, solo si se pide al lanzar el flujo: YouTube no siempre le contesta a un Mac de GitHub.
  func testBuscarYOirDeInternet() throws {
    try XCTSkipUnless(ProcessInfo.processInfo.environment["TONADA_EN_VIVO"] == "1")
    XCTAssert(ver("Buscar").waitForExistence(timeout: 60))
    ver("Buscar").tap()
    sleep(2)
    foto("10-buscar")
    app.coordinate(withNormalizedOffset: CGVector(dx: 0.4, dy: 0.16)).tap()
    sleep(2)
    // Con un enlace: es de los pocos videos que YouTube les suelta a las máquinas de GitHub.
    app.typeText("https://youtu.be/dQw4w9WgXcQ\n")
    XCTAssert(ver("Escuchar").waitForExistence(timeout: 20), "No entendió el enlace")
    sleep(2)
    foto("11-un-enlace")
    ver("Escuchar").tap()
    // El botón dice «Pausa» desde que se toca; si no pudo sonar, a los 20 segundos ya volvió a «Reproducir».
    sleep(20)
    foto("12-suena-de-internet")
    XCTAssert(ver("Pausa").exists, "No suena")
    app.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.835)).tap()
    XCTAssert(ver("Cerrar el reproductor").waitForExistence(timeout: 5))
    sleep(1)
    foto("13-antes-de-esconderla")
    // Escondida sigue sonando: el reloj avanza lo que estuvo escondida.
    let antes = reloj()
    XCUIDevice.shared.press(.home)
    sleep(25)
    app.activate()
    sleep(2)
    foto("14-al-volver")
    // En el reproductor grande el botón se llama «Pausar».
    XCTAssert(ver("Pausar").exists, "Se quedó callada")
    XCTAssertGreaterThan(reloj() - antes, 20, "No sonó mientras estaba escondida")
  }

  /// Buscar, y una de las que YouTube no les suelta a las máquinas de GitHub: en la foto tiene que salir el aviso de
  /// la pausa, sin saltar a la siguiente. No se exige, porque depende de YouTube.
  func testSiYouTubePideComprobar() throws {
    try XCTSkipUnless(ProcessInfo.processInfo.environment["TONADA_EN_VIVO"] == "1")
    XCTAssert(ver("Buscar").waitForExistence(timeout: 60))
    ver("Buscar").tap()
    sleep(2)
    app.coordinate(withNormalizedOffset: CGVector(dx: 0.4, dy: 0.16)).tap()
    sleep(2)
    app.typeText("los kjarkas llorando se fue\n")
    XCTAssert(ver("Videos y mixes").waitForExistence(timeout: 20), "No buscó")
    sleep(4)
    foto("15-en-internet")
    app.coordinate(withNormalizedOffset: CGVector(dx: 0.35, dy: 0.505)).tap()
    for cuantos in 1...3 {
      sleep(4)
      foto("16-la-pausa-\(cuantos)")
    }
  }

  /// Por dónde va la que suena, en segundos: el primer «0:18» del reproductor grande; el otro es cuánto dura.
  private func reloj() -> Int {
    let va = app.descendants(matching: .any).matching(NSPredicate(format: "label MATCHES %@", "[0-9]+:[0-9]{2}")).firstMatch.label
    let partes = va.split(separator: ":").compactMap { Int($0) }
    return partes.count == 2 ? partes[0] * 60 + partes[1] : -1
  }

  private func ver(_ texto: String) -> XCUIElement {
    app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", texto)).firstMatch
  }

  private func foto(_ nombre: String) {
    let a = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
    a.name = nombre
    a.lifetime = .keepAlways
    add(a)
  }
}
