# Solo Contactos (OffRing)

Autor: [andres25e0](https://github.com/andres25e0)

**[Descargar el APK de OffRing 1.2.0](https://github.com/andres25e0/OffRing/releases/download/v1.2.0/OffRing-SoloContactos-debug.apk)** · Android 10 o superior · [cómo instalarlo](#instalar-y-usar)

App Android nativa para México. Se activa una sola vez y a partir de ahí **los contactos guardados suenan normalmente y Android rechaza, antes del timbre, las llamadas celulares entrantes de números visibles sin guardar**. Funciona con la app cerrada y sin internet. No tiene cuenta, anuncios, rastreo ni servidores, y por defecto no guarda ningún número.

Versión **1.2.0**: añade la opción **«Borrar rechazos del registro»** (OP-05, apagada de fábrica), para que las llamadas que OffRing rechaza queden solo en su historial y no en el registro de la app Teléfono. Ver «Borrar rechazos del registro» más abajo.

- Identidad del proyecto: **OffRing**, paquete `com.example.offring`, un módulo `app`.
- Kotlin, Jetpack Compose y Material 3. Gradle Kotlin DSL con Wrapper completo.
- Android 10 (API 29) o superior. `targetSdk` 37.

> **Estado honesto.** El código compila, las 131 pruebas JVM pasan, lint no tiene errores y el APK de depuración se generó y se comprobó en el emulador con llamadas simuladas. Las 35 pruebas instrumentadas pasan en el emulador. Allí también se comprobó que la pausa vence sin abrir la app, que la pérdida del rol se muestra y se recupera, y que OP-05 borra del registro de Android solo los rechazos de OffRing (docs/PRUEBAS.md §4.3). **Falta la validación en los dos teléfonos prioritarios** (Galaxy S22+ y Redmi Note 12 Pro): no se conectó ninguno durante el desarrollo. En ellos falta también comprobar OP-05 con el APK instalado desde el teléfono. Las guías están en `docs/GALAXY_S22_PLUS.md` y `docs/REDMI_NOTE_12_PRO.md`.

## Cómo funciona

1. Android (Telecom) recibe una llamada entrante y, como la app tiene el rol **«Identificación de llamadas y spam»** (`ROLE_CALL_SCREENING`), vincula `CallFilterService`.
2. Sin el permiso de contactos, Telecom **no envía** al filtro las llamadas de contactos guardados: esas suenan sin pasar por la app.
3. Para el resto, el servicio lee una instantánea de las reglas (DataStore, con un límite de 1.5 s) y el motor puro decide. Si el filtro está sin configurar, apagado, en pausa o las reglas son ilegibles, **la llamada pasa**.
4. El rechazo es estricto: `setDisallowCall(true)` más `setRejectCall(true)`, con una sola respuesta por llamada y una salida de contingencia a los 2 s que deja pasar (Telecom espera 5 s como máximo).
5. Solo después de responder, y solo si el usuario activó el historial, se guarda número, fecha y hora y motivo (Room, 30 días).
6. Si además activó «Borrar rechazos del registro» (OP-05), se borra esa llamada del registro de llamadas de Android unos instantes después (Telecom la escribe al cortar). Nunca antes de responder ni de guardarla en el historial.

No hay servicio en primer plano, alarmas, wakelocks, sondeos, servicio de accesibilidad ni receptor de arranque. Telecom despierta la app en cada llamada. Los reintentos de OP-05 son cuatro esperas cortas tras un rechazo (hasta 9 s), no un sondeo.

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
.\gradlew.bat :app:connectedDebugAndroidTest
```
```powershell
powershell -ExecutionPolicy Bypass -File tools\package.ps1
```

`connectedDebugAndroidTest` necesita un emulador o un teléfono de prueba, y **desinstala la app al terminar** (se pierden el rol y los datos de esa instalación). Las pruebas no hacen llamadas. `package.ps1` genera el ZIP importable y la copia del APK con su SHA-256 en `entregables\`.

El APK de depuración queda en `app\build\outputs\apk\debug\app-debug.apk`. No hay firma de producción ni publicación.

## Instalar y usar

Desde el teléfono: descarga el APK con el enlace del principio (también está en la raíz del repositorio y en [Releases](https://github.com/andres25e0/OffRing/releases)) y ábrelo. Es un APK de depuración para uso personal y no está en Play Store, así que Android puede pedir permiso para instalar apps de esa fuente o mostrar un aviso de Play Protect. SHA-256 de `OffRing-SoloContactos-debug.apk`: `037abea018309a4164482b4bbe1ece860a3d3e3ef1218dc7d6aa5ece8a0d60f1`.

Desde una computadora con `adb`, después de compilar:

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

1. Abre **Solo Contactos** y toca **Configurar filtro** (o «Ahora no»).
2. Toca **Abrir selector de Android** y elige OffRing en el diálogo del sistema. Si ya tenías otro filtro de llamadas, Android lo sustituye.
3. De vuelta en la app, toca **Activar filtro** y confirma. Hasta ese momento, todas las llamadas pasan.
4. **Inicio** muestra el estado: Sin configurar, Falta autorización, Desactivado, En pausa hasta…, Protección activa, No se pudo verificar o Filtrado no disponible. Desde ahí puedes pausar 15, 30 o 60 minutos (con la hora local y «mañana» si cruza la medianoche), reanudar o desactivar.
5. **Historial** está apagado de fábrica. Al activarlo en Ajustes › Privacidad se explica su finalidad y el plazo de 30 días. La lista muestra solo los dos últimos dígitos; el número completo aparece en el detalle, con el teléfono desbloqueado y la ventana protegida.
6. **Ajustes**: apariencia (Sistema, Claro u Oscuro), aviso de estado opcional y silencioso, privacidad, funciones opcionales, ayuda, diagnóstico y restablecer.

Funciones opcionales, todas apagadas: excepciones por número completo (OP-01), horarios y reglas por lada (OP-02), segundo intento en menos de 3 minutos (OP-03) y mosaico de ajustes rápidos (OP-04). Su orden de precedencia está en `docs/DECISIONES.md` (D-18) y en la propia pantalla.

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
  domain/     Motor puro (CallDecisionEngine), reglas, pausa, coordinador de respuesta única
  data/       DataStore (SettingsRepository), Room (HistoryDatabase, HistoryRepository)
  platform/   RoleManager, aviso de estado, mosaico, diagnóstico, plazo de contingencia, borrado del registro (OP-05)
  service/    CallFilterService y adaptador de Telecom
  ui/         ViewModel (StateFlow), navegación, pantallas, componentes y tema
app/src/test         Pruebas JVM
app/src/androidTest  Pruebas instrumentadas (manifiesto, Telecom, Room, DataStore y flujos V01–V07)
app/src/sharedTest   Dobles de prueba compartidos (no entran en el APK)
app/src/debug        Vistas previas de Android Studio (solo debug)
docs/                Trazabilidad, decisiones, privacidad, pruebas, guías por equipo, capturas y evidencias
tools/package.ps1    Empaquetado verificado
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
