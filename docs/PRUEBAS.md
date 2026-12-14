# Pruebas y resultados

Fechas de ejecución: 12, 13 y 14 de diciembre de 2026 (hora del emulador en UTC). La versión actual es la **1.3.0**: aviso de estado fijo, estadísticas, ajustes del fabricante y APK release (§4.4 y §4.5). La 1.2.0 añadió la opción OP-05 «Borrar rechazos del registro» (§4.3). Todos los resultados de este documento son **reales** y se obtuvieron en esta PC (Windows 11) y en el emulador local. Las llamadas se **simularon** con el módem del emulador (`adb emu gsm call`) y números ficticios 555; no se hizo ninguna llamada real.

## 0. Estado por nivel

| Nivel | Estado | Detalle |
|---|---|---|
| Código | Completo | 50 requisitos y OP-01 a OP-04 implementados, más OP-05 (1.2.0) y, en la 1.3.0, el aviso fijo, las estadísticas y los ajustes del fabricante, añadidos a petición del usuario (TRAZABILIDAD.md) |
| Compilación y APK | Generados y comprobados | `assembleDebug` y `assembleRelease` correctos. El APK de depuración es el instalado en el emulador; el release se firma con la llave de depuración (DECISIONES D-07). SHA-256 en §5 |
| Pruebas JVM | 158 de 158 aprobadas (16 clases) | §2 |
| Lint | 0 errores, 3 avisos informativos | §1 |
| Pruebas instrumentadas | **45 de 45 aprobadas** con la versión 1.3.0 (9 clases) | §3 |
| Recorrido en emulador | Aprobado con observaciones | §4: rol real, llamadas simuladas, vencimiento de pausa, retirada y recuperación del rol, reinicio, Doze, sin red y latencia; OP-05 con el permiso real (§4.3); app «Restringida» (§4.4); actualización a la 1.3.0, estadísticas y aviso fijo (§4.5) |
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
| `gradlew.bat :app:testDebugUnitTest` | BUILD SUCCESSFUL: **158 pruebas, 0 fallos, 0 omitidas** (14 dic, versión 1.3.0). La 1.2.0 dio 131 de 131 y la 1.1.0, 102 de 102 con `--rerun-tasks` |
| `gradlew.bat :app:lintDebug` | BUILD SUCCESSFUL: **0 errores, 3 avisos** (también con las versiones 1.2.0 y 1.3.0; la última vez, el 14 dic con el `build.gradle.kts` final). Los tres avisos son `NewerVersionAvailable` / `AndroidGradlePluginVersion` (Gradle 9.9.4, AGP 9.5.3 y el complemento Compose 2.5.0) y no se adoptaron (DECISIONES D-03). No se suprimió ninguna comprobación |
| `gradlew.bat :app:assembleDebug` | BUILD SUCCESSFUL. `app-debug.apk` 1.3.0 de 37 685 501 bytes (SHA-256 en §5): es exactamente el archivo instalado en el emulador al terminar §4.5 (mismo SHA-256 que su `base.apk`). Los bytes pueden variar entre compilaciones incrementales. La 1.2.0 medía 38 069 780 bytes |
| `gradlew.bat :app:assembleRelease` | BUILD SUCCESSFUL. `app-release.apk` 1.3.0 de 3 317 021 bytes, firmado con la llave de depuración (esquema v2, `CN=Android Debug`), no depurable y con el perfil de referencia (`assets/dexopt/baseline.prof`). La primera compilación limitaba R8 a las bibliotecas y se cerraba al abrir (§4.5). El recorrido de §4.5 se hizo con una compilación de 3 321 117 bytes que aún llevaba el bloque de dependencias para Google Play; sin él, las 115 entradas del APK son idénticas y solo cambia el bloque de firma. DECISIONES D-07 y D-08 |
| `adb install -r` de los dos APK y `adb shell am instrument -w -r com.example.offring.test/androidx.test.runner.AndroidJUnitRunner` | **45 pruebas, 0 fallos, 0 omitidas** (14 dic 2026, versión 1.3.0, 90 s; `docs/evidencias/instrumentadas_emulador_1.3.0.txt`). Se usó `am instrument` porque `connectedDebugAndroidTest` desinstala la app al terminar y se pierden el rol, los datos y el permiso de OP-05. La primera ejecución dio 42 de 45. Fallaron dos esperas de `UiFlowTest`: un «Volver» que quedaba fuera de la vista tras desplazarse, y el aviso de desbloqueo de Estadísticas, que salía arriba de la pantalla y empujaba la fila tocada; ahora sale junto a la lista. También falló `HistoryMigrationTest`, por `MigrationTestHelper` (DECISIONES D-63). Las tres se corrigieron |
| `gradlew.bat :app:connectedDebugAndroidTest` (1.2.0) | BUILD SUCCESSFUL: **35 pruebas, 0 fallos, 0 omitidas** (13 dic 2026, 19:27 UTC, versión 1.2.0). Después solo cambiaron dos frases de `strings.xml` (redacción del aviso de OP-05), que ninguna prueba compara y que se comprobaron en pantalla; no se repitió para no interrumpir el uso del emulador. La versión 1.1.0 dio 30 de 30 (18:22 UTC). Ejecuciones anteriores: dos fallidas, corregidas (desajuste de corrutinas en el APK, D-04, y ayudantes de clic de la prueba), y una de 28 de 28 antes de renombrar las pruebas y añadir `MainActivitySmokeTest` |

