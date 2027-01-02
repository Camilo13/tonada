import UIKit
import UniformTypeIdentifiers

/// «Compartir» → Tonada, desde YouTube, Spotify o Safari: le pasa el enlace a la app y se quita.
/// Para Apple es un programa aparte y con poca memoria: por eso va sin Kotlin. Cuáles enlaces sirven lo sabe la app.
class Compartir: UIViewController {
  private let aviso = UILabel()
  private let listo = UIButton(type: .system)
  private var empezo = false
  private var termino = false

  override func viewDidLoad() {
    super.viewDidLoad()
    overrideUserInterfaceStyle = .dark
    view.backgroundColor = UIColor(red: 15 / 255, green: 17 / 255, blue: 21 / 255, alpha: 1)
    aviso.text = "Abriendo Tonada…"
    aviso.font = .preferredFont(forTextStyle: .body)
    aviso.textAlignment = .center
    aviso.numberOfLines = 0
    listo.setTitle("Listo", for: .normal)
    listo.titleLabel?.font = .preferredFont(forTextStyle: .headline)
    listo.isHidden = true
    listo.addTarget(self, action: #selector(cerrar), for: .touchUpInside)
    let todo = UIStackView(arrangedSubviews: [aviso, listo])
    todo.axis = .vertical
    todo.spacing = 24
    todo.translatesAutoresizingMaskIntoConstraints = false
    view.addSubview(todo)
    NSLayoutConstraint.activate([
      todo.centerYAnchor.constraint(equalTo: view.centerYAnchor),
      todo.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 32),
      todo.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -32),
    ])
  }

  // Antes de verse no hay a quién pedirle que abra la app.
  override func viewDidAppear(_ animated: Bool) {
    super.viewDidAppear(animated)
    if empezo { return }
    empezo = true
    Task { @MainActor in pasar(await loCompartido()) }
  }

  /// El enlace, el texto o los dos: cada app manda lo suyo.
  private func loCompartido() async -> String {
    let adjuntos = (extensionContext?.inputItems as? [NSExtensionItem] ?? []).flatMap { $0.attachments ?? [] }
    var textos: [String] = []
    for a in adjuntos {
      for tipo in [UTType.url.identifier, UTType.plainText.identifier] where a.hasItemConformingToTypeIdentifier(tipo) {
        let dato = try? await a.loadItem(forTypeIdentifier: tipo)
        if let enlace = dato as? URL, !enlace.isFileURL { textos.append(enlace.absoluteString) }
        if let texto = dato as? String { textos.append(texto) }
      }
    }
    return String(textos.joined(separator: " ").prefix(4000))
  }

  private func pasar(_ texto: String) {
    var direccion = URLComponents()
    direccion.scheme = "tonada"
    direccion.host = "enlace"
    direccion.queryItems = [URLQueryItem(name: "texto", value: texto)]
    // Apple no da una forma directa de abrir la app desde aquí. Esta sirve, pero en algunos iPhone no: entonces queda copiado.
    var quien: UIResponder? = self
    while let q = quien, !(q is UIApplication) { quien = q.next }
    guard let sistema = quien as? UIApplication, let url = direccion.url else { return noAbrio(texto) }
    sistema.open(url, options: [:]) { abrio in
      if abrio { self.cerrar() } else { self.noAbrio(texto) }
    }
    DispatchQueue.main.asyncAfter(deadline: .now() + 4) { self.noAbrio(texto) }
  }

  private func noAbrio(_ texto: String) {
    if termino { return }
    termino = true
    UIPasteboard.general.string = texto
    aviso.text = "El iPhone no dejó abrir Tonada desde aquí. El enlace quedó copiado: abre Tonada y pégalo en Buscar."
    listo.isHidden = false
  }

  @objc private func cerrar() {
    termino = true
    extensionContext?.completeRequest(returningItems: nil)
  }
}
