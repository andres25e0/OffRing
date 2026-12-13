# Trazabilidad

Fuente: `Filtro_Android_15_paginas.pdf` v2.0. La columna «Pág.» indica la página de la especificación. Las rutas son relativas a `app/src/main/java/com/example/offring/`, salvo `AndroidManifest.xml` y `res/`.

**Cómo leer el estado**

- **Automático:** lo cubre una prueba JVM o instrumentada que pasó (resultados en PRUEBAS.md §2–3).
- **Emulador:** se comprobó con la app real en el AVD Android 17 (API 37) y llamadas simuladas por el módem del emulador (PRUEBAS.md §4).
- **Físico:** pendiente en Galaxy S22+ y Redmi Note 12 Pro. No se conectó ningún teléfono, así que **ningún requisito se declara aceptado en esos equipos**.
- **Pruebas instrumentadas:** la versión 1.2.0, con los nombres de la especificación, pasó 35 de 35 (PRUEBAS.md §3).

Pruebas citadas: `Engine` = CallDecisionEngineTest, `Coord` = ScreeningCoordinatorTest, `VM` = MainViewModelTest, `Hist` = HistoryRepositoryTest, `Status` = ProtectionStatusTest, `UI` = UiFlowTest, `Manif` = ManifestAuditTest, `Tel` = TelecomResponseTest, `Store` = SettingsStoreDeviceTest, `Smoke` = MainActivitySmokeTest. OP-05 usa además CallLogCleanupTest y CallLogEraserDeviceTest.

## Requisitos funcionales (RF)

| ID | Pág. | Requisito | Implementación | Pruebas automáticas | Evidencia en emulador | Galaxy S22+ | Redmi Note 12 Pro | Estado |
|---|---|---|---|---|---|---|---|---|
| RF-01 | 2 | Comprobar compatibilidad y disponibilidad del rol | platform/RoleGateway.kt (`isRoleAvailable` → `isRoleHeld`); ui/MainViewModel.kt; ui/screens/SetupScreens.kt | VM.stateIsNotShownUntilTheRoleIsVerified; Manif.callScreeningRoleIsAvailableAndReadable; UI.unsupportedSystemCannotBeConfigured; Status.everyVisibleStateIsDerivedFromVerifiedData | Rol disponible y consultado (captura 02) | Pendiente | Pendiente | Automático + emulador |
| RF-02 | 2 | Selector oficial, sustitución informada y cancelación | RoleGateway (`createRequestRoleIntent`); ui/PlatformActions.kt; AuthorizationScreen (aviso «Android lo sustituirá») | VM.cancelledSelectorLeavesTheFilterInactive; UI.v05_case01_cancelledSelectorExplainsAndOffersDefaultApps | Diálogo real de Android (03); Cancel → mensaje y «Abrir apps predeterminadas» (04); concedido (05) | Pendiente | Pendiente | Automático + emulador |
| RF-03 | 2 | Confirmación separada; activo solo con rol | domain/CallDecisionEngine.kt (`confirmed`); MainViewModel.activate; HomeScreens (diálogo) | Engine.roleGrantedButNotConfirmedAllows; VM.grantedRoleStillNeedsExplicitConfirmation; VM.activationIsRefusedWithoutTheRole; UI.v05_case01_grantedRoleThenExplicitConfirmationActivates | Con rol y sin confirmar: `ALLOW NOT_CONFIGURED`; confirmación (06) → activo (07) | Pendiente | Pendiente | Automático + emulador |
| RF-04 | 2 | Contactos delegados a Android sin permiso de agenda | AndroidManifest.xml (`READ_CONTACTS` eliminado); service/CallFilterService.kt | Manif.installedPackageRequestsOnlyNotificationsAndCallLogWrite | Contacto ficticio guardado: Telecom `contact exists`, OffRing no invocado | Pendiente | Pendiente | Automático + emulador |
| RF-05 | 2 | Rechazo estricto, incluso si el número repite | CallDecisionEngine (paso 7); service/CallFilterService.kt (`TelecomResponses`) | Engine.activeRejectsUnsavedVisibleNumber; Engine.activeRejectsAgainWhenTheSameNumberCallsBack; Tel.rejectionDisallowsAndRejectsWithoutSilencing | Dos repeticiones: `Reject` y `REJECTED` | Pendiente | Pendiente | Automático + emulador |
| RF-06 | 2 | Pausa 15/30/60, hora local, vence por llamada | domain `PauseRules`; HomeScreens.PauseScreen; ui/UiTexts.kt; `MinuteTicker` en ui/OffRingApp.kt | Engine.pauseAppliesUntilTheExactExpiryInstant; Engine.pauseOnlyAcceptsFifteenThirtyOrSixtyMinutes; Engine.pauseCrossingMidnight…; Status.deadlineTextSaysTomorrowAfterMidnight; VM.expiredPauseIsShownAsActiveOnTheNextTick; UI.v06_* | 30 min → «En pausa hasta las 01:52», `ALLOW PAUSED` (08, 09). Pausa de 15 min vencida con la app cerrada y el proceso muerto → `REJECT` en frío (25, 29) | Pendiente | Pendiente | Automático + emulador |
| RF-07 | 2 | Apagado indefinido sin registrar llamadas permitidas | CallDecisionEngine (`FILTER_OFF`); domain/Screening.kt (solo registra rechazos) | Engine.disabledAllows; Coord.allowedCallsAreNeverRecorded; UI.case03_deactivateAsksFirstAndCancelKeepsProtection | — | Pendiente | Pendiente | Automático |
| RF-08 | 2 | Historial descendente, detalle, contador y borrado confirmado | data/HistoryRepository.kt; data/HistoryDatabase.kt; ui/screens/HistoryScreens.kt | Hist.listIsNewestFirstAndCountsToday; Hist.deleteOneRemovesOnlyThatRecord; HistoryDatabaseTest.daoOrdersPurgesAndDeletes; UI.v07_* | «HOY / 2 RECHAZOS» (13); detalle protegido (14) | Pendiente | Pendiente | Automático + emulador |