**Nota sobre lint.** La primera ejecución usó un script de inicialización con otro directorio de compilación. Un daemon de Gradle 8.10.2 que no inició esta sesión bloqueaba `app\build\intermediates\lint-cache`. El 13 de diciembre ese daemon ya no existía y `gradlew.bat :app:lintDebug` se ejecutó de la forma normal, con el mismo resultado: **0 errores, 3 avisos** (`docs/evidencias/lint-results-debug.txt`, rutas personales sustituidas por `<proyecto>`).

## 2. Pruebas JVM (`app/src/test`)

| Clase | Pruebas | Qué cubre |
|---|---|---|
| CallDecisionEngineTest | 32 | Motor: estados, pausa exacta, medianoche, reloj hacia atrás, exclusiones, precedencia OP-01 a OP-03 |
| ScreeningCoordinatorTest | 18 | Respuesta única, salida de contingencia < 5 s, fallos de lectura y respuesta, historial después de responder; OP-05 solo después de responder y guardar, solo en rechazos y sin afectar la decisión |
| MainViewModelTest | 26 | Rol re-comprobado, confirmación separada, pérdida del rol, pausa, avisos, historial, restablecer, reglas; OP-05: sin permiso no se activa, al concederlo activa historial y borra, apagar, permiso retirado, pendientes al abrir; tarjeta de ajustes del fabricante (1.3.0) |
| HistoryRepositoryTest | 17 | Consentimiento, épocas, borrado con escrituras en curso, 30 días, orden y conteo. Totales de las estadísticas (1.3.0): por franja, sin consentimiento no cuentan, la purga los conserva, borrar uno resta, borrar todo, apagar borrando y restablecer los borran, todo en una transacción |
| StatsCalculatorTest | 12 | Estadísticas (1.3.0): hoy, semana desde el domingo, mes, año y total; hora local; 30 días; cambio de zona horaria (incluida una de media hora); mismo número en varios formatos; los cinco que más insisten; datos vacíos; picos; empates del día récord |
| CallLogCleanupTest | 19 | OP-05: apagada de fábrica, activación con historial e instante, apagar y restablecer, criterio de borrado, permiso ausente o retirado, errores del proveedor, reintentos acotados |
| PhoneNumbersTest | 6 | Normalización mexicana, elegibilidad, máscara de dos dígitos |
| ProtectionStatusTest | 5 | Estados visibles derivados de datos verificados, «mañana», mosaico, restablecer |
| OptionalRulesCodecTest | 4 | Codificación de reglas, entradas corruptas, validación de lada |
| ContrastTest | 3 | Paleta exacta y contraste 4.5:1 en texto y 3:1 en iconos, claro y oscuro |
| DecisionMetricsTest | 3 | Frío y caliente, p95 de las últimas 100, release sin serie |
| SecondAttemptMemoryTest | 3 | Ventana de 3 min, reloj hacia atrás, límite de memoria |
| SettingsPersistenceTest | 2 | Instalación nueva apagada; persistencia tras reiniciar el proceso |
| DeviceGuidanceTest | 5 | Ajustes del fabricante (1.3.0): tarjeta solo en Samsung y Xiaomi con el filtro activo o en pausa; «Ya los revisé» no oculta la advertencia de «Restringida»; marca por fabricante o por marca comercial |
| NoticePolicyTest | 2 | Aviso fijo (1.3.0): tope de 20 publicaciones por minuto y ventana deslizante |
| EngineTimingTest | 1 | 100 decisiones del motor |
| **Total** | **158** | **0 fallos** |

