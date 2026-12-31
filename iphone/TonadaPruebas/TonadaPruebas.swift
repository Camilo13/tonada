import XCTest

/// La app de verdad en el simulador, con la música que deja preparada .github/workflows/iphone.yml:
/// cinco tonos de 2 segundos.
final class TonadaPruebas: XCTestCase {
  private let app = XCUIApplication()

  override func setUp() {
    continueAfterFailure = false
    app.launch()
  }

  func testSuenaYSigueConLaAppEscondida() {
    XCTAssert(ver("Agregadas hace poco").waitForExistence(timeout: 60))
    foto("1-inicio")
    ver("Biblioteca").tap()
    ver("Canciones").tap()
    XCTAssert(ver("Llorando se fue").waitForExistence(timeout: 10))
    foto("2-canciones")
    ver("El campanero").tap()
    // En Buscar no hay canciones: el nombre que se ve es el de la que suena.
    ver("Buscar").tap()
    XCTAssert(ver("Pausa").waitForExistence(timeout: 5))
    foto("3-sonando")
    XCUIDevice.shared.press(.home)
    sleep(5)
    app.activate()
    sleep(1)
    foto("4-al-volver")
    XCTAssertFalse(ver("El campanero").exists, "No siguió con la otra")
  }

  func testElReproductorGrandeYLosAjustes() {
    XCTAssert(ver("Agregadas hace poco").waitForExistence(timeout: 60))
    ver("El campanero").tap()
    XCTAssert(ver("Abrir el reproductor").waitForExistence(timeout: 5) || ver("Pausa").exists)
    app.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.865)).tap()
    XCTAssert(ver("Cerrar el reproductor").waitForExistence(timeout: 5))
    foto("5-reproductor")
    ver("Cerrar el reproductor").tap()
    ver("Ajustes").tap()
    XCTAssert(ver("Tu cuenta").waitForExistence(timeout: 5))
    foto("6-ajustes")
    app.swipeUp()
    app.swipeUp()
    sleep(1)
    foto("7-ajustes-abajo")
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
