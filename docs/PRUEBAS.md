# Pruebas y resultados

Fechas de ejecución: 12 y 13 de diciembre de 2026 (hora del emulador en UTC). La versión actual es la **1.2.0**, que añade la opción OP-05 «Borrar rechazos del registro» (§4.3). Todos los resultados de este documento son **reales** y se obtuvieron en esta PC (Windows 11) y en el emulador local. Las llamadas se **simularon** con el módem del emulador (`adb emu gsm call`) y números ficticios 555; no se hizo ninguna llamada real.

## 0. Estado por nivel

| Nivel | Estado | Detalle |
|---|---|---|
| Código | Completo | 50 requisitos y OP-01 a OP-04 implementados, más OP-05 añadida a petición del usuario (TRAZABILIDAD.md) |
| Compilación y APK | Generado y comprobado | `assembleDebug` correcto; APK instalado y usado en el emulador; SHA-256 en §5 |
| Pruebas JVM | 131 de 131 aprobadas (13 clases) | §2 |
| Lint | 0 errores, 3 avisos informativos | §1 |
| Pruebas instrumentadas | **35 de 35 aprobadas** con la versión 1.2.0 (7 clases) | §3 |
| Recorrido en emulador | Aprobado con observaciones | §4: rol real, llamadas simuladas, vencimiento de pausa, retirada y recuperación del rol, reinicio, Doze, sin red y latencia; OP-05 con el permiso real (§4.3) |
| Galaxy S22+ | **Pendiente** | No se conectó; guía en GALAXY_S22_PLUS.md |
| Redmi Note 12 Pro | **Pendiente** | No se conectó; guía en REDMI_NOTE_12_PRO.md |
| Android 10 (API 29) | **Pendiente** | No hay imagen de sistema API 29 instalada; descargarla (~1 GB) no se hizo sin autorización |

## 1. Entorno y comandos

| Elemento | Valor |
|---|---|
| Sistema | Windows 11 (10.0, amd64) |
| JDK | Eclipse Temurin 25.0.4.1 (lanzador y daemon) |
| Gradle | 9.6.0 (Wrapper) |
| AGP / Kotlin | 9.4.1 / 2.2.10 incorporado |
| SDK | Platform 37.1, build-tools 36.0.0 |
| Emulador | AVD `Medium_Phone_API_37.0`, `sdk_gphone64_x86_64`, Android 17 (API 37), 1080×2400 a 420 dpi |

| Comando | Resultado |
|---|---|
| `gradlew.bat --version` | Gradle 9.6.0, JVM 25.0.4.1, Windows 11 |
| `gradlew.bat :app:testDebugUnitTest` | BUILD SUCCESSFUL: **131 pruebas, 0 fallos, 0 omitidas** (13 dic, versión 1.2.0 final). La versión 1.1.0 dio 102 de 102 con `--rerun-tasks` |
| `gradlew.bat :app:lintDebug` | BUILD SUCCESSFUL: **0 errores, 3 avisos** (también con la versión 1.2.0 final). Los tres avisos son `NewerVersionAvailable` / `AndroidGradlePluginVersion` (Gradle 9.9.4, AGP 9.5.3 y el complemento Compose 2.5.0) y no se adoptaron (DECISIONES D-03). No se suprimió ninguna comprobación |
| `gradlew.bat :app:assembleDebug` | BUILD SUCCESSFUL. `app-debug.apk` 1.2.0 de 38 069 780 bytes (SHA-256 en §5). Es exactamente el archivo que quedó instalado en el emulador y con el que se hizo la última llamada de §4.3; los bytes pueden variar entre compilaciones incrementales |
| `gradlew.bat :app:connectedDebugAndroidTest` | BUILD SUCCESSFUL: **35 pruebas, 0 fallos, 0 omitidas** (13 dic 2026, 19:27 UTC, versión 1.2.0). Después solo cambiaron dos frases de `strings.xml` (redacción del aviso de OP-05), que ninguna prueba compara y que se comprobaron en pantalla; no se repitió para no interrumpir el uso del emulador. La versión 1.1.0 dio 30 de 30 (18:22 UTC). Ejecuciones anteriores: dos fallidas, corregidas (desajuste de corrutinas en el APK, D-04, y ayudantes de clic de la prueba), y una de 28 de 28 antes de renombrar las pruebas y añadir `MainActivitySmokeTest` |