**Solo el motor**, sin Telecom ni proceso: `EngineTimingTest` mide 100 decisiones del motor puro en la JVM:

```
MOTOR_100 p50_us=5 p95_us=10 max_us=178 dentro_1s=100
```

Esta cifra **no** es la latencia de una llamada; la de extremo a extremo está en §4.2.

Limitación del host: en la JVM de Windows, DataStore no puede reemplazar un archivo existente al renombrar, así que las escrituras consecutivas, el archivo corrupto y la época del historial se prueban en el dispositivo (`SettingsStoreDeviceTest`, §3). Ver DECISIONES D-61.

## 3. Pruebas instrumentadas (`app/src/androidTest`, emulador API 37)

| Clase | Pruebas | Resultado (14 dic, versión 1.3.0) | Qué cubre |
|---|---|---|---|
| ManifestAuditTest | 5 | 5/5 | Solo `POST_NOTIFICATIONS`, `WRITE_CALL_LOG` y `RECEIVE_BOOT_COMPLETED` (más el permiso interno de AndroidX), nunca `READ_CALL_LOG`; el receptor de arranque no se exporta y viene deshabilitado; servicio protegido por `BIND_SCREENING_SERVICE`, sin copias, sin accesibilidad ni administración, rol disponible |
| TelecomResponseTest | 3 | 3/3 | `CallResponse` real: rechazo = disallow + reject + skipNotification sin silenciar; permitir = todo falso; presentación ausente = visible |
| HistoryDatabaseTest | 2 | 2/2 | Room real en memoria: orden, purga y borrado; totales que suman, restan y se borran |
| HistoryMigrationTest | 1 | 1/1 | Archivo con el esquema de la 1.2.0 abierto con la base actual: conserva los registros y los cuenta en los totales (DECISIONES D-63) |
| StatusNoticeDeviceTest | 3 | 3/3 | Aviso fijo con el `NotificationManager` real: `FLAG_ONGOING_EVENT` y `deleteIntent`; receptor de arranque habilitado solo con el aviso encendido; si se retira, vuelve mientras esté encendido y no vuelve una vez apagado |
| SettingsStoreDeviceTest | 3 | 3/3 | DataStore real: escrituras consecutivas y reinicio, archivo corrupto → valor seguro, época creciente |
| UiFlowTest | 24 | 24/24 | Flujos V01–V07, casos 01, 03 y 06, OP-05 (aviso antes del permiso, permiso denegado, permiso retirado), ajustes del fabricante (D-44) y estadísticas (D-46: totales, máscara, desbloqueo, ventana protegida y tabla) con la interfaz real; los nombres de los métodos llevan el identificador de la especificación (por ejemplo `v06_pauseAt2350For30MinutesSaysTomorrow0020AndCancelKeepsFilter`) |
| MainActivitySmokeTest | 2 | 2/2 | `MainActivity` real con recreación; nunca «Protección activa» sin rol |
| CallLogEraserDeviceTest | 2 | 2/2 | OP-05 contra el proveedor real del registro: con solo `WRITE_CALL_LOG` borra exactamente los rechazos de OffRing desde la activación (2 de 6 filas de prueba) y no puede leer el registro (`Permission Denial`); columnas iguales a `CallLog.Calls` |
| **Total** | **45** | **45/45** | Lista por prueba: `docs/evidencias/instrumentadas_emulador_1.3.0.txt`. Informe de la 1.2.0 (35/35): `docs/evidencias/instrumentadas_emulador_api37.xml` |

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

### 4.4 App «Restringida» en AOSP (13 dic, 20:05 UTC, versión 1.2.0)

Se probó antes de escribir la guía de ajustes del fabricante de la 1.3.0 (DECISIONES D-44), para saber si la restricción de segundo plano de Android impide filtrar.

