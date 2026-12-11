# Accessibility Logger · Focus Recorder

Fork del [proyecto original de Davide Bove](https://github.com/Dbof/accessibility-logger), bajo licencia MIT. Versión experimental para seguir el foco de accesibilidad mientras una persona prueba una app Android con TalkBack. No reemplaza a TalkBack, no ejecuta gestos y no solicita permiso de Internet.

## Qué recoge

- **Una o varias apps:** cambios de foco y ventana. Se pueden sumar activaciones y desplazamientos. La opción «Incluir nombres de controles» añade texto, descripción e identificadores cuando Android los entrega.
- **Todas las apps:** intenta registrar todos los tipos de eventos de accesibilidad que Android entregue. En los eventos de foco, activación y desplazamiento incluye nombres e identificadores disponibles de controles no sensibles. Pide confirmación antes de empezar. El registrador se excluye a sí mismo.
- Los eventos de edición y los avisos del canal de accesibilidad se registran sin su contenido. No guarda texto de campos editables, contraseñas ni nodos marcados sensibles. Una etiqueta no editable todavía puede contener datos privados: usá datos ficticios.
- El contenido de notificaciones usa una opción y permiso separados, descriptos abajo. El APK no captura palabras pronunciadas por TalkBack. Si el foco no se puede comprobar en la ventana actual, marca `not_confirmed`.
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

## Leer diagnósticos de TalkBack desde la PC (experimental)

Si tu TalkBack ya tiene el registro detallado activo y emite los mensajes de la versión pública 16.2, el lector añade gestos reconocidos y texto enviado al sintetizador al flujo de foco de la sesión. No activa ni cambia ajustes de TalkBack. Tampoco necesita otro APK.

Abrí primero Accessibility Logger en el teléfono. Con Node.js 18+ y ADB en el PATH de Windows, ejecutá `node tools/talkback-log.mjs paquete.de.la.app` (reemplazá el argumento por el paquete real a probar). Opcionalmente agregá el identificador ADB del equipo y, después, el paquete de TalkBack si es distinto al predeterminado. Esperá «Listo», iniciá una nueva captura en Accessibility Logger y navegá en la app indicada. El lector muestra JSON por la salida estándar y no guarda ni envía archivos por cuenta propia. Con dispositivos múltiples especificá el serial.

- Incluye diagnósticos solo entre Inicio y Detener (o fin automático), solo del proceso de TalkBack identificado al arrancar y mientras el último foco confirmado sea de la app indicada y no esté marcado como sensible. Si reiniciás TalkBack, reiniciá el lector. El flujo de foco sigue aunque no aparezcan diagnósticos.
- Los tiempos ordenan eventos cercanos, pero no prueban qué gesto causó cada cambio de foco ni qué parte del anuncio se escuchó. El filtro de foco no garantiza que cada frase pertenezca a esa app: hacé la prueba con datos ficticios y sin pantallas privadas. Un conteo de cero al detener no distingue registro desactivado de una versión que no publica esas líneas.
- Prueba del lector con eventos simulados: `node tests/talkback-reader.test.mjs`.

Desde la versión 0.2.1, el botón «Ayuda para leer gestos y voz de TalkBack» explica cómo habilitar el registro manualmente, si la opción está disponible. El APK no conoce el estado de ese ajuste. El lector de la PC confirma si detectó diagnósticos al cerrar una prueba. Si no detecta ninguno pese a ver cambios de foco, indica cómo revisar el ajuste sin afirmar que está apagado.

## Capturar texto de notificaciones (versión 0.2.2)

1. Activá «Incluir título y texto de las notificaciones» y, en el botón contiguo, concedé acceso a notificaciones de Android.
2. Seleccioná la app que publicará la notificación (o todas), iniciá la captura y enviá una notificación de prueba. Buscá el evento `notification_posted` con `title` y `text` en Logcat. El lector de Windows devuelve los eventos del paquete que le indicás.
3. Al detener, no se graban más notificaciones; no se consulta el historial ni se envía nada por Internet. El permiso puede revocarse en Ajustes.

Se guarda el contenido que Android permite leer, no se intenta recuperar contenido oculto por el sistema. Se omiten notificaciones marcadas como secretas y textos que parecen credenciales. El aviso para activar el registro detallado de TalkBack se muestra una vez al abrir la versión actualizada y sigue disponible como botón de ayuda.
