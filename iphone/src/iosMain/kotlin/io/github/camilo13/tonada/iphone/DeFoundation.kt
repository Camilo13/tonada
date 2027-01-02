package io.github.camilo13.tonada.iphone

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.Foundation.NSURLComponents
import platform.Foundation.NSURLQueryItem
import platform.Foundation.dataWithBytes

// Pasar de lo de Apple a lo de Kotlin, y al revés.

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.enBytes(): ByteArray = bytes?.readBytes(length.toInt()) ?: ByteArray(0)

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun ByteArray.enNSData(): NSData = if (isEmpty()) NSData() else usePinned { NSData.dataWithBytes(it.addressOf(0), size.toULong()) }

internal val Path.url: NSURL
  get() = NSURL.fileURLWithPath(toString())

internal val NSURL.ruta: Path?
  get() = path?.toPath()

/** Lo que trae `tonada://enlace?texto=…`. */
internal fun NSURL.textoCompartido(): String? =
  NSURLComponents.componentsWithURL(this, resolvingAgainstBaseURL = false)?.queryItems?.filterIsInstance<NSURLQueryItem>()?.firstOrNull { it.name == "texto" }?.value

/** Lo de Apple que avisa el error por un hueco: aquí, `IOException`. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun <T> oFalla(que: (CPointer<ObjCObjectVar<NSError?>>) -> T): T = memScoped {
  val error = alloc<ObjCObjectVar<NSError?>>()
  val r = que(error.ptr)
  error.value?.let { throw IOException(it.localizedDescription) }
  r
}
