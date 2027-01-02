import TonadaKit
import UIKit

// En Swift, solo abrir la ventana (y lo de «Compartir», en TonadaCompartir). Todo lo demás está en Kotlin, en src/.

@main
class Arranque: UIResponder, UIApplicationDelegate {}

class Ventana: UIResponder, UIWindowSceneDelegate {
  var window: UIWindow?

  func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
    guard let scene = scene as? UIWindowScene else { return }
    let ventana = UIWindow(windowScene: scene)
    ventana.rootViewController = Principal.shared.pantalla()
    ventana.makeKeyAndVisible()
    window = ventana
    llegaron(options.urlContexts)
  }

  func scene(_ scene: UIScene, openURLContexts contextos: Set<UIOpenURLContext>) {
    llegaron(contextos)
  }

  private func llegaron(_ contextos: Set<UIOpenURLContext>) {
    contextos.forEach { Principal.shared.llego(url: $0.url) }
  }
}