**Nota sobre lint.** La primera ejecución usó un script de inicialización con otro directorio de compilación. Un daemon de Gradle 8.10.2 que no inició esta sesión bloqueaba `app\build\intermediates\lint-cache`. El 13 de diciembre ese daemon ya no existía y `gradlew.bat :app:lintDebug` se ejecutó de la forma normal, con el mismo resultado: **0 errores, 3 avisos** (`docs/evidencias/lint-results-debug.txt`, rutas personales sustituidas por `<proyecto>`).

## 2. Pruebas JVM (`app/src/test`)

| Clase | Pruebas | Qué cubre |
|---|---|---|
| CallDecisionEngineTest | 32 | Motor: estados, pausa exacta, medianoche, reloj hacia atrás, exclusiones, precedencia OP-01 a OP-03 |
| ScreeningCoordinatorTest | 18 | Respuesta única, salida de contingencia < 5 s, fallos de lectura y respuesta, historial después de responder; OP-05 solo después de responder y guardar, solo en rechazos y sin afectar la decisión |
| MainViewModelTest | 24 | Rol re-comprobado, confirmación separada, pérdida del rol, pausa, avisos, historial, restablecer, reglas; OP-05: sin permiso no se activa, al concederlo activa historial y borra, apagar, permiso retirado, pendientes al abrir |
| HistoryRepositoryTest | 11 | Consentimiento, épocas, borrado con escrituras en curso, 30 días, orden y conteo |
| CallLogCleanupTest | 19 | OP-05: apagada de fábrica, activación con historial e instante, apagar y restablecer, criterio de borrado, permiso ausente o retirado, errores del proveedor, reintentos acotados |
| PhoneNumbersTest | 6 | Normalización mexicana, elegibilidad, máscara de dos dígitos |
| ProtectionStatusTest | 5 | Estados visibles derivados de datos verificados, «mañana», mosaico, restablecer |
| OptionalRulesCodecTest | 4 | Codificación de reglas, entradas corruptas, validación de lada |
| ContrastTest | 3 | Paleta exacta y contraste 4.5:1 en texto y 3:1 en iconos, claro y oscuro |
| DecisionMetricsTest | 3 | Frío y caliente, p95 de las últimas 100, release sin serie |
| SecondAttemptMemoryTest | 3 | Ventana de 3 min, reloj hacia atrás, límite de memoria |
| SettingsPersistenceTest | 2 | Instalación nueva apagada; persistencia tras reiniciar el proceso |
| EngineTimingTest | 1 | 100 decisiones del motor |
| **Total** | **131** | **0 fallos** |

**Solo el motor**, sin Telecom ni proceso: `EngineTimingTest` mide 100 decisiones del motor puro en la JVM:

```
MOTOR_100 p50_us=5 p95_us=10 max_us=178 dentro_1s=100
```

Esta cifra **no** es la latencia de una llamada; la de extremo a extremo está en §4.2.

Limitación del host: en la JVM de Windows, DataStore no puede reemplazar un archivo existente al renombrar, así que las escrituras consecutivas, el archivo corrupto y la época del historial se prueban en el dispositivo (`SettingsStoreDeviceTest`, §3). Ver DECISIONES D-61.

## 3. Pruebas instrumentadas (`app/src/androidTest`, emulador API 37)

