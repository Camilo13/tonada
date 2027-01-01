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
    XCTAssert(ver("Agregadas hace poco").waitForExistence(timeout: 60))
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
    XCTAssert(ver("Agregadas hace poco").waitForExistence(timeout: 60))
    ver("Canción").tap()
    XCTAssertFalse(ver("«Canción» no se puede reproducir.").waitForExistence(timeout: 1.5), "El .opus no suena")
    ver("Biblioteca").tap()
    ver("Canciones").tap()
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
    // Una que se pueda ver en el país de los Mac de GitHub: las de Los Kjarkas no.
    app.typeText("rick astley never gonna\n")
    XCTAssert(ver("Videos y mixes").waitForExistence(timeout: 20), "No buscó")
    XCTAssert(ver("Never Gonna Give You Up").waitForExistence(timeout: 20), "No la encontró")
    sleep(4)
    foto("11-en-internet")
    ver("Never Gonna Give You Up").tap()
    sleep(15)
    foto("12-suena-de-internet")
    XCTAssert(ver("Pausa").exists, "No suena")
    app.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.835)).tap()
    XCTAssert(ver("Cerrar el reproductor").waitForExistence(timeout: 5))
    sleep(1)
    foto("13-antes-de-esconderla")
    // Escondida sigue sonando: en las dos fotos se ve cuánto avanzó el reloj.
    XCUIDevice.shared.press(.home)
    sleep(25)
    app.activate()
    sleep(2)
    foto("14-al-volver")
    XCTAssert(ver("Pausa").exists, "Se quedó callada")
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
