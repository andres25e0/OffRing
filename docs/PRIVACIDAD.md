# Privacidad

Resumen: Solo Contactos decide en el teléfono, sin cuenta, sin internet y sin leer la agenda. Por defecto no guarda ningún número.

## 1. Qué datos existen y dónde

| Dato | Cuándo existe | Dónde | Cuánto dura | Quién lo ve |
|---|---|---|---|---|
| Preferencias: activado, pausa, tema, aviso y reglas opcionales | Siempre | DataStore en el almacenamiento privado de la app (cifrado por credencial) | Hasta que se cambien, se restablezca o se desinstale | Solo la app |
| Historial de rechazos: número completo, fecha y hora, motivo | Solo si el usuario activa «Guardar historial» y acepta el aviso | Room (`offring_database`), almacenamiento privado | 30 días; se purga al leer y al guardar | Lista enmascarada (dos últimos dígitos). Número completo solo en el detalle, con el teléfono desbloqueado y la ventana protegida |
| Totales para estadísticas (desde 1.3.0): cuántos rechazos hubo en cada franja de 15 minutos, **sin números** | Solo con el historial activado y su consentimiento vigente; al actualizar desde la 1.2.0 se cuentan los registros que ya había | Room (`offring_database`, tabla `rejection_totals`) | Más de 30 días: se conservan tras la purga del historial. Se borran al borrar todo el historial, al apagarlo eligiendo borrar y al restablecer; borrar un registro lo resta | Historial › Estadísticas (solo cifras) |
| Excepciones (OP-01) y reglas de lada u horario (OP-02) | Solo si el usuario las crea | DataStore | Hasta que venzan o se borren | Solo la app; las excepciones se muestran en una pantalla protegida |
| Huella del segundo intento (OP-03) | Solo si está activado | Memoria del proceso; nunca se escribe en disco | 3 minutos como máximo | Nadie |
| Diagnóstico | Al fallar la lectura o la respuesta | DataStore: solo el último código de fallo | Hasta que se borre desde Diagnóstico | Solo la app. Sin número, hora ni contador |
| Latencias recientes | En memoria, mientras vive el proceso | Memoria | Se pierden al cerrar el proceso | Pantalla de diagnóstico (solo cifras) |
| OP-05 «Borrar rechazos del registro»: si está activada y desde qué instante | Solo si el usuario la activa (apagada de fábrica) | DataStore | Hasta que se apague, se apague el historial, se restablezca o se desinstale | Solo la app. No contiene números |
| Contador de entradas borradas del registro de Android | Mientras vive el proceso | Memoria | Se pierde al cerrar el proceso | Diagnóstico (solo la cifra) |

No se recolectan IMEI, número de serie, número de teléfono propio, identificador publicitario, ubicación, agenda ni registro de llamadas. Con OP-05 la app **borra** del registro de Android las llamadas que ella misma rechazó, pero no puede leerlo.

## 2. Permisos

- **Pedidos:**
  - `POST_NOTIFICATIONS`, solo en Android 13 o superior y solo cuando el usuario activa «Aviso de estado».
  - `WRITE_CALL_LOG` (desde la versión 1.2.0), solo cuando el usuario activa «Borrar rechazos del registro» (OP-05) y después del aviso de privacidad de esa opción. Es la parte de escritura del permiso del registro de llamadas; Android lo presenta como «acceder al registro de llamadas», pero sin `READ_CALL_LOG` la app no puede consultarlo (comprobado: `Permission Denial … requires android.permission.READ_CALL_LOG`). Se puede quitar en la ficha de la app, en Permisos. Es un permiso restringido: con `adb install` queda permitido; al instalar el APK desde el teléfono hay que comprobarlo en cada marca (GALAXY_S22_PLUS.md, REDMI_NOTE_12_PRO.md).
  - `RECEIVE_BOOT_COMPLETED` (desde la versión 1.3.0), sin diálogo: Android lo concede al instalar. Solo lo usa `NoticeBootReceiver` para volver a publicar el aviso de estado fijo al encender el teléfono o actualizar la app. El receptor no se exporta y está deshabilitado mientras el aviso esté apagado (DECISIONES D-45). No lee ni guarda nada.
- **Generado por AndroidX:** `com.example.offring.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. Es de firma, interno de la app y no da acceso a datos.
- **Eliminados explícitamente del manifiesto** (`tools:node="remove"`, por si una biblioteca los añadiera): `INTERNET`, `ACCESS_NETWORK_STATE`, `READ_CONTACTS`, `WRITE_CONTACTS`, `READ_CALL_LOG`, `READ_PHONE_STATE`, `READ_PHONE_NUMBERS`, `CALL_PHONE`, `ANSWER_PHONE_CALLS`, `READ_SMS`, `SEND_SMS`, `RECEIVE_SMS`, `RECORD_AUDIO`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `SYSTEM_ALERT_WINDOW`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `SCHEDULE_EXACT_ALARM`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` y `com.google.android.gms.permission.AD_ID`.
- **Rol:** `ROLE_CALL_SCREENING` (identificación y filtrado de llamadas). No se pide ser la app de Teléfono.
- **Servicio:** `CallFilterService` exige `BIND_SCREENING_SERVICE`, así que solo Telecom puede vincularlo.

La auditoría del APK está en PRUEBAS.md §5.

## 3. Sin red ni terceros

