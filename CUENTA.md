# La cuenta

Con una cuenta, la música que se guarda con Tonada en un aparato aparece en los demás, con los ♥, las
listas, los nombres corregidos y cuántas veces se escuchó. Todo queda en el Google Drive de la
persona, en una carpeta que se llama «Tonada». Sin cuenta, Tonada funciona igual que siempre.

## Qué hace, visto por la persona

- **Sube sola** lo que está en la carpeta «Tonada» de la música: lo que se baja o se comparte con la
  app. El resto se sube una por una («Subir a tu cuenta», en el menú de la canción) o todo, con «Subir
  toda la música de este aparato».
- **Baja sola** lo que falta, para oírlo sin internet. Se puede apagar.
- En el celular espera al Wi-Fi, a menos que se elija usar datos.
- **Eliminar una canción de un aparato** no la quita de la cuenta ni de los otros, y ahí no vuelve a
  bajar sola: está «Traer las que faltan aquí».
- **«Quitar de tu cuenta»** la manda a la papelera de Drive (30 días). Los aparatos que ya la tienen se
  quedan con ella.
- **Salir** deja la música donde está. No le quita el permiso a Tonada en Google, porque eso sacaría
  también a los demás aparatos: para eso está <https://myaccount.google.com/connections>.

## Crear el acceso de Google (una sola vez)

Google exige que cada app tenga su propio «acceso». Es gratis y no pide tarjeta. Lo crea el dueño de la
app, con su cuenta, y con ese mismo entran todos: cada persona con la suya y a su propio Drive.

1. **El proyecto.** En <https://console.cloud.google.com/projectcreate>, nombre `Tonada`, **Crear**, y dejarlo
   elegido arriba.
2. **La app.** En <https://console.cloud.google.com/auth/overview>, **Comenzar**: nombre `Tonada`, el correo de
   asistencia (se le muestra a quien entra), público **Externo**, el correo de contacto y aceptar la política.
3. **La clave.** En <https://console.cloud.google.com/auth/clients>, **Crear cliente**, tipo **App de
   escritorio**. Sirve la misma para todos los aparatos, porque todos entran desde el navegador. Copiar el
   *ID de cliente* y el *secreto*, o descargar el JSON, **antes de cerrar esa ventana**: el secreto no se
   vuelve a mostrar.
4. **Drive.** En <https://console.cloud.google.com/apis/library/drive.googleapis.com>, **Habilitar**.
5. **El permiso.** En <https://console.cloud.google.com/auth/scopes>, agregar `…/auth/drive.file` y guardar. Tiene
   que quedar entre los que **no** son confidenciales, y ser el único.
6. **La página.** En <https://console.cloud.google.com/auth/branding>, dominio autorizado `camilo13.github.io`,
   página principal `https://camilo13.github.io/tonada/` y privacidad
   `https://camilo13.github.io/tonada/privacidad.html`. Sin logotipo, porque con él Google pide verificar la app.
7. **Abrirla.** En <https://console.cloud.google.com/auth/audience>, **Publicar app**. Mientras diga «Prueba» solo
   entran los que se anoten a mano, y el permiso se les vence a los 7 días.