| Clase | Pruebas | Resultado (13 dic, 19:27 UTC) | Qué cubre |
|---|---|---|---|
| ManifestAuditTest | 4 | 4/4 | Solo `POST_NOTIFICATIONS` y `WRITE_CALL_LOG` (más el permiso interno de AndroidX), nunca `READ_CALL_LOG`, servicio protegido por `BIND_SCREENING_SERVICE`, sin copias, sin accesibilidad ni administración, rol disponible |
| TelecomResponseTest | 3 | 3/3 | `CallResponse` real: rechazo = disallow + reject + skipNotification sin silenciar; permitir = todo falso; presentación ausente = visible |
| HistoryDatabaseTest | 1 | 1/1 | Room real en memoria: orden, purga y borrado |
| SettingsStoreDeviceTest | 3 | 3/3 | DataStore real: escrituras consecutivas y reinicio, archivo corrupto → valor seguro, época creciente |
| UiFlowTest | 20 | 20/20 | Flujos V01–V07, casos 01, 03 y 06 y OP-05 (aviso antes del permiso, permiso denegado, permiso retirado) con la interfaz real; los nombres de los métodos llevan el identificador de la especificación (por ejemplo `v06_pauseAt2350For30MinutesSaysTomorrow0020AndCancelKeepsFilter`) |
| MainActivitySmokeTest | 2 | 2/2 | `MainActivity` real con recreación; nunca «Protección activa» sin rol |
| CallLogEraserDeviceTest | 2 | 2/2 | OP-05 contra el proveedor real del registro: con solo `WRITE_CALL_LOG` borra exactamente los rechazos de OffRing desde la activación (2 de 6 filas de prueba) y no puede leer el registro (`Permission Denial`); columnas iguales a `CallLog.Calls` |
| **Total** | **35** | **35/35** | Informe: `docs/evidencias/instrumentadas_emulador_api37.xml` |

**Incidente del emulador (resuelto).** Tras una suspensión de la PC, el reloj del sistema invitado del emulador empezó a saltar hacia atrás unos 40 s cada 45 s. Un archivo marcador sobrevivía a cada salto, así que solo fallaba el reloj. Al pedir un reinicio del sistema invitado, `system_server` se detuvo y el apagado nunca terminó (`DEAD_OBJECT`). Cuando autorizaste reiniciarlo, el proceso del emulador ya se había cerrado. Se arrancó el AVD en frío (`-no-snapshot-load`): el reloj volvió a avanzar al mismo ritmo que la PC y se ejecutó la versión final de las pruebas.

`UiFlowTest` usa la interfaz real (Compose, `MainViewModel` y `RoomHistoryRepository`) con dobles de plataforma: rol, reloj, preferencias y DAO. Así recorre V01–V07 sin abrir el selector del sistema ni depender de la hora real. `MainActivitySmokeTest` arranca `MainActivity` con el contenedor de producción, sin dobles, y la recrea.

## 4. Recorrido de extremo a extremo en el emulador

### 4.1 Escenarios

Rol concedido con el **selector real de Android** (no por `adb`), contacto ficticio guardado (555-000-1111) y llamadas con `adb emu gsm call`. En cada llamada se cruzan dos fuentes: el registro de Telecom (`dumpsys telecom`: `SCREENING_COMPLETED` y `FILTERING_COMPLETED`) y la línea de depuración `OffRingDecision`, que no contiene números. Registro completo: `docs/evidencias/emulador_e2e.txt`.

