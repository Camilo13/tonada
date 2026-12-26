# Reglas propias de R8. Media3, Compose y DataStore traen las suyas dentro de cada librería,
# así que por ahora no hace falta ninguna. Si algo falla solo en la APK de GitHub (release) y
# no en la de prueba, revisarlo con la skill r8-analyzer antes de agregar reglas aquí.

# NewPipeExtractor corre el JavaScript de YouTube con Rhino, que se carga por reflexión: R8 no
# debe quitarle nada (reglas del README de NewPipeExtractor).
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