Como `drive.file` no es un permiso confidencial, no aplican ni el aviso de «app sin verificar» ni el tope de
100 personas ([público](https://support.google.com/cloud/answer/15549945),
[permisos de Drive](https://developers.google.com/workspace/drive/api/guides/api-specific-auth)). Al entrar,
Google dice «Ir a Tonada».

### Si se cambia de clave

Tonada solo ve en Drive lo que guardó con su clave. Al estrenar otra, cada aparato pide **«Entrar otra
vez»** y vuelve a subir su música; los ♥, las listas y los conteos no se pierden, porque también están en el
aparato. La carpeta «Tonada» de antes se queda en Drive, y se puede borrar a mano cuando todos los
aparatos estén al día con la nueva. Antes no: una canción que solo esté ahí no se puede volver a subir.

Así se pasó del primer acceso, que era del modo **Personal** de Google (solo entra quien lo creó, y no se
puede cambiar), al de ahora.

### Dónde va la clave

Se ponen en `local.properties`, que no se sube al repositorio:

```properties
google.id=…apps.googleusercontent.com
google.secreto=…
```

Para que los instaladores que arma GitHub también tengan cuenta, los mismos dos van como secretos del
repositorio, `TONADA_GOOGLE_ID` y `TONADA_GOOGLE_SECRETO`:

```bash
gh secret set TONADA_GOOGLE_ID
```

```bash
gh secret set TONADA_GOOGLE_SECRETO
```

La app de iPhone no los usa mientras esté en prueba: la clave se le pone después, en el computador, con
`iphone/preparar-ipa.py`.

Sin ellos Tonada se arma igual, y en Ajustes dice que esa versión no puede usar una cuenta.

El secreto de una app de escritorio va adentro de ella y cualquiera que la abra lo puede sacar: Google
lo sabe y no lo trata como secreto. Lo que protege la cuenta es otra cosa: la persona entra en la
página de Google, la respuesta solo vuelve a su propio aparato (`127.0.0.1`) y va atada a ese intento
(PKCE y `state`).

## Cómo está hecha

| Pieza | Qué hace |
| --- | --- |
| `cuenta/Cuaderno.kt` | Lo que un aparato sabe de la música, y `unir`, que junta los de todos |
| `cuenta/Sincronizador.kt` | Una vuelta: leer los cuadernos, juntar, subir, bajar y escribir el propio |
| `cuenta/Almacen.kt` | El contrato de dónde se guarda. Un servidor propio cumple el mismo |
| `cuenta/google/` | Google Drive y el permiso, con pedidos HTTP directos: nada de Google Play |
| `cuenta/Cuenta.kt` | Entrar, salir y cuándo sincronizar. Lo usan las pantallas |
| `ui/PanelDeCuenta.kt` | «Tu cuenta» en los Ajustes, el mismo en todos los aparatos |
| `pc/…/CuentaEnPc.kt`, `android/…/cuenta/`, `iphone/…/cuenta/` | Lo de cada aparato: sus archivos, dónde guarda la llave, el navegador |

**Un cuaderno por aparato.** Cada aparato escribe solo el suyo (`Cuaderno de … (no borrar).json`) y lee
los de los demás, así dos aparatos a la vez nunca se pisan. Cada dato lleva su fecha y gana el
más nuevo; los conteos se guardan por aparato y se suman. Juntarlos en cualquier orden, o dos veces, da
lo mismo: por eso, si se corta a la mitad, basta repetir.

**La misma canción en dos aparatos** se reconoce por su huella (SHA-256 del archivo) y se sube una vez.

**Lo que se quita deja una marca**, para que no vuelva desde un aparato que no se había enterado.

**Las bajadas** van a una carpeta aparte y siguen desde donde iban; al terminar se comprueba la huella
y solo entonces pasan a la música.

**El permiso** es `drive.file`: Tonada solo ve los archivos que ella misma creó.

**La llave** que da Google se guarda cifrada en Android (con el Keystore del sistema) y, en el PC, en un
archivo que solo puede leer el usuario. Nunca va en una copia de seguridad.

**Entrar en Android** abre la página de Google en una ventana de Chrome que deja ver a Tonada detrás (Custom Tab de
altura parcial). No es adorno: tapada del todo, un TECNO con Android 14 congela a Tonada a los 5 segundos,
aunque tenga un servicio en primer plano, y la página se queda cargando porque nadie contesta en `127.0.0.1`. Si
el navegador no sabe hacer esa ventana, al volver a Tonada se termina de entrar.

**Cuándo sincroniza**: al abrir, 15 segundos después de un cambio, al volver a la app y, en el PC, cada
10 minutos. Android además la despierta un minuto después de salir y cada seis horas (`AlDia.kt`).

## Probarla

Las pruebas (`compartido/src/jvmTest/…/cuenta`) usan un Google de mentira que corre en el mismo
computador (`GoogleDeMentira.kt`) y contesta como dice la documentación: cortes a la mitad, permisos
vencidos, Drive lleno, sesiones perdidas. No hace falta ninguna cuenta.

El 30 de diciembre de 2026 se probó además con Google de verdad, entre la app de PC en Linux y un Android 9
simulado: entrar, subir y bajar (también una de 12 MB, por partes), los ♥ y las listas en los dos sentidos,
oír sin internet, quitar de la cuenta y salir. Y en un TECNO con Android 14: entrar, subir 21
canciones, salir y volver a entrar sin que se subieran otra vez.

El 31 de diciembre de 2026, con el acceso para todos, entró en la app de PC una cuenta distinta de la
que creó el acceso: subió cuatro archivos de muestra y un segundo aparato los bajó idénticos. Con la llave de la
clave anterior, Google contesta 401 y `unauthorized_client`, que es lo que hace pedir «Entrar otra vez».
