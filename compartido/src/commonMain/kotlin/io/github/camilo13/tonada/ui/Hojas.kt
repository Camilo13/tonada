package io.github.camilo13.tonada.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.reglas.limpiarNombre

/** Un campo de un formulario. Los [requerido] no se pueden dejar vacíos. */
class Campo(val etiqueta: String, val valor: String = "", val ayuda: String? = null, val requerido: Boolean = true)

/**
 * Una ventanita para escribir: el botón se prende cuando lo
 * obligatorio está escrito, y el teclado sale solo. Devuelve lo escrito sin espacios de más.
 */
@Composable
fun Formulario(
  titulo: String,
  campos: List<Campo>,
  boton: String = "Guardar",
  cerrar: () -> Unit,
  alGuardar: (List<String>) -> Unit,
) {
  val valores = remember { campos.map { mutableStateOf(TextFieldValue(it.valor, TextRange(it.valor.length))) } }
  val listo = campos.indices.all { i -> !campos[i].requerido || limpiarNombre(valores[i].value.text) != null }
  val guardar = {
    if (listo) {
      cerrar()
      alGuardar(valores.map { it.value.text.trim() })
    }
  }
  AlertDialog(
    onDismissRequest = cerrar,
    title = { Text(titulo) },
    text = {
      val primero = remember { FocusRequester() }
      val teclado = LocalSoftwareKeyboardController.current
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        campos.forEachIndexed { i, c ->
          var valor by valores[i]
          val ultimo = i == campos.lastIndex
          OutlinedTextField(
            value = valor,
            onValueChange = { valor = it },
            label = { Text(c.etiqueta) },
            placeholder = c.ayuda?.let { ayuda -> { Text(ayuda) } },
            singleLine = true,
            keyboardOptions =
              KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (ultimo) ImeAction.Done else ImeAction.Next),
            keyboardActions = KeyboardActions(onDone = { guardar() }),
            modifier = Modifier.fillMaxWidth().let { if (i == 0) it.focusRequester(primero) else it },
          )
        }
      }
      LaunchedEffect(Unit) {
        primero.requestFocus()
        teclado?.show()
      }
    },
    confirmButton = { TextButton(onClick = guardar, enabled = listo) { Text(boton) } },
    dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
  )
}

/** ¿Seguro? Para lo que no se puede deshacer, con el botón en rojo si es [peligro]. */
@Composable
fun Confirmar(
  titulo: String,
  texto: String,
  boton: String,
  peligro: Boolean = false,
  cerrar: () -> Unit,
  /** false si lo que sigue todavía necesita la capa (eliminar: Android puede preguntar después). */
  cerrarAlAceptar: Boolean = true,
  alAceptar: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = cerrar,
    title = { Text(titulo) },
    text = { Text(texto) },
    confirmButton = {
      TextButton(
        onClick = {
          if (cerrarAlAceptar) cerrar()
          alAceptar()
        },
        colors = if (peligro) ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error) else ButtonDefaults.textButtonColors(),
      ) {
        Text(boton)
      }
    },
    dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
  )
}

@Composable
fun TituloHoja(texto: String) {
  Text(
    texto,
    fontSize = 20.sp,
    fontWeight = FontWeight.Bold,
    maxLines = 2,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
  )
}

@Composable
fun FilaHoja(titulo: String, sub: String?, alTocar: () -> Unit, arte: @Composable (Modifier) -> Unit) {
  Row(
    Modifier.fillMaxWidth().clickable(onClick = alTocar).padding(horizontal = 20.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    arte(Modifier.size(48.dp))
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
      Text(titulo, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}
