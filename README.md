# Accessibility Logger · Focus Recorder

Fork del [proyecto original de Davide Bove](https://github.com/Dbof/accessibility-logger), bajo licencia MIT. Versión experimental para seguir el foco de accesibilidad mientras una persona prueba una app Android con TalkBack. No reemplaza a TalkBack, no ejecuta gestos y no solicita permiso de Internet.

## Qué recoge

- **Una o varias apps:** cambios de foco y ventana. Se pueden sumar activaciones y desplazamientos. La opción «Incluir nombres de controles» añade texto, descripción e identificadores cuando Android los entrega.
- **Todas las apps:** intenta registrar todos los tipos de eventos de accesibilidad que Android entregue. En los eventos de foco, activación y desplazamiento incluye nombres e identificadores disponibles de controles no sensibles. Pide confirmación antes de empezar. El registrador se excluye a sí mismo.
- Los eventos de edición y notificación que Android entregue se registran sin su contenido. No guarda texto de campos editables, contraseñas ni nodos marcados sensibles. Una etiqueta no editable todavía puede contener datos privados: usá datos ficticios.
- No pide acceso a notificaciones ni captura palabras pronunciadas por TalkBack en esta versión. Si el foco no se puede comprobar en la ventana actual, marca `not_confirmed`.
- La sesión comienza al pulsar Iniciar, termina al pulsar Detener o a los diez minutos, y no se reanuda sola. El servicio guarda las líneas en Logcat; detener la captura no borra líneas anteriores del dispositivo. No se comparte nada automáticamente.

## Compilar

JDK 17 o 21, Android SDK 36 y Gradle Wrapper incluido. Windows: `gradlew.bat :app:assembleDebug`. Linux o macOS: `./gradlew :app:assembleDebug`. APK: `app/build/outputs/apk/debug/app-debug.apk`. Se instala como una app aparte con ID `io.github.imparable2022.accessibilitylogger`.

## Probar en un dispositivo

1. Abrí Accessibility Logger, elegí «Abrir ajustes de accesibilidad» y habilitá solo el registrador; dejá TalkBack activo.
2. Elegí Mooneva, marcá la opción de nombres de controles con datos ficticios y pulsá Iniciar.
3. En la PC, conectá Android por USB y consultá por ADB: `adb logcat -v raw -s A11yFocusLog:I`. Con ADB-MCP, filtrá `logcat` por la etiqueta `A11yFocusLog` y la ventana de tiempo de la prueba.
4. Deslizá tres veces en el calendario, comprobá los eventos `focus_gained` de la sesión actual y contrastá `current_focus` con el control que anuncia TalkBack. Si figura `not_confirmed` o falta el nombre, no inferir el control.
5. Cambiá a una app no seleccionada y verificá que su paquete y contenido no aparezcan. Detené la captura y comprobá que los nuevos gestos no agreguen eventos a esa sesión. Podés deshabilitar el servicio cuando termines.

Los registros son JSON por línea con versión de esquema, sesión y secuencia. Para saber dónde estaba el foco en el último evento, buscá el último `current_focus` de la captura en marcha. No es una consulta bajo demanda ni una confirmación de lo que se escuchó. La prueba unitaria del alcance puede ejecutarse con JDK: compilá `CaptureSession.java` y `tests/CaptureSessionTest.java` juntos y ejecutá la clase de prueba.
