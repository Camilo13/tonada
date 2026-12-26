# Reglas propias de R8. Media3, Compose y DataStore traen las suyas dentro de cada librería,
# así que por ahora no hace falta ninguna. Si algo falla solo en la APK de GitHub (release) y
# no en la de prueba, revisarlo con la skill r8-analyzer antes de agregar reglas aquí.

# NewPipeExtractor corre el JavaScript de YouTube con Rhino, que se carga por reflexión: R8 no
# debe quitarle nada (reglas del README de NewPipeExtractor y de la app NewPipe).
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
# Rhino nombra partes de Java de computador que Android no tiene (javax.script, java.beans,
# jdk.dynalink). Tonada no las usa: sin esto R8 no deja compilar la versión firmada.
-dontwarn javax.script.**
-dontwarn java.beans.**
-dontwarn jdk.dynalink.**
# NewPipeExtractor busca por nombre los patrones de «hace 3 días» de cada idioma.
-keep class org.schabi.newpipe.extractor.timeago.patterns.** { *; }
# Protobuf (lo que NewPipeExtractor le manda a YouTube) lee sus campos por reflexión.
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}
