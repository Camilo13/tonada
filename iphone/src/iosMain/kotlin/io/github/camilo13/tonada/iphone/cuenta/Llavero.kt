package io.github.camilo13.tonada.iphone.cuenta

import io.github.camilo13.tonada.cuenta.Caja
import io.github.camilo13.tonada.iphone.enBytes
import io.github.camilo13.tonada.iphone.enNSData
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.IOException
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/** El llavero del iPhone: cifrado, solo para Tonada, y no pasa a otro iPhone con la copia de seguridad. */
@OptIn(ExperimentalForeignApi::class)
class Llavero(private val cual: String) : Caja {
  override suspend fun leer(): String? =
    withContext(Dispatchers.IO) {
      memScoped {
        val hallado = alloc<CFTypeRefVar>()
        val como =
          conLaMia { d ->
            CFDictionaryAddValue(d, kSecReturnData, kCFBooleanTrue)
            CFDictionaryAddValue(d, kSecMatchLimit, kSecMatchLimitOne)
            SecItemCopyMatching(d, hallado.ptr)
          }
        // Sin la llave, es como no haber entrado: se puede volver a entrar.
        if (como == errSecSuccess) (CFBridgingRelease(hallado.value) as? NSData)?.enBytes()?.decodeToString() else null
      }
    }

  override suspend fun guardar(secreto: String) {
    vaciar()
    withContext(Dispatchers.IO) {
      val como =
        conLaMia { d ->
          CFDictionaryAddValue(d, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
          conCF(secreto.encodeToByteArray().enNSData()) { CFDictionaryAddValue(d, kSecValueData, it) }
          SecItemAdd(d, null)
        }
      if (como != errSecSuccess) throw IOException("El llavero dijo $como")
    }
  }

  override suspend fun vaciar() =
    withContext(Dispatchers.IO) {
      val como = conLaMia { SecItemDelete(it) }
      if (como != errSecSuccess && como != errSecItemNotFound) throw IOException("El llavero dijo $como")
    }

  /** Lo que dice de cuál cosa del llavero se habla. */
  private fun <T> conLaMia(que: (CFMutableDictionaryRef?) -> T): T {
    val d = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
    try {
      CFDictionaryAddValue(d, kSecClass, kSecClassGenericPassword)
      conCF("Tonada") { CFDictionaryAddValue(d, kSecAttrService, it) }
      conCF(cual) { CFDictionaryAddValue(d, kSecAttrAccount, it) }
      return que(d)
    } finally {
      CFRelease(d)
    }
  }

  private fun conCF(cosa: Any, que: (CFTypeRef?) -> Unit) {
    val r = CFBridgingRetain(cosa)
    que(r)
    CFRelease(r)
  }
}