## Continuidad técnica (CT)

| ID | Pág. | Requisito | Implementación | Pruebas automáticas | Evidencia en emulador | Galaxy S22+ | Redmi Note 12 Pro | Estado |
|---|---|---|---|---|---|---|---|---|
| CT-01 | 3 | Servicio Telecom con la interfaz cerrada y la pantalla bloqueada | CallFilterService (vinculado por Telecom); AndroidManifest.xml | Manif.screeningServiceIsDeclaredForTelecomOnly | Interfaz cerrada, proceso muerto (`am kill`) y pantalla apagada: `REJECT` | Pendiente | Pendiente | Automático + emulador |
| CT-02 | 3 | Reglas y pausa persisten tras reinicio y primer desbloqueo | data/SettingsRepository.kt (DataStore) | SettingsPersistenceTest.activationPauseAndPreferencesSurviveAProcessRestart; Store.consecutiveWritesAndRestartKeepTheLastValue | Reinicio sin abrir la app: `Start proc … for bound-service` y `REJECT` | Pendiente | Pendiente | Automático + emulador. Con PIN, antes del primer desbloqueo las llamadas pasan (DECISIONES D-43); pendiente en físico |
| CT-03 | 3 | Ayuda y pruebas con ahorro de batería, sin exigir excepciones | SettingsScreens (Ayuda y Diagnóstico); manifiesto sin `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Manif.installedPackageRequestsOnlyNotificationsAndCallLogWrite | Ahorro de batería y Doze forzado: `REJECT` | Pendiente (ahorro de One UI) | Pendiente (ahorro y autoinicio de MIUI/HyperOS) | Automático + emulador |
| CT-04 | 3 | Revalidar y mostrar la pérdida del rol | MainViewModel (`onResume`); domain/ProtectionStatus.kt | VM.lostRoleIsReportedAsMissingAuthorization; UI.v02_lostRoleShowsMissingAuthorizationWithRecovery | Rol retirado → Telecom deja de consultar a OffRing y la llamada pasa; la app muestra «Falta autorización» con «Volver a configurar» (26); recuperar → `REJECT` (D-21) | Pendiente | Pendiente | Automático + emulador |
| CT-05 | 3 | Respetar «Forzar detención» y comprobar al reabrir | No hay evasión (sin receptores ni alarmas); Ayuda explica el límite | VM.stateIsNotShownUntilTheRoleIsVerified | En AOSP, Telecom volvió a vincular el servicio tras forzar la detención (`REJECT`) | Pendiente | Pendiente (MIUI/HyperOS puede impedirlo) | Automático + emulador; depende del fabricante |
| CT-06 | 3 | Aviso opcional, silencioso, descartable e independiente | platform/StatusNotices.kt; SettingsScreens (interruptor); PlatformActions.requestNotificationPermission | VM.noticesRequirePermission; VM.noticeFollowsOnlyVerifiedStates; UI.v03_themeChoiceIsSavedAndNoticeSwitchReflectsPreference | Aviso silencioso, `IMPORTANCE_LOW`, privado y sin número tras activarlo (captura 16) | Pendiente | Pendiente | Automático + emulador |
| CT-07 | 3 | Si fallan las reglas, permitir y dejar un diagnóstico técnico | domain/Screening.kt; platform/FaultStore.kt; SettingsScreens.DiagnosticsScreen | Coord.settingsReadFailureAllowsTheCallAndKeepsOnlyACode; Coord.slowSettingsReadTimesOutAndAllows; Store.corruptFileFallsBackToTheSafeDefault; VM.faultCodeIsShownAndCanBeCleared | — | Pendiente | Pendiente | Automático |

## Privacidad (PR)

| ID | Pág. | Requisito | Implementación | Pruebas automáticas | Evidencia en emulador | Galaxy S22+ | Redmi Note 12 Pro | Estado |
|---|---|---|---|---|---|---|---|---|
| PR-01 | 4 | Rol público y servicio protegido por permiso de enlace | AndroidManifest.xml (`BIND_SCREENING_SERVICE`) | Manif.screeningServiceIsDeclaredForTelecomOnly | `aapt2` (PRUEBAS §5) | Pendiente | Pendiente | Automático + auditoría APK |
| PR-02 | 4 | Pedir permiso de avisos solo al elegirlos (API 33+) | PlatformActions; MainViewModel.setNotices | VM.noticesRequirePermission | No hubo diálogo al abrir; Android concedió el permiso al titular del rol (`GRANTED_BY_ROLE`) y la app no publicó nada hasta activar el aviso. El diálogo propio se cubre con dobles | Pendiente | Pendiente | Automático + emulador |
| PR-03 | 4 | Excluir acceso a contactos, llamadas, red y otros datos | AndroidManifest.xml (`tools:node="remove"`). **Excepción a petición del usuario (1.2.0):** `WRITE_CALL_LOG` para OP-05, opcional y apagada de fábrica; `READ_CALL_LOG` sigue excluido (DECISIONES D-38) | Manif.installedPackageRequestsOnlyNotificationsAndCallLogWrite; CallLogEraserDeviceTest (la app no puede leer el registro) | `aapt2 dump permissions` (PRUEBAS §5) | Pendiente | Pendiente | Automático + auditoría APK; excepción documentada |
| PR-04 | 4 | Almacenamiento privado y fuera de copias | `allowBackup=false`; res/xml/backup_rules.xml; res/xml/data_extraction_rules.xml | Manif.backupIsDisabledAndNoAccessibilityOrAdminComponentsExist | — | Pendiente (Smart Switch) | Pendiente (Mi Mover) | Automático |
| PR-05 | 4 | Retención de 30 días; al detener, conservar o borrar | domain/HistoryPolicy.kt; HistoryRepository; SettingsScreens.PrivacyScreen | Hist.eventsOlderThanThirtyDaysArePurgedOnReadAndInsert; Hist.turningHistoryOffInvalidatesPendingWritesAndCanKeepOrDelete; UI.case06_historyNeedsConsentAndOffersKeepOrDelete | Consentimiento con el plazo (12) | Pendiente | Pendiente | Automático + emulador |
| PR-06 | 4 | Avisos sin números; los controles requieren desbloqueo | StatusNotices (`VISIBILITY_PRIVATE`, versión pública, sin acciones); platform/ProtectionTileService.kt (`unlockAndRun`) | Status.tileNeverActivatesWithoutConfirmationAndRole; VM.noticeFollowsOnlyVerifiedStates | Aviso sin número (16) | Pendiente | Pendiente | Automático + emulador |
| PR-07 | 6 | Flujo completo sin registro ni cuenta | SetupScreens; HomeScreens | UI.v01_pr07_firstOpenOffersConfigureAndNotNowWithoutAccount | Flujo completo (01–07) sin cuenta | Pendiente | Pendiente | Automático + emulador |
| PR-08 | 6 | Sin anuncios, perfiles ni seguimiento remoto | app/build.gradle.kts; `AD_ID` eliminado | Manif.installedPackageRequestsOnlyNotificationsAndCallLogWrite | Auditoría de dependencias (PRUEBAS §5) | Pendiente | Pendiente | Automático + auditoría |
| PR-09 | 6 | Historial optativo, apagado de inicio, solo eventos futuros | domain/Models.kt (`historyEnabled=false`); HistoryRepository | SettingsPersistenceTest.freshInstallIsUnconfiguredAndEverythingOptionalIsOff; Hist.historyOffStoresNothing; UI.v01_pr09_historySwitchStartsOff | Historial apagado (07, 11) | Pendiente | Pendiente | Automático + emulador |
| PR-10 | 6 | Control local, borrado y restablecimiento con explicación del rol | SettingsScreens (Restablecer); HistoryRepository.reset | Hist.resetDisablesTheFilterAndDeletesEverything; VM.resetDeletesLocalDataAndDisables; Status.resetReturnsToFactoryStateAndInvalidatesPendingHistoryWrites | — | Pendiente | Pendiente | Automático |
| PR-11 | 6 | Aviso de privacidad accesible sin red | SettingsScreens.PrivacyNoticeScreen (texto local) | UI.v01_pr09_historySwitchStartsOff (abre el aviso) | Sin internet (11) | Pendiente | Pendiente | Automático + emulador |
| PR-12 | 6 | Sin números en avisos, errores, portapapeles ni recientes | StatusNotices; FaultStore (solo código); `FLAG_SECURE` en el detalle; texto no seleccionable; Logcat solo en debug y sin número | UI.v07_listIsMaskedAndDetailNeedsUnlockAndSecureWindow; Coord.settingsReadFailureAllowsTheCallAndKeepsOnlyACode | `dumpsys window`: `SECURE`; captura negra (14); Logcat del proceso sin números (PRUEBAS §4) | Pendiente | Pendiente | Automático + emulador |

## Rendimiento y calidad (RN)

| ID | Pág. | Requisito | Implementación | Pruebas automáticas | Evidencia en emulador | Galaxy S22+ | Redmi Note 12 Pro | Estado |
|---|---|---|---|---|---|---|---|---|
| RN-01 | 5 | Plazo independiente < 5 s; meta 95/100 ≤ 1 s | domain/Screening.kt (`DEADLINE_MS` 2000, lectura 1500); platform/ExecutorDeadlineScheduler.kt | Coord.contingencyExitIsBelowTheFiveSecondTelecomLimit; Coord.contingencyExitAllowsWhenNoDecisionArrivesInTime; EngineTimingTest (`MOTOR_100`) | Protocolo de 100 decisiones (PRUEBAS §4.2) | Pendiente | Pendiente | Automático + emulador |
| RN-02 | 5 | Respuesta única y escritura posterior independiente | `ResponseGate`; ScreeningCoordinator | Coord.respondsExactlyOnceAndCancelsTheContingencyExit; Coord.simultaneousCallsEachGetTheirOwnSingleResponse; Coord.historyWriteFailureDoesNotChangeOrRepeatTheResponse; Coord.failingResponseSinkIsReportedAndNotRetried | — | Pendiente | Pendiente | Automático |
| RN-03 | 5 | Autonomía sin red, sondeos, alarmas ni servicio permanente | Manifiesto sin `INTERNET`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, alarmas ni `BOOT_COMPLETED` | Manif.* | Sin Wi-Fi ni datos: `REJECT`; tras reinicio sin abrir: `REJECT` | Pendiente | Pendiente | Automático + emulador |
| RN-04 | 5 | Español, controles de 48 dp, texto ampliado y semántica | res/values/strings.xml (`tools:locale="es"`, textos de México); ui/components/Components.kt | UI.v04_narrowScreenAndDoubleFontKeepActionsReachable | — | Pendiente (TalkBack) | Pendiente (TalkBack) | Automático; TalkBack real pendiente |
| RN-05 | 5 | Android 10+, equipos prioritarios y versión reciente | `minSdk` 29, `targetSdk` 37, comprobaciones por API | Suite instrumentada en API 37 | AVD Android 17 (API 37) | Pendiente (Android 13 de referencia) | Pendiente (identificar variante y versión) | Emulador API 37; API 29 y equipos pendientes |

## Interfaz y experiencia (RV)

| ID | Pág. | Requisito | Implementación | Pruebas automáticas | Evidencia en emulador | Galaxy S22+ | Redmi Note 12 Pro | Estado |
|---|---|---|---|---|---|---|---|---|
| RV-01 | 7 | Tres destinos con selección y Atrás predecible | ui/OffRingApp.kt (`Tab`, `BackHandler`, pila guardable) | UI (pestañas en 9 pruebas); Smoke.launchesAndSurvivesRecreation | Inicio, Historial y Ajustes (07, 10, 13) | Pendiente | Pendiente | Automático + emulador |
| RV-02 | 7 | No mostrar «activo» antes de comprobar al volver | MainViewModel (`onResume`, rol `UNKNOWN` → carga) | VM.stateIsNotShownUntilTheRoleIsVerified; Smoke.neverClaimsActiveProtectionWithoutTheRole | Tras retirar el rol, la app abre en «Falta autorización», no en «Protección activa» (26) | Pendiente | Pendiente | Automático + emulador |
| RV-03 | 8 | Paleta semántica clara y oscura definida | ui/theme/Theme.kt (`LightPalette`, `DarkPalette`) | ContrastTest.paletteUsesTheSpecifiedValues | Capturas claro y oscuro | Pendiente | Pendiente | Automático + emulador |
| RV-04 | 8 | Tema «Sistema» al inicio, cambio persistente y contraste | `Appearance.SYSTEM`; SettingsScreens | UI.v03_themeChoiceIsSavedAndNoticeSwitchReflectsPreference; ContrastTest.lightPaletteMeetsContrast / darkPaletteMeetsContrast | Capturas claro y oscuro | Pendiente | Pendiente | Automático + emulador |
| RV-05 | 8 | Escudo, pausa y advertencia acompañados de texto | Components (`StatusBadge` + título) | UI (estados por texto) | 07, 09 | Pendiente | Pendiente | Automático + emulador |
| RV-06 | 8 | Tarjetas de 16 dp y agrupación por espacios | Components (`OffCard`, `ScreenContainer`) | Revisión de código | Capturas | Pendiente | Pendiente | Emulador |
| RV-07 | 9 | Tipografía 26/34, 22/30, 16/24, 14/20 sp | ui/theme/Theme.kt (`OffRingTypography`) | Revisión de código; UI.v04 (200 %) | Capturas | Pendiente | Pendiente | Revisión + emulador |
| RV-08 | 9 | Márgenes de 20 dp, separación 8/24, ancho máximo 600, insets y desplazamiento | `ScreenContainer`; Scaffold con insets | UI.v04_narrowScreenAndDoubleFontKeepActionsReachable | Capturas | Pendiente | Pendiente | Automático + emulador |
| RV-09 | 9 | 48 dp, foco, semántica y alternativas a gestos | Components (`heightIn(min = Dimens.touch)` de 48 dp, filas de 56 dp, `ConfirmDialog` con foco en Cancelar, roles Switch/RadioButton/Tab) | UI.v04 (`assertHeightIsAtLeast(48.dp)`) | Descripciones de TalkBack verificadas con uiautomator (13); a 320 dp y fuente al 200 %, botones de 67 a 70 dp (29) | Pendiente (TalkBack) | Pendiente (TalkBack) | Automático + emulador; TalkBack real pendiente |
| RV-10 | 9 | Transiciones breves que respetan la escala de animación | `motionSpec` (150–250 ms o `snap`); `systemAnimationsDisabled` | Revisión de código | — | Pendiente | Pendiente | Revisión |
| RV-11 | 10 | Configurar o «Ahora no», sin formularios | SetupScreens.WelcomeScreen | UI.v01_pr07…; UI.v01_notNowLeadsToUnconfiguredHome | 01 | Pendiente | Pendiente | Automático + emulador |
| RV-12 | 10 | Explicar el rol y verificar el regreso sin imitar el selector | AuthorizationScreen | VM.roleResultIsRecheckedEvenWhenTheDialogSaysOk; UI.v05_* | 02–05 (el selector es el del sistema) | Pendiente | Pendiente | Automático + emulador |
| RV-13 | 11 | Sin contador ficticio con el historial apagado | HomeScreens (tarjeta «Historial desactivado») | UI.case06_rv13_historyDistinguishesDisabledFromEmpty | 07 | Pendiente | Pendiente | Automático + emulador |
| RV-14 | 11 | Sin interrupciones por rechazo; aviso discreto y descartable | `setSkipNotification(true)`; aviso `IMPORTANCE_LOW` y silencioso | Tel.rejectionDisallowsAndRejectsWithoutSilencing | Ninguna notificación de OffRing ni de llamada perdida por rechazos (PRUEBAS §4) | Pendiente | Pendiente | Automático + emulador |
| RV-15 | 12 | Duración y hora previstas; confirmar desde ahora; cancelar seguro | HomeScreens.PauseScreen | UI.v06_pauseAt2350For30MinutesSaysTomorrow0020AndCancelKeepsFilter | 08 | Pendiente | Pendiente | Automático + emulador |
| RV-16 | 12 | Reanudar comprobando el rol; vencer sin la interfaz abierta | MainViewModel.resume; motor (vencimiento por instante) | Engine.manualResumeEndsThePauseImmediately; UI.v06_case03_pauseShowsLocalTimeAndResumeRemovesDeadline | Reanudar → `REJECT`. Vencimiento de 15 min sin abrir la app → `REJECT` | Pendiente | Pendiente | Automático + emulador |
| RV-17 | 13 | Dos últimos dígitos, detalle solo desbloqueado, estado vacío | HistoryScreens (`RejectionDetail`, `FLAG_SECURE`) | UI.v07_listIsMaskedAndDetailNeedsUnlockAndSecureWindow; UI.case06_rv13… | 13, 14 | Pendiente | Pendiente | Automático + emulador |
| RV-18 | 13 | Al apagar, conservar o borrar; cantidad, cancelación y ámbito local | PrivacyScreen (diálogo de tres opciones, plural con cantidad) | UI.case06_historyNeedsConsentAndOffersKeepOrDelete; Hist.turningHistoryOff… | — | Pendiente | Pendiente | Automático |

## Funciones opcionales (OP), todas apagadas de fábrica (OP-05 añadida a petición del usuario)

| ID | Función | Implementación | Pruebas | Estado |
|---|---|---|---|---|
| OP-01 | Excepciones de número completo con vigencia (1 hora, 1 día, 1 semana o sin vencimiento) | OptionalScreens.ExceptionsScreen; domain/OptionalRuleTypes.kt | Engine.exceptionMatchesTheFullNumberInAnyMexicanFormat; Engine.exceptionNeverMatchesBySuffix; Engine.expiredOrDisabledExceptionsDoNotApply; VM.exceptionsAreValidatedAndNormalized | Automático |
| OP-02 | Horarios de paso y reglas por lada (dejar pasar o rechazar siempre) | OptionalScreens.RulesScreen | Engine.rejectingAreaCodeWins…; Engine.allowingAreaCodeLetsTheCallThrough; Engine.threeDigitAreaCodesMatchOnlyTheirPrefix; Engine.scheduleCrossingMidnight…; OptionalRulesCodecTest.*; VM.invalidRulesAreRejected | Automático |
| OP-03 | Segundo intento en menos de 3 minutos (huella solo en memoria) | domain/Screening.kt (`SecondAttemptMemory`) | Engine.secondAttemptAllowsOnlyWithinThreeMinutes; SecondAttemptMemoryTest.*; Coord.secondAttemptKeepsOnlyAnInMemoryFingerprint; VM.disablingSecondAttemptClearsTheTemporaryMemory | Automático |
| OP-04 | Mosaico de ajustes rápidos | platform/ProtectionTileService.kt (`unlockAndRun`) | Status.tileNeverActivatesWithoutConfirmationAndRole | Automático; mosaico real pendiente en equipos |
| OP-05 | Borrar del registro de Android los rechazos de OffRing; quedan solo en el historial de la app (añadida a petición del usuario en la versión 1.2.0; no está en la especificación) | domain/CallLogCleanup.kt (`CallLogCleaner`, `CallLogQuery`); platform/AndroidCallLogEraser.kt; Screening.kt (después de responder y de guardar); SettingsScreens.PrivacyScreen (aviso antes del permiso) | CallLogCleanupTest.* (19); Coord.callLogCleanup* (3); VM.callLogCleanup*, grantingThePermission…, openingTheAppErasesWhatWasLeftPending, aRevokedPermission… (7); UI.op05_* (3); CallLogEraserDeviceTest (proveedor real, 2) | Automático + Emulador (borrado a los 0.4 s, pendientes al abrir, permiso retirado y concedido de nuevo, contacto intacto; capturas 30–36); permiso al instalar desde el teléfono pendiente en Galaxy y Redmi |
| — | Precedencia y su explicación en pantalla | CallDecisionEngine (KDoc); tarjeta «Orden de decisión» | Engine.pauseAndDisabledTakePrecedenceOverEverything; Engine.exceptionWinsOverRejectingAreaCode; Engine.scheduleWinsOverSecondAttemptAndAreaCodeRejectWinsOverSecondAttempt; UI.optionalFeaturesStartOff | Automático |

## Validación de la experiencia (V01–V07, página 14)

| Caso | Cubre | Automatizado | Emulador | Físico |
|---|---|---|---|---|
| V01 | PR-07 a PR-11 | UI.v01_pr07…, UI.v01_notNow…, UI.v01_pr09…; Manif.* | Instalación y flujo sin internet ni cuenta; permisos auditados | Pendiente en ambos |
| V02 | RV-01 y 02 | UI.v02_lostRole…; VM.stateIsNotShownUntilTheRoleIsVerified; Smoke.* | Navegación entre destinos; rol retirado → «Falta autorización» y recuperación (26) | Pendiente en ambos |
| V03 | RV-03 a 06 | ContrastTest.*; UI.v03_theme… | Capturas claro y oscuro en activo y pausa; «Falta autorización» en claro (26) | Pendiente en ambos |
| V04 | RV-07 a 10 | UI.v04_narrowScreenAndDoubleFontKeepActionsReachable (320 dp y fuente 200 %) | Captura a 320 dp con fuente al 200 % (29); las pruebas corren con animaciones desactivadas (`animationsDisabled`) | Pendiente (TalkBack real) |
| V05 | RV-11 a 14 | UI.v05_case01_*; VM.roleResultIsRechecked… | Cancelar, conceder, llamada de prueba sin aviso ni sonido de rechazo | Pendiente en ambos |
| V06 | RV-15 y 16 | UI.v06_pauseAt2350For30MinutesSaysTomorrow0020AndCancelKeepsFilter; UI.v06_case03_* | Pausa 30 y 15, reanudar, vencimiento con la app cerrada | Pendiente en ambos |
| V07 | RV-17, 18 y PR-12 | UI.v07_listIsMasked…; UI.v07_deleteAllAsksAndCanBeCancelled | Detalle con `FLAG_SECURE`; la captura sale negra | Pendiente (recientes y bloqueo en físico) |

## Casos funcionales 01–07 (protocolo de PRUEBAS.md §6)

| Caso | Contenido | Automatizado | Emulador | Físico |
|---|---|---|---|---|
| 01 | Cancelar y conceder el rol; confirmar aparte | VM.*, UI.v05_case01_* | Sí (03–07) | Pendiente |
| 02 | Un contacto pasa; un desconocido se rechaza dos veces; agregar y quitar el contacto | Engine.*, Manif.* | Contacto pasa; desconocido rechazado dos veces | Pendiente (dos líneas reales) |
| 03 | Pausas, medianoche, reanudar y apagar | Engine.*, UI.v06_*, UI.case03_* | Pausa 30 y 15 → pasa; reanudar → rechaza; vencida con la app cerrada → rechaza | Pendiente |
| 04 | Interfaz cerrada, bloqueo, reposo, ahorro, reinicio, sin datos, cada SIM | Manif.*, Store.* | Interfaz cerrada, proceso muerto, pantalla apagada, ahorro y Doze, reinicio, sin datos | Pendiente (SIM y capa del fabricante) |
| 05 | Denegar avisos, revocar el rol, forzar la detención y recuperar | VM.*, UI.v02_* | Forzar detención (AOSP: sigue filtrando); rol retirado → «Falta autorización» y recuperación | Pendiente |
| 06 | Historial: activar, retención, borrar uno o todos, conservar o borrar al apagar, copias | Hist.*, HistoryDatabaseTest, UI.case06_*, UI.v07_* | Activar con consentimiento, lista y detalle | Pendiente (Smart Switch y Mi Mover) |
| 07 | Fallos, 100 decisiones sin red, accesibilidad | Coord.*, Store.corrupt…, EngineTimingTest | 100 decisiones en caliente y 10 en frío | Pendiente (100 por teléfono) |