| Paso | Resultado |
|---|---|
| `cmd appops set com.example.offring RUN_ANY_IN_BACKGROUND ignore` y `am set-standby-bucket com.example.offring restricted` (lo mismo que elegir «Restringida» en la batería de la app); proceso terminado con `am kill` | Grupo `RESTRICTED`, sin proceso |
| Llamada simulada sin guardar | Telecom inició el proceso y OffRing rechazó: `REJECT UNSAVED_NUMBER`, en frío, 121 ms (`process_age_ms=595`). OP-05 borró la entrada del registro (`deleted=1`) |
| Restaurar | `RUN_ANY_IN_BACKGROUND default` y grupo `active` |

En AOSP, la restricción no impide filtrar, porque Telecom vincula el servicio aunque la app esté restringida. Por eso la tarjeta de Inicio sobre la batería solo aparece en Samsung y Xiaomi, cuyas capas de energía pueden comportarse distinto. En las demás marcas, la restricción solo se informa en Diagnóstico.

### 4.5 Versión 1.3.0: actualización, estadísticas y aviso fijo (14 dic, 07:43–08:35 UTC)

Se actualizó con `adb install -r` sobre la 1.2.0, que conserva el rol, los datos y el permiso de OP-05. El historial estaba activado y tenía un registro del 13 de diciembre. Las llamadas se simularon con tres números ficticios 555; aquí solo aparecen sus dos últimos dígitos.

| Escenario | Resultado |
|---|---|
| Actualizar de 1.2.0 a 1.3.0 | `versionCode` 4; el rol sigue concedido. La base pasó de la versión 1 a la 2 y las estadísticas contaron el registro que ya había: «1 llamada rechazada en total» |
| 6 llamadas sin guardar de tres números (3, 2 y 1 veces) | 6 × `REJECT UNSAVED_NUMBER` (de 1.3 a 63 ms). El Historial y su tarjeta «Estadísticas» se actualizaron sin reabrir la pantalla: «7 llamadas rechazadas en total · Hoy 6 · Esta semana 7 · Este mes 7» (captura 37) |
| Pantalla Estadísticas | Totales (38); últimos 30 días con promedio «0.2 al día» y día récord; por día de la semana y por hora, con inspector al tocar (39); «Números que más insisten»: ••67 con 3 y ••43 con 2, y «4 números distintos» (40); tema claro (41) |
| Número que insiste, teléfono desbloqueado | Diálogo con el número completo, ventana `SECURE` en `dumpsys window`; al cerrarlo no queda ninguna ventana segura |
| Activar el aviso de estado en Ajustes (42) | `flags=ONGOING_EVENT|ONLY_ALERT_ONCE|LOCAL_ONLY|SILENT`, `importance=2`, `vis=PRIVATE` y `deleteIntent`; `NoticeBootReceiver` queda habilitado |
| Deslizar el aviso en la barra (Android 17 lo permite) | `notification_canceled` y nueva publicación a los 49 ms |
| Actualizar la app con el aviso encendido | Vuelve 1.2 s después (`MY_PACKAGE_REPLACED`) |
| «Forzar detención» y actualizar | Android retira el aviso y no avisa a la app mientras esté detenida: el aviso vuelve al abrirla (DECISIONES D-42 y D-45) |
| Reiniciar el emulador sin abrir la app | Android inició el proceso para `NoticeBootReceiver` (`am_proc_start … broadcast`) 37 s después de terminar la animación de arranque, y el aviso volvió con `ONGOING_EVENT` |
| Apagar el aviso en Ajustes | Se retira y el receptor vuelve a quedar deshabilitado |
| Instrumentadas | 45 de 45 con estos mismos APK (§3) |
| APK release encima de la versión de depuración (`adb install -r`, conserva rol y datos) | La primera compilación (R8 limitado a `androidx`, `kotlin` y `kotlinx`) se cerraba al abrir: `IllegalAccessError` entre una clase movida de paquete y su superclase de Kotlin. El servicio sí rechazó una llamada. Con R8 sobre toda la app: abre en frío en 1.2 s. Inicio, Historial, Estadísticas (número completo con ventana `SECURE`), Ajustes, Diagnóstico, «Ajustes para tu teléfono», funciones opcionales y el aviso fijo funcionan sin errores en Logcat. En pausa la llamada pasa y al reanudar se rechaza y se guarda. Con el proceso terminado (`am kill`), Telecom lo inició y OffRing rechazó: 172 y 103 ms de `FILTERING_INITIATED` a `SCREENING_COMPLETED`. No escribe `OffRingDecision`. Después se reinstaló la versión de depuración (mismo SHA-256 que el entregado) |
| Release final, sin el bloque de dependencias (mismas 115 entradas que el anterior) | Se instaló encima con `adb install -r` (rol conservado) y abrió sin errores. Una llamada sin guardar se rechazó: 54 ms de `FILTERING_INITIATED` a `SCREENING_COMPLETED`, `REJECTED`. Después se reinstaló la versión de depuración (SHA-256 `b796…`, el entregado) |

