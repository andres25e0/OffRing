# Solo Contactos (OffRing)

Autor: [andres25e0](https://github.com/andres25e0)

**[Descargar el APK de OffRing 1.3.0](https://github.com/andres25e0/OffRing/releases/download/v1.3.0/OffRing-SoloContactos-release.apk)** · Android 10 o superior · [cómo instalarlo](#instalar-y-usar)

App Android nativa para México. Se activa una sola vez y a partir de ahí **los contactos guardados suenan normalmente y Android rechaza, antes del timbre, las llamadas celulares entrantes de números visibles sin guardar**. Funciona con la app cerrada y sin internet. No tiene cuenta, anuncios, rastreo ni servidores, y por defecto no guarda ningún número.

Versión **1.3.0**:

- **Aviso de estado fijo:** si lo activas, queda en la barra de notificaciones hasta que lo apagues en Ajustes, y vuelve tras reiniciar el teléfono.
- **Estadísticas** en Historial: totales de hoy, la semana, el mes, el año y desde el principio; días y horas con más rechazos; y los números que más insisten. Todo se calcula en el teléfono.
- **Ajustes para tu teléfono:** guía de batería e inicio automático para Samsung y Xiaomi.
- **APK release** optimizado para el Galaxy S22+ y el Redmi Note 12 Pro (3.3 MB).

La 1.2.0 añadió la opción **«Borrar rechazos del registro»** (OP-05, apagada de fábrica), para que las llamadas que OffRing rechaza queden solo en su historial y no en el registro de la app Teléfono. Ver «Borrar rechazos del registro» más abajo.

- Identidad del proyecto: **OffRing**, paquete `com.example.offring`, un módulo `app`.
- Kotlin, Jetpack Compose y Material 3. Gradle Kotlin DSL con Wrapper completo.
- Android 10 (API 29) o superior. `targetSdk` 37.

> **Estado honesto.** El código compila, las 158 pruebas JVM pasan y lint no tiene errores. Los APK de depuración y release se generaron y se probaron en el emulador con llamadas simuladas, y las 45 pruebas instrumentadas pasan allí. En el emulador también se comprobó lo siguiente: la pausa vence sin abrir la app; la pérdida del rol se muestra y se recupera; OP-05 borra del registro de Android solo los rechazos de OffRing (docs/PRUEBAS.md §4.3); y en la 1.3.0, la actualización con sus estadísticas, el aviso fijo tras deslizarlo y tras reiniciar, y el APK release (§4.5). **Falta la validación en los dos teléfonos prioritarios** (Galaxy S22+ y Redmi Note 12 Pro): no se conectó ninguno durante el desarrollo. En ellos falta también comprobar OP-05 con el APK instalado desde el teléfono, el aviso fijo y el APK release. Las guías están en `docs/GALAXY_S22_PLUS.md` y `docs/REDMI_NOTE_12_PRO.md`.

## Cómo funciona

1. Android (Telecom) recibe una llamada entrante y, como la app tiene el rol **«Identificación de llamadas y spam»** (`ROLE_CALL_SCREENING`), vincula `CallFilterService`.
2. Sin el permiso de contactos, Telecom **no envía** al filtro las llamadas de contactos guardados: esas suenan sin pasar por la app.
3. Para el resto, el servicio lee una instantánea de las reglas (DataStore, con un límite de 1.5 s) y el motor puro decide. Si el filtro está sin configurar, apagado, en pausa o las reglas son ilegibles, **la llamada pasa**.
4. El rechazo es estricto: `setDisallowCall(true)` más `setRejectCall(true)`, con una sola respuesta por llamada y una salida de contingencia a los 2 s que deja pasar (Telecom espera 5 s como máximo).
5. Solo después de responder, y solo si el usuario activó el historial, se guarda número, fecha y hora y motivo (Room, 30 días). En la misma operación se suma 1 al total de esa franja de 15 minutos, sin el número, para las estadísticas.
6. Si además activó «Borrar rechazos del registro» (OP-05), se borra esa llamada del registro de llamadas de Android unos instantes después (Telecom la escribe al cortar). Nunca antes de responder ni de guardarla en el historial.

No hay servicio en primer plano, alarmas, wakelocks, sondeos ni servicio de accesibilidad. Telecom despierta la app en cada llamada, y el filtro no necesita arrancar con el teléfono. El único receptor de arranque es el del aviso fijo: está deshabilitado mientras el aviso esté apagado. Los reintentos de OP-05 son cuatro esperas cortas tras un rechazo (hasta 9 s), no un sondeo.

## Requisitos para compilar

| Componente | Versión |
|---|---|
| Android Studio | Uno compatible con AGP 9.4 |
| Gradle Wrapper | 9.6.0 (SHA-256 verificado) |
| Android Gradle Plugin | 9.4.1, con Kotlin incorporado 2.2.10 |
| Complemento Compose y KSP | 2.2.10 y 2.3.15 |
| JDK del daemon | 25 (`gradle/gradle-daemon-jvm.properties`; Gradle lo obtiene si falta). Bytecode Java 17 |
| SDK | Platform **37.1** (`compileSdk` 37.1, `targetSdk` 37), mínimo 29 |
| Compose BOM | 2026.12.00 (Compose 1.13.1, Material 3 1.5.0) |
| AndroidX | Activity 1.13.0, Lifecycle 2.11.1, Core 1.19.1, DataStore 1.3.0, Room 2.8.5 |
| Corrutinas | kotlinx-coroutines 1.11.0 |

Instala «Android SDK Platform 37.1» desde el SDK Manager. Android Studio genera `local.properties`, que no se distribuye. Para la línea de comandos, define `ANDROID_HOME` o crea ese archivo con `sdk.dir`.

## Comandos (PowerShell, desde la raíz)

```powershell
.\gradlew.bat --version
```
```powershell
.\gradlew.bat :app:testDebugUnitTest
```
```powershell
.\gradlew.bat :app:lintDebug
```
```powershell
.\gradlew.bat :app:assembleDebug
```
```powershell
.\gradlew.bat :app:assembleRelease
```
```powershell
.\gradlew.bat :app:connectedDebugAndroidTest
```
```powershell
powershell -ExecutionPolicy Bypass -File tools\package.ps1
```

`connectedDebugAndroidTest` necesita un emulador o un teléfono de prueba, y **desinstala la app al terminar** (se pierden el rol y los datos de esa instalación). Para conservarlos, compila con `:app:assembleDebugAndroidTest`, instala los dos APK con `adb install -r` y ejecuta `adb shell am instrument -w com.example.offring.test/androidx.test.runner.AndroidJUnitRunner`. Las pruebas no hacen llamadas. `package.ps1` genera el ZIP importable y las copias del APK de depuración y del release, con sus SHA-256, en `entregables\`.

El APK de depuración queda en `app\build\outputs\apk\debug\app-debug.apk` y el release, en `app\build\outputs\apk\release\app-release.apk`. El release está optimizado con R8, no escribe en Logcat y se firma con la llave de depuración de la PC que compila (DECISIONES D-07): se instala encima de la versión de depuración sin perder datos. No hay firma de producción ni publicación en Play Store.

## Instalar y usar

Desde el teléfono: descarga el APK con el enlace del principio (también está en la raíz del repositorio y en [Releases](https://github.com/andres25e0/OffRing/releases)) y ábrelo. No está en Play Store y está firmado con la llave de depuración de quien lo compiló, no con una de producción, así que Android puede pedir permiso para instalar apps de esa fuente o mostrar un aviso de Play Protect. Si tienes la 1.2.0 de este repositorio, se instala encima sin perder la autorización ni el historial (misma firma). SHA-256 de `OffRing-SoloContactos-release.apk`: `d14cb57a30ae44f503dca4f55303fca06b52a20e14ffdc3daa5af533b27060af`.

Desde una computadora con `adb`, después de compilar:

```powershell
adb install -r app\build\outputs\apk\release\app-release.apk
```

Para medir la latencia con Logcat, instala `app-debug.apk` en su lugar.

1. Abre **Solo Contactos** y toca **Configurar filtro** (o «Ahora no»).
2. Toca **Abrir selector de Android** y elige OffRing en el diálogo del sistema. Si ya tenías otro filtro de llamadas, Android lo sustituye.
3. De vuelta en la app, toca **Activar filtro** y confirma. Hasta ese momento, todas las llamadas pasan.
4. **Inicio** muestra el estado: Sin configurar, Falta autorización, Desactivado, En pausa hasta…, Protección activa, No se pudo verificar o Filtrado no disponible. Desde ahí puedes pausar 15, 30 o 60 minutos (con la hora local y «mañana» si cruza la medianoche), reanudar o desactivar.
5. **Historial** está apagado de fábrica. Al activarlo en Ajustes › Privacidad se explica su finalidad y el plazo de 30 días. La lista muestra solo los dos últimos dígitos; el número completo aparece en el detalle, con el teléfono desbloqueado y la ventana protegida. Arriba está la tarjeta **Estadísticas** (ver más abajo).
6. **Ajustes**: apariencia (Sistema, Claro u Oscuro), aviso de estado opcional, silencioso y fijo, privacidad, ayuda, ajustes para tu teléfono (Samsung y Xiaomi), diagnóstico, funciones opcionales y restablecer.

Funciones opcionales, todas apagadas: excepciones por número completo (OP-01), horarios y reglas por lada (OP-02), segundo intento en menos de 3 minutos (OP-03) y mosaico de ajustes rápidos (OP-04). Su orden de precedencia está en `docs/DECISIONES.md` (D-18) y en la propia pantalla.

## Estadísticas (Historial › Estadísticas)

- **Totales:** llamadas rechazadas hoy, esta semana (de domingo a sábado), este mes, este año y desde que se activó el historial.
- **Tendencias:** barras de los últimos 30 días (con promedio y el día con más rechazos), por día de la semana y por hora. Toca una barra para ver su cifra; «Ver cifras» muestra la tabla, y TalkBack lee todos los valores.
- **Números que más insisten:** hasta cinco números con dos o más rechazos en los últimos 30 días, con los dos últimos dígitos. El número completo se abre como el detalle del historial: con el teléfono desbloqueado y la ventana protegida.

Se necesita el historial activado. Los totales no guardan números, solo cuántos rechazos hubo en cada franja de 15 minutos, y se conservan después de los 30 días del historial. Se borran al borrar todo el historial, al apagarlo eligiendo borrar o al restablecer la app. Al actualizar desde la 1.2.0, los registros que ya había se cuentan.

## Aviso de estado fijo

Ajustes › Aviso de estado. Es silencioso, no muestra números y dice el último estado comprobado (activa, en pausa hasta…, falta autorización…). Queda fijo hasta que lo apagues ahí mismo. En Android 14 o superior el sistema deja deslizarlo, pero vuelve al momento. También vuelve tras reiniciar el teléfono, sin abrir la app; en Xiaomi puede requerir «Inicio automático». «Forzar detención» lo quita hasta que abras la app. El filtro funciona igual con el aviso apagado.

## Borrar rechazos del registro (OP-05, opcional)

Apagada de fábrica. Sirve para que las llamadas que OffRing rechaza **no aparezcan en el registro de la app Teléfono** y queden solo en el historial de OffRing (30 días, en el teléfono).

1. Ajustes › Privacidad › **Borrar rechazos del registro**.
2. Lee el aviso y toca **Activar**. Si el historial estaba apagado, se activa con ella.
3. Android pide permiso para «acceder al registro de llamadas». OffRing solo usa la parte de **escritura** (`WRITE_CALL_LOG`): puede borrar las llamadas que rechazó, pero no puede leer el registro (`READ_CALL_LOG` sigue excluido). Si no lo concedes, la opción no se activa.

Qué borra: solo las llamadas que Android registró como bloqueadas por el filtro de OffRing **después** de activarla. No borra llamadas que sonaron, de contactos ni de otros filtros, ni rechazos anteriores. En el emulador, el rechazo desaparece del registro unos 0.4 s después. Si Android congela la app antes, lo pendiente se borra en el siguiente rechazo o al abrir la app.

Límites: el rechazo puede verse unos segundos en el registro; no alcanza copias que el teléfono ya haya subido a la nube ni el registro de la operadora; algunas marcas guardan otra lista de bloqueadas (por ejemplo, la app Seguridad de Xiaomi). Al instalar el APK desde el teléfono, el permiso puede venir restringido: compruébalo con las guías de cada equipo.

Para apagarla, usa el mismo interruptor (apagar el historial o restablecer también la apagan). El permiso se quita en la ficha de la app › Permisos. Mientras falte el permiso, el filtro sigue funcionando y Privacidad lo indica con «Conceder permiso».

OffRing no puede añadir números a «Números bloqueados» de Android: eso solo lo puede hacer la app de Teléfono, de SMS o la operadora. No hace falta para rechazar: con el filtro activo, los números sin guardar ya se rechazan siempre.

## Límites que no dependen de la app

- **Antes del primer desbloqueo tras reiniciar** (con PIN o patrón), Android no puede iniciar la app y las llamadas pasan sin filtrar.
- **«Forzar detención»:** la app no lo evade. En el emulador AOSP, Telecom siguió vinculando el filtro; One UI, MIUI o HyperOS pueden impedirlo hasta que se abra la app.
- **Ahorro de energía del fabricante:** la app no pide excepciones. Si una capa impide vincularla, se documenta en la guía del equipo.
- **Registro del sistema:** Android y la app Teléfono conservan su propio registro de llamadas, que incluye las rechazadas. La app solo borra de él sus propios rechazos, y solo si activas OP-05.
- **Números ocultos, privados o no disponibles:** no se filtran; la app solo rechaza números visibles.

## Estructura

```
app/src/main/java/com/example/offring/
  domain/     Motor puro (CallDecisionEngine), reglas, pausa, coordinador de respuesta única, estadísticas
  data/       DataStore (SettingsRepository), Room (HistoryDatabase con historial y totales, HistoryRepository)
  platform/   RoleManager, aviso de estado (con su receptor de arranque), mosaico, diagnóstico, datos del equipo, plazo de contingencia, borrado del registro (OP-05)
  service/    CallFilterService y adaptador de Telecom
  ui/         ViewModel (StateFlow), navegación, pantallas, componentes y tema
app/src/test         Pruebas JVM
app/src/androidTest  Pruebas instrumentadas (manifiesto, Telecom, Room y su migración, DataStore, aviso fijo y flujos V01–V07)
app/src/sharedTest   Dobles de prueba compartidos (no entran en el APK)
app/src/debug        Vistas previas de Android Studio (solo debug)
docs/                Trazabilidad, decisiones, privacidad, pruebas, guías por equipo, capturas y evidencias
tools/package.ps1    Empaquetado verificado (ZIP, APK de depuración y release con SHA-256)
```

## Documentación

| Archivo | Contenido |
|---|---|
| `docs/TRAZABILIDAD.md` | Los 50 requisitos (RF, CT, PR, RN y RV), OP-01 a OP-05, V01–V07 y casos 01–07 |
| `docs/DECISIONES.md` | Registro de decisiones técnicas y de producto |
| `docs/PRIVACIDAD.md` | Datos, permisos, exposición del número y controles |
| `docs/PRUEBAS.md` | Comandos, resultados reales, emulador, latencia, auditoría del APK y protocolo físico |
| `docs/GALAXY_S22_PLUS.md` y `docs/REDMI_NOTE_12_PRO.md` | Guías de validación por equipo |
| `docs/MATRIZ_DISPOSITIVOS.csv` | Matriz de dispositivos (emulador observado; teléfonos pendientes) |
| `docs/capturas/` | Capturas reales del emulador, claro y oscuro (ver `LEEME.md`) |
| `docs/evidencias/` | Registro del recorrido en el emulador y CSV de latencia, sin números completos |