| Escenario | Resultado de Telecom | Decisión de OffRing |
|---|---|---|
| Rol concedido, activación **sin confirmar** | Allow | `ALLOW NOT_CONFIGURED` |
| Contacto guardado, filtro activo | Allow, `contact exists` | No invocado (Android excluye a los contactos) |
| Sin guardar, interfaz cerrada | Reject, `REJECTED` | `REJECT UNSAVED_NUMBER` (5.9 ms) |
| Mismo número dos veces seguidas | Reject ×2 | `REJECT` ×2 (estricto) |
| En pausa (30 min y 15 min) | Allow | `ALLOW PAUSED` |
| Reanudar | Reject | `REJECT` |
| Proceso terminado (`am kill`) | Reject | `REJECT`, en frío, 112 ms en el proceso |
| Sin Wi-Fi ni datos | Reject | `REJECT` |
| «Forzar detención» | Reject | `REJECT`, en frío. En AOSP, Telecom vuelve a vincular el servicio; otros fabricantes pueden impedirlo |
| Pantalla apagada | Reject | `REJECT` |
| Ahorro de batería (`low_power=1`, sin cargador) | Reject | `REJECT` |
| Doze profundo forzado, pantalla apagada | Reject | `REJECT` |
| Doze profundo y proceso terminado | Reject | `REJECT`, en frío, 130 ms en el proceso |
| Reinicio, llamada 45 s después del arranque, sin abrir la app | Reject (744 ms incluyendo crear el proceso) | `REJECT`, en frío, 126 ms |
| Reinicio, llamada 15 s después del arranque, colgada por el script a los 4 s | El emulador colgó antes de que llegara la respuesta (`FILTERING_TIMED_OUT` a los 5 s); **no sonó** | El proceso tardó ~1.6 s en crearse por la carga del arranque. Es una observación: en un teléfono real conviene repetirla |
| Pausa de 15 min recién iniciada, interfaz cerrada | Allow | `ALLOW PAUSED` |
| **Vencimiento de la pausa** (18:39:54), llamada a las 18:40:07 sin abrir la app y con el proceso muerto | Reject | `REJECT`, en frío, 117 ms en el proceso. El filtro volvió solo, sin alarmas ni servicio en primer plano |
| **Rol retirado** desde el sistema (`cmd role remove-role-holder`), app cerrada | Allow; Telecom ya no consulta a OffRing (usa el filtro de la app Teléfono) | No invocado. Al abrir la app: «Falta autorización» con «Volver a configurar» (captura 26) |
| Recuperación desde «Volver a configurar» con el selector real | Reject | `REJECT`; vuelve a «Protección activa» sin otra confirmación (DECISIONES D-21) |

Otros resultados del recorrido:

- **Ventana segura del detalle:** `dumpsys window` muestra `fl=… SECURE …` y la captura de pantalla sale negra (captura 14).
- **Aviso de estado:** `importance=2`, `SILENT`, `vis=PRIVATE` con versión pública, y sin número (captura 16). Android concedió `POST_NOTIFICATIONS` **por el rol** (`GRANTED_BY_ROLE`); la app no lo pidió y no publicó nada mientras el aviso estuvo apagado.
- **Sin interrupciones por rechazo:** después de más de 120 rechazos, la app Teléfono solo mostraba 5 llamadas perdidas, todas de llamadas que **sí** sonaron o se colgaron antes de decidir: antes de confirmar, en pausa, el reinicio 1 y el contacto ×2. Ningún rechazo generó un aviso.
- **Logcat del proceso de OffRing:** no contiene ningún número de prueba. Las únicas cifras largas son identificadores de `CompatChangeReporter`.
- **Segunda sesión (13 dic):** tras arrancar el emulador en frío y reinstalar el APK entregado, se repitieron la concesión real del rol y la confirmación, y se comprobó contacto → no invocado y sin guardar → `REJECT`. También se tomaron las capturas 26–29 en claro. La 29 es el inicio en pausa a 320 dp (`wm size 840x1866` a 420 dpi) con fuente al 200 %: los botones miden de 67 a 70 dp de alto y todo se alcanza con desplazamiento. El Logcat del proceso nuevo tampoco contiene números.
- **Historial:** «HOY / 2 RECHAZOS», filas «••• •••• ••44» y TalkBack «Número terminado en 4 4. Rechazado a las 01:23. Número sin guardar.» (leído con uiautomator).

### 4.2 Protocolo de latencia (100 decisiones)

Método: `docs/evidencias/latencia_emulador.csv`. Por cada llamada simulada se toman dos medidas:

- **app:** `latency_us` de `OffRingDecision`, desde que entra `onScreenCall` hasta `respondToCall`.
- **Telecom:** desde `FILTERING_INITIATED` hasta `SCREENING_COMPLETED` en `dumpsys telecom`. Incluye vincular el servicio y, en frío, crear el proceso.