La app quedó con el aviso apagado, el tema «Sistema» y el historial activado, como estaba antes de la prueba.

## 5. Auditoría del APK y del ZIP

Detalle: `docs/evidencias/auditoria_apk.txt`.

- `aapt2 dump permissions`: `android.permission.POST_NOTIFICATIONS`, `android.permission.WRITE_CALL_LOG` (solo para OP-05, desde 1.2.0), `android.permission.RECEIVE_BOOT_COMPLETED` (solo para el aviso fijo, desde 1.3.0) y `com.example.offring.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (de firma, generado por AndroidX). Nada más; `READ_CALL_LOG` no aparece ni en el APK ni en el manifiesto release.
- `minSdkVersion` 29, `targetSdkVersion` 37, `versionName` 1.3.0 y `versionCode` 4. `android.hardware.telephony` no es obligatorio.
- `allowBackup=false`, con reglas de copia y transferencia.
- Release (1.3.0): firmado con la llave de depuración (`CN=Android Debug`, esquema v2), sin `debuggable`, con los mismos permisos y componentes y con `assets/dexopt/baseline.prof`. R8 optimiza toda la app. El bloque de firma solo tiene la firma v2 y relleno: no lleva el bloque cifrado de dependencias para Google Play (DECISIONES D-07).
- Componentes propios: `MainActivity` (lanzador), `CallFilterService` (`BIND_SCREENING_SERVICE`), `ProtectionTileService` (`BIND_QUICK_SETTINGS_TILE`), `NoticeDismissReceiver` (no exportado) y, desde 1.3.0, `NoticeBootReceiver` (no exportado y deshabilitado de fábrica).
- En el APK **debug** aparecen además `PreviewActivity` (ui-tooling) y `ComponentActivity` (ui-test-manifest). El manifiesto fusionado **release** no los tiene.
- Dependencias en release: solo grupos `androidx.*`, `org.jetbrains.*`, `com.google.guava` (listenablefuture, de AndroidX), `com.squareup.okio` (E/S de DataStore, no red) y `org.jspecify`. No hay Firebase, Play Services, analítica, anuncios ni clientes HTTP.

| Entregable | Bytes | SHA-256 |
|---|---|---|
| `entregables/OffRing-SoloContactos-debug.apk` (versión 1.3.0, copia de `app/build/outputs/apk/debug/app-debug.apk`; mismo SHA-256 que el `base.apk` instalado en el emulador) | 37 685 501 | `b796164f1364ea3226f2e6888b63350ba9beea76c5f81d01103270284be76593` |
| `entregables/OffRing-SoloContactos-release.apk` (versión 1.3.0, copia de `app/build/outputs/apk/release/app-release.apk`; probado en §4.5) | 3 317 021 | `d14cb57a30ae44f503dca4f55303fca06b52a20e14ffdc3daa5af533b27060af` |
| `entregables/OffRing-SoloContactos-proyecto.zip` | ver `entregables/SHA256SUMS.txt` | El ZIP contiene este documento, así que su hash no puede escribirse aquí |

`SHA256SUMS.txt` lleva los tres hashes. En Linux, macOS o Git Bash se comprueban con `sha256sum -c SHA256SUMS.txt`, desde `entregables`; en PowerShell, con `Get-FileHash`.

Verificación del ZIP:

- `tools/package.ps1` abre el ZIP ya escrito y comprueba las entradas obligatorias. Rechaza entradas prohibidas (`build`, `.gradle`, `.idea`, `.kotlin`, `tmp`, `local.properties`, llaves y credenciales) y rutas personales dentro de los archivos de texto. Desde la 1.3.0 copia también el APK release y anota su SHA-256. Resultado con la versión 1.3.0: 158 entradas y ningún problema (140 en la 1.2.0 y 129 en la 1.1.0).
- **Compilación limpia desde el ZIP (versión 1.3.0):** se extrajo en una carpeta nueva fuera del proyecto, sin `local.properties` (solo `ANDROID_HOME`), y se ejecutaron `gradlew :app:assembleDebug :app:testDebugUnitTest :app:assembleRelease`: BUILD SUCCESSFUL, 95 tareas ejecutadas, **158 pruebas, 0 fallos** en 16 clases y ninguna advertencia del compilador. **Los dos APK salieron idénticos byte a byte a los entregados** (el SHA-256 de la tabla), así que corresponden a este código. Se comprobó en esta PC, con su llave de depuración: compilado en otra PC, el APK lleva otra firma y otro SHA-256. Para el release hizo falta quitar el bloque de dependencias para Google Play (DECISIONES D-07): con él, el mismo código daba las mismas 115 entradas y otro SHA-256 en cada compilación. Al ejecutar las pruebas, la JVM 25 avisa en la consola de que el protobuf interno de DataStore usa `sun.misc.Unsafe`; el aviso viene de la biblioteca y no se suprimió.
- Con la 1.2.0 la misma comprobación dio 131 de 131, con un APK de depuración equivalente pero no idéntico (una constante de Compose en `HistoryScreensKt` que la compilación incremental del proyecto calculaba distinto), y con la 1.1.0, 102 de 102. Tras la comprobación de la 1.3.0 solo cambiaron documentos (`README.md` y `docs/`, entre ellos esta nota) y la forma en que `tools/package.ps1` escribe `SHA256SUMS.txt` (saltos de línea LF, para que `sha256sum -c` funcione fuera de Windows); el ZIP entregado se comparó archivo por archivo con la copia comprobada.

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
| 09 (1.3.0) | Instalar el APK release encima de la versión de depuración (`adb install -r`). Activar «Aviso de estado», intentar deslizarlo y usar «Borrar todo»; reiniciar el teléfono sin abrir la app; apagarlo en Ajustes. Tras varios rechazos, abrir Historial › Estadísticas y un número que insiste con el teléfono bloqueado y desbloqueado. Revisar la tarjeta de Inicio y la guía «Ajustes para tu teléfono» | El aviso no se puede quitar o vuelve al momento; vuelve tras reiniciar (en Xiaomi puede requerir «Inicio automático»); desaparece al apagarlo. Las cifras coinciden con los rechazos. El número completo solo aparece desbloqueado y su captura sale negra. Los botones abren la ficha de la app y, en Xiaomi, el inicio automático |
| V01–V07 | Según la página 14 de la especificación (ver TRAZABILIDAD.md) | Según la tabla V |

## 7. Lo que no se ejecutó, y por qué

- **Teléfonos físicos:** ninguno conectado. Todo lo de §6 está pendiente.
- **Android 10:** no hay imagen API 29 instalada; descargarla no se hizo sin tu autorización. Para hacerlo: SDK Manager › System Images › Android 10 (Google APIs x86_64), crear el AVD y ejecutar `connectedDebugAndroidTest`.
- **Primer desbloqueo con PIN:** requiere poner un PIN en el AVD, que es un cambio de seguridad. No se hizo; el comportamiento esperado está en DECISIONES D-43.
- **TalkBack real:** se verificaron las descripciones de accesibilidad con uiautomator y pruebas Compose, pero no la navegación por voz.
- **Dos SIM, VoLTE y Wi-Fi Calling:** el emulador no los representa.
- **OP-05 en Samsung y Xiaomi:** el borrado se probó con el proveedor del registro de AOSP y con `adb install`, que permite los permisos restringidos. Falta comprobar el instalador del teléfono (puede no permitir `WRITE_CALL_LOG` en un APK instalado a mano), el proveedor del registro de One UI y MIUI/HyperOS y si la app Teléfono de la marca guarda otra copia (caso 08 de §6).
- **Instrumentadas de la 1.2.0 tras sus dos últimos cambios de texto:** no se repitieron entonces. Las de la 1.3.0 se ejecutaron con el código final de la app (§3); después solo cambió la configuración del APK release, que esas pruebas no usan.
- **Aviso fijo, estadísticas y APK release en los teléfonos:** pendientes (caso 09). One UI y MIUI/HyperOS pueden tratar distinto un aviso fijo y `BOOT_COMPLETED`; en Xiaomi, el aviso tras reiniciar puede depender del «Inicio automático».
