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
    ver("Entrar con Google").tap()
    let cerrar = app.buttons.matching(NSPredicate(format: "label IN %@", ["Listo", "Cerrar", "OK", "Done", "Close"])).firstMatch
    XCTAssert(cerrar.waitForExistence(timeout: 20), "No abrió Safari")
    sleep(5)
    foto("8-google")
    // Safari es otro programa y no siempre siente el primer toque: se cuenta cuántos hicieron falta.
    var toques = 0
    repeat {
      cerrar.tap()
      toques += 1
    } while !ver("No se dio el permiso.").waitForExistence(timeout: 8) && cerrar.exists && toques < 4
    print("Toques para cerrar Safari: \(toques)")
    XCTAssert(ver("No se dio el permiso.").exists, "Safari no se cerró con \(toques) toques")
    XCTAssert(ver("Entrar con Google").exists)
    foto("9-se-arrepintio")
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
