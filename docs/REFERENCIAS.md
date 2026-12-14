# Referencias

- **Especificación:** `Filtro_Android_15_paginas.pdf`, versión 2.0 (12 dic 2026), 15 páginas, con ocho imágenes de referencia. Las imágenes guiaron la composición visual; no se incluyen como capturas del producto.
- [CallScreeningService](https://developer.android.com/reference/android/telecom/CallScreeningService): elegibilidad, exclusión de contactos cuando la app no tiene `READ_CONTACTS`, plazo de respuesta y dirección de la llamada.
- [CallScreeningService.CallResponse.Builder](https://developer.android.com/reference/android/telecom/CallScreeningService.CallResponse.Builder): combinaciones de `setDisallowCall`, `setRejectCall`, `setSkipNotification` y `setSkipCallLog` (este último solo aplica a apps del sistema).
- [RoleManager](https://developer.android.com/reference/android/app/role/RoleManager): `isRoleAvailable`, `isRoleHeld`, `createRequestRoleIntent` y `ROLE_CALL_SCREENING`.
- [Permiso de notificaciones en tiempo de ejecución](https://developer.android.com/develop/ui/views/notifications/notification-permission): `POST_NOTIFICATIONS` desde Android 13. En el emulador se observó que el sistema lo concede al titular del rol de filtrado (`GRANTED_BY_ROLE`).
- [Copias de seguridad y transferencia](https://developer.android.com/identity/data/autobackup): `allowBackup`, `fullBackupContent` y `dataExtractionRules`.
- [TileService](https://developer.android.com/reference/android/service/quicksettings/TileService): `unlockAndRun` para exigir el desbloqueo.
- [Direct Boot](https://developer.android.com/privacy-and-security/direct-boot): una app que no es `directBootAware` no se ejecuta antes del primer desbloqueo.
- [Notas de versión de AGP 9](https://developer.android.com/build/releases/gradle-plugin): Kotlin incorporado y `compileSdk` con versión menor.
- [Compose BOM](https://developer.android.com/develop/ui/compose/bom/bom-mapping): correspondencia de 2026.12.00 con Compose 1.13.1 y Material 3 1.5.0.

Son rutas de la documentación oficial de Android usadas como referencia. Los enlaces no se volvieron a comprobar en línea en esta sesión, porque la app y su compilación no lo necesitan. No se copió contenido de esas páginas.
- [CallLog.Calls](https://developer.android.com/reference/android/provider/CallLog.Calls): columnas `BLOCK_REASON` (`BLOCK_REASON_CALL_SCREENING_SERVICE` = 1), `CALL_SCREENING_COMPONENT_NAME` y `DATE` (API 29+), que OP-05 usa para elegir qué borrar.
- [Permisos de Android: `WRITE_CALL_LOG` y `READ_CALL_LOG`](https://developer.android.com/reference/android/Manifest.permission#WRITE_CALL_LOG): son permisos separados; OP-05 pide solo el de escritura. Ambos pertenecen al grupo de registro de llamadas y son permisos restringidos.
- [Permisos restringidos y «ajustes restringidos»](https://developer.android.com/guide/topics/permissions/overview#restricted-permissions): por qué la concesión puede depender de cómo se instaló el APK; se comprueba en cada teléfono.
- [BlockedNumberContract](https://developer.android.com/reference/android/provider/BlockedNumberContract): la lista «Números bloqueados» del sistema solo la puede modificar la app de Teléfono o de SMS predeterminada, o la operadora; por eso OP-05 no la toca.
- [Cambios de comportamiento de Android 14: notificaciones no descartables](https://developer.android.com/about/versions/14/behavior-changes-all#non-dismissable-notifications): desde Android 14 el usuario puede deslizar las notificaciones `setOngoing(true)`, salvo en la pantalla de bloqueo y con «Borrar todo». Por eso el aviso fijo (1.3.0, DECISIONES D-45) se vuelve a publicar desde su `deleteIntent`.
- [Transmisiones implícitas exentas](https://developer.android.com/develop/background-work/background-tasks/broadcasts/broadcast-exceptions): `BOOT_COMPLETED` y `MY_PACKAGE_REPLACED` siguen llegando a receptores declarados en el manifiesto, que el aviso fijo usa para volver tras reiniciar o actualizar.
- [Reducir, ofuscar y optimizar la app (R8)](https://developer.android.com/topic/performance/app-optimization/enable-app-optimization) y [perfiles de referencia](https://developer.android.com/topic/performance/baselineprofiles/overview): APK release de la 1.3.0 (DECISIONES D-07 y D-08).