Se hicieron 100 llamadas con el proceso vivo («caliente») y 10 con el proceso terminado justo antes («frío», `am kill`). Entre llamadas: llamar, esperar 2.5 s, colgar y esperar 1.2 s.

| Serie | n | Rechazos | App p50 / p95 / máx | Telecom p50 / p95 / máx | ≤ 1 s | < 5 s |
|---|---|---|---|---|---|---|
| Caliente | 100 | 100 | 1.3 / 2.6 / 25.6 ms | 25 / 60 / 130 ms | **100/100** | 100/100 |
| Frío (`am kill`) | 10 | 10 | 119.9 / 142.2 / 142.2 ms | 607 / 897 / 897 ms | **10/10** | 10/10 |

La meta (95 de 100 en 1 s o menos y todas por debajo de 5 s) se cumple **en el emulador**. El arranque en frío queda cerca de 1 s (máximo 897 ms) en una PC rápida. En teléfonos con la capa del fabricante y menos CPU libre puede superarse: hay que medirlo en cada equipo (§6). La salida de contingencia a 2 s garantiza que nunca se llegue a los 5 s de Telecom.

### 4.3 OP-05 «Borrar rechazos del registro» (versión 1.2.0)

Instalación nueva con `adb install`, rol concedido con el selector real y activación confirmada. La opción y el permiso se activaron **desde la app**, con el aviso de la opción y el diálogo real de Android (capturas 30–33). El registro del sistema se consultó con `adb shell content query` (identidad del shell), nunca desde la app. Antes de activar había 136 entradas, 127 de ellas rechazos antiguos de OffRing.

| Escenario | Resultado |
|---|---|
| Instalación nueva | `WRITE_CALL_LOG granted=false` (`RESTRICTION_INSTALLER_EXEMPT`); `READ_CALL_LOG` no se solicita; opción apagada |
| Activar: aviso → Activar → diálogo de Android → Allow | Permiso concedido (`USER_SET`); historial activado junto con la opción |
| Sin guardar, opción activa | `REJECT` (4.9 ms); `OffRingCallLog deleted=1` a los 0.4 s y luego 0, 0, 0. Ningún rechazo de OffRing posterior a la activación queda en el registro; los 127 antiguos siguen. El historial de OffRing lo muestra (captura 34) |
| Entrada pendiente (insertada con `adb` como rechazo de OffRing) y abrir la app | Se borró al abrir (`deleted=1`) |
| Permiso retirado (`pm revoke`; Android cierra el proceso) y llamada sin guardar | `REJECT` en frío (115 ms): el filtro no depende del permiso. Sin intento de borrado; la entrada queda. Privacidad muestra «Falta el permiso de Android» con «Conceder permiso» (captura 35) |
| «Conceder permiso» → Allow | Se borró la entrada que había quedado (se conserva el instante original). Diagnóstico: «Borrado del registro: Activado» (captura 36) |
| Contacto guardado | No invocado; su llamada perdida sigue en el registro |
| Opción apagada y llamada sin guardar | `REJECT`; sin borrado; la entrada queda |
| Reactivar con el permiso ya concedido | Solo el aviso, sin diálogo de Android. El rechazo hecho con la opción apagada **no** se borra (instante nuevo) |
| APK final (`adb install -r`, conserva rol y permiso) | `REJECT` (12 ms); `deleted=1` a los 0.4 s. Logcat sin números. Registro final: 138 entradas |

La latencia de la decisión no cambia: el borrado ocurre después de responder y de guardar en el historial. Detalle en `docs/evidencias/emulador_e2e.txt`.

**Observación:** desde las 19:37 UTC hubo actividad en el emulador que no salió de `adb`: cambios entre la app Teléfono y OffRing, y «Borrar historial» en OffRing. Los resultados anteriores no se ven afectados.

## 5. Auditoría del APK y del ZIP

Detalle: `docs/evidencias/auditoria_apk.txt`.