- No hay permiso `INTERNET`, por lo que la app no puede abrir conexiones.
- Dependencias: solo AndroidX (Compose, Activity, Lifecycle, DataStore, Room, Core) y kotlinx-coroutines. No hay Firebase, Google Play Services, analítica, anuncios ni SDK de terceros (PRUEBAS.md §5).
- El APK release tampoco lleva el bloque cifrado con la lista de dependencias que Android Studio añade para Google Play (DECISIONES D-07).
- No hay servidores ni cuentas.

## 4. Exposición del número

| Superficie | Medida |
|---|---|
| Lista del historial | «••• •••• ••NN». TalkBack lee «Número terminado en N N». |
| Detalle | Solo con el dispositivo desbloqueado (`KeyguardManager.isDeviceLocked`). `FLAG_SECURE` y, en API 33+, `setRecentsScreenshotEnabled(false)` mientras está abierto. Se cierra al pasar a segundo plano. El texto no es seleccionable, así que no se puede copiar. |
| Recientes | La vista de recientes no muestra el detalle: la ventana es segura y el detalle se cierra en `ON_STOP`. |
| Avisos | El aviso de estado nunca contiene números. Es silencioso, de baja importancia, sin acciones y con visibilidad privada y una versión pública genérica. Desde la 1.3.0 es fijo: queda hasta que se apaga en Ajustes (DECISIONES D-45). Un rechazo no genera ningún aviso (`setSkipNotification(true)`). |
| Estadísticas | Totales, gráficas y tablas sin números. «Números que más insisten» muestra solo los dos últimos dígitos (TalkBack: «Número terminado en N N»). El número completo se abre como el detalle del historial: con el teléfono desbloqueado y la ventana protegida. Si el teléfono está bloqueado, el aviso aparece junto a la lista. El estado guardado de la pantalla recuerda el instante del último rechazo, no el número. |
| Excepciones | La pantalla de excepciones (números completos) usa ventana segura. Las reglas solo contienen ladas y horarios. |
| Logcat | Las versiones release no escriben nada. Las debug escriben solo `decision`, `reason`, latencia y si fue en frío, sin número, y con OP-05 cuántas filas se borraron (`OffRingCallLog deleted=N`). |
| Errores | El diagnóstico guarda solo un código técnico. |
| Copias y transferencias | `allowBackup="false"`, más `backup_rules.xml` y `data_extraction_rules.xml` que excluyen todo el contenido. |

**Registro de llamadas de Android:** Android y la app Teléfono conservan su propio registro, que incluye las rechazadas (`setSkipCallLog` solo funciona para apps del sistema). Con OP-05 apagada (de fábrica), la app no lo toca y borrar su historial no lo borra. Con OP-05 activada, cada rechazo de OffRing se borra de ese registro unos instantes después (en el emulador, a los 0.4 s) y queda solo en el historial de la app; no se borran las llamadas que sonaron, las de otros filtros ni los rechazos anteriores a la activación. Fuera del alcance de la app: copias del registro que el teléfono ya haya subido a la nube, el registro de la operadora y registros propios de algunas marcas (por ejemplo, el de llamadas bloqueadas de la app Seguridad de Xiaomi). La app lo explica en Historial, en Privacidad, en el aviso de la opción y en el aviso de privacidad.

## 5. Control del usuario

- **Activar el historial:** aviso con su finalidad, los datos que se guardan y el plazo de 30 días. Solo se guardan eventos futuros; no se importan llamadas anteriores. Desde la 1.3.0, el aviso dice además que se guardarán totales sin números para las estadísticas y que se conservan hasta borrar el historial.
- **Apagar el historial:** diálogo con «Cancelar», «Apagar y conservar» y «Apagar y borrar», que indica cuántos registros hay. «Apagar y conservar» también conserva las estadísticas; «Apagar y borrar» las borra.
- **Borrar uno o todos:** con confirmación. Una escritura en curso no hace reaparecer lo borrado (época persistente más mutex, ver DECISIONES D-31). Borrar uno también lo resta de las estadísticas; borrar todo borra también las estadísticas, incluso cuando ya no quedan registros de los últimos 30 días.
- **«Borrar rechazos del registro» (OP-05):** apagada de fábrica. Al activarla se muestra un aviso (qué hace, que activa el historial, el permiso de solo escritura y sus límites) antes del diálogo de Android. Si Android no concede el permiso, la opción no se activa. Se apaga con el mismo interruptor, sin confirmación; la app sugiere quitar el permiso en la ficha de la app. Apagar el historial también la apaga.
- **Restablecer:** con confirmación. Apaga el filtro, borra preferencias, historial, estadísticas, reglas y diagnóstico, y explica que la autorización de Android se retira aparte, en Apps predeterminadas. También apaga OP-05; el permiso del registro, si se concedió, se quita aparte en la ficha de la app.
- **Desinstalar** borra todos los datos de la app.

## 6. Comprobaciones

`ManifestAuditTest`, `HistoryRepositoryTest` (incluidos los totales), `HistoryMigrationTest`, `StatusNoticeDeviceTest`, `UiFlowTest.d46_*`, `ScreeningCoordinatorTest`, `CallLogCleanupTest`, `CallLogEraserDeviceTest` (proveedor real), `UiFlowTest.v07_*`, `UiFlowTest.case06_*`, `UiFlowTest.op05_*`; en el emulador, `dumpsys window`, la captura negra del detalle y el Logcat del proceso sin números. Los detalles están en PRUEBAS.md.
