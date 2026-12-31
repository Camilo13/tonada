package io.github.camilo13.tonada.iphone.sistema

import platform.Foundation.NSURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeAudio
import platform.darwin.NSObject

/** La ventana de Archivos, para elegir audios. El iPhone entrega copias: [alElegir] las puede borrar. */
class ElegirAudios(private val alElegir: (List<NSURL>) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
  fun abrir(encimaDe: UIViewController) {
    val ventana = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeAudio), asCopy = true)
    ventana.allowsMultipleSelection = true
    ventana.delegate = this
    encimaDe.presentViewController(ventana, animated = true, completion = null)
  }

  override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) = alElegir(didPickDocumentsAtURLs.filterIsInstance<NSURL>())
}