- `aapt2 dump permissions`: `android.permission.POST_NOTIFICATIONS`, `android.permission.WRITE_CALL_LOG` (solo para OP-05, desde 1.2.0) y `com.example.offring.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (de firma, generado por AndroidX). Nada más; `READ_CALL_LOG` no aparece ni en el APK ni en el manifiesto release.
- `minSdkVersion` 29, `targetSdkVersion` 37, `versionName` 1.2.0 y `versionCode` 3. `android.hardware.telephony` no es obligatorio.
- `allowBackup=false`, con reglas de copia y transferencia.
- Componentes propios: `MainActivity` (lanzador), `CallFilterService` (`BIND_SCREENING_SERVICE`), `ProtectionTileService` (`BIND_QUICK_SETTINGS_TILE`) y `NoticeDismissReceiver` (no exportado).
- En el APK **debug** aparecen además `PreviewActivity` (ui-tooling) y `ComponentActivity` (ui-test-manifest). El manifiesto fusionado **release** no los tiene.
- Dependencias en release: solo grupos `androidx.*`, `org.jetbrains.*`, `com.google.guava` (listenablefuture, de AndroidX), `com.squareup.okio` (E/S de DataStore, no red) y `org.jspecify`. No hay Firebase, Play Services, analítica, anuncios ni clientes HTTP.

| Entregable | Bytes | SHA-256 |
|---|---|---|
| `entregables/OffRing-SoloContactos-debug.apk` (versión 1.2.0, copia de `app/build/outputs/apk/debug/app-debug.apk`; mismo SHA-256 que el `base.apk` instalado en el emulador) | 38 069 780 | `037abea018309a4164482b4bbe1ece860a3d3e3ef1218dc7d6aa5ece8a0d60f1` |
| `entregables/OffRing-SoloContactos-proyecto.zip` | ver `entregables/SHA256SUMS.txt` | El ZIP contiene este documento, así que su hash no puede escribirse aquí |

Verificación del ZIP:

- `tools/package.ps1` abre el ZIP ya escrito y comprueba las entradas obligatorias. Rechaza entradas prohibidas (`build`, `.gradle`, `.idea`, `.kotlin`, `tmp`, `local.properties`, llaves y credenciales) y rutas personales dentro de los archivos de texto. Resultado con la versión 1.2.0: 140 entradas y ningún problema (129 en la 1.1.0).
- **Compilación limpia desde el ZIP (versión 1.2.0):** se extrajo en una carpeta temporal fuera del proyecto, sin `local.properties` (solo `ANDROID_HOME`). Se ejecutaron `gradlew :app:assembleDebug :app:testDebugUnitTest`: BUILD SUCCESSFUL, **131 pruebas, 0 fallos** en 13 clases. El APK resultante tiene las mismas 162 entradas que el entregado y los mismos tamaños sin comprimir, salvo `classes5.dex` (12 bytes más). `dexdump` muestra las mismas 289 clases; la única diferencia de código es una constante en un método de `HistoryScreensKt`: la máscara `$changed` con la que Compose decide si puede saltarse una recomposición vale 0 («desconocida») en la compilación incremental del proyecto y un valor calculado en la limpia. No cambia el comportamiento. Se entrega el APK compilado en el proyecto porque es el que se instaló y probó en el emulador. Tamaño total: 37 419 541 bytes el de la compilación limpia, frente a 38 069 780 el entregado (el empaquetado incremental comprime distinto).
- Con la versión 1.1.0 (129 entradas) la misma comprobación dio BUILD SUCCESSFUL y 102 de 102. Tras la comprobación de la 1.2.0 solo cambió esta nota; el ZIP entregado se comparó archivo por archivo con la copia comprobada.

## 6. Protocolo en los teléfonos (pendiente)

Para cada equipo (Galaxy S22+ y Redmi Note 12 Pro, con la variante identificada) y cada tema (claro y oscuro), anota en `MATRIZ_DISPOSITIVOS.csv`. Las llamadas deben venir **de una segunda línea autorizada por ti**. Usa números ficticios o enmascarados en la evidencia.

| Caso | Pasos | Esperado |
|---|---|---|
| 01 | Cancelar el selector; volver a abrirlo y conceder; recibir una llamada **antes** de confirmar; confirmar | Mensaje sin activar; la llamada intermedia suena; queda activo solo tras confirmar |
| 02 | Llamar desde un contacto guardado; desde un número sin guardar dos veces; guardarlo y repetir; borrarlo y repetir (dar unos segundos a Android) | El contacto suena; el desconocido se rechaza las dos veces sin sonar; tras guardarlo suena; tras borrarlo se rechaza |
| 03 | Pausa de 15, 30 y 60 min; llamar durante la pausa y justo después del vencimiento con la app cerrada; pausa a las 23:50 de 30 min; reanudar; desactivar | Suena durante la pausa y se rechaza desde el vencimiento; muestra «mañana a las 00:20»; desactivar deja pasar todo |
| 04 | Retirar de recientes; bloquear; dejar en reposo 30 min; ahorro de batería; reiniciar con PIN y llamar **antes** de desbloquear; desbloquear sin abrir la app; sin datos ni Wi-Fi; cada SIM; VoLTE y Wi-Fi Calling | Rechaza en todos, salvo antes del primer desbloqueo, donde pasa (límite documentado) |
| 05 | Denegar y luego permitir avisos; quitar el rol en Apps predeterminadas; «Forzar detención»; reabrir | «Falta autorización» con recuperación; anotar si el fabricante impide filtrar tras forzar la detención |
| 06 | Activar el historial; rechazar varias; abrir el detalle bloqueado y desbloqueado; recientes; borrar uno y todos; apagar conservando y borrando; Smart Switch o Mi Mover | El número completo solo aparece en el detalle desbloqueado; recientes no lo muestra; no viaja en la transferencia |
| 07 | 100 llamadas sin guardar (registrar `adb logcat -s OffRingDecision:D`) separando frío y caliente; sin red; TalkBack | 95/100 ≤ 1 s, todas < 5 s; TalkBack lee estados y botones |
| 08 (OP-05) | Instalar el APK **desde el teléfono** (no con `adb`); activar «Borrar rechazos del registro»; anotar si aparece el diálogo de permisos o un aviso de «ajuste restringido»; llamar desde un número sin guardar; abrir el registro de la app Teléfono; quitar el permiso en la ficha de la app y repetir; concederlo de nuevo | Con permiso, el rechazo desaparece del registro de la app Teléfono en segundos y queda en el historial de OffRing; las llamadas que sonaron siguen; sin permiso, el rechazo queda y Privacidad lo indica. Anotar si la app Teléfono de la marca guarda otra copia (por ejemplo, la app Seguridad de Xiaomi) |
| V01–V07 | Según la página 14 de la especificación (ver TRAZABILIDAD.md) | Según la tabla V |

## 7. Lo que no se ejecutó, y por qué

- **Teléfonos físicos:** ninguno conectado. Todo lo de §6 está pendiente.
- **Android 10:** no hay imagen API 29 instalada; descargarla no se hizo sin tu autorización. Para hacerlo: SDK Manager › System Images › Android 10 (Google APIs x86_64), crear el AVD y ejecutar `connectedDebugAndroidTest`.
- **Primer desbloqueo con PIN:** requiere poner un PIN en el AVD, que es un cambio de seguridad. No se hizo; el comportamiento esperado está en DECISIONES D-43.
- **TalkBack real:** se verificaron las descripciones de accesibilidad con uiautomator y pruebas Compose, pero no la navegación por voz.
- **Dos SIM, VoLTE y Wi-Fi Calling:** el emulador no los representa.
- **OP-05 en Samsung y Xiaomi:** el borrado se probó con el proveedor del registro de AOSP y con `adb install`, que permite los permisos restringidos. Falta comprobar el instalador del teléfono (puede no permitir `WRITE_CALL_LOG` en un APK instalado a mano), el proveedor del registro de One UI y MIUI/HyperOS y si la app Teléfono de la marca guarda otra copia (caso 08 de §6).
- **Repetir las instrumentadas tras los dos últimos cambios de texto:** no se hizo para no interrumpir el uso del emulador (§1).
