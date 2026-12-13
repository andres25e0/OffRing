# Capturas

**Origen de todas:** la app real (APK de depuración de este proyecto) en el emulador `Medium_Phone_API_37.0` (Android 17, API 37, 1080×2400 a 420 dpi), tomadas con `adb exec-out screencap -p` el 12 de diciembre de 2026 (01–25), el 13 de diciembre de 2026 (26–29, tras arrancar el emulador en frío) y el 13 de diciembre de 2026 con la versión 1.2.0 (30–36, opción «Borrar rechazos del registro») (hora del emulador en UTC). Las capturas 01–29 son de la versión 1.1.0: la pantalla Privacidad ahora tiene una tarjeta más (ver 30 y 33); el resto de pantallas no cambió. No hay maquetas, composables aislados ni estados inyectados. Los datos provienen de llamadas **simuladas** con números ficticios 555. Las vistas previas de Android Studio (`src/debug/.../Previews.kt`) **no** se usan como capturas.

Las imágenes de referencia de la especificación no se incluyen aquí.

| Archivo | Pantalla | Tema | Notas |
|---|---|---|---|
| 01_bienvenida_oscuro.png | Bienvenida | Oscuro (sistema) | Primera apertura |
| 02_autorizacion_oscuro.png | Autoriza el filtro | Oscuro | Antes de abrir el selector |
| 03_selector_android_sistema.png | Diálogo del sistema | Sistema | Selector real de Android, no de la app |
| 04_autorizacion_cancelada_oscuro.png | Autorización cancelada | Oscuro | Mensaje y «Abrir apps predeterminadas» |
| 05_autorizacion_concedida_oscuro.png | Autorización comprobada | Oscuro | Falta confirmar |
| 06_confirmar_activacion_oscuro.png | Confirmar activación | Oscuro | Diálogo |
| 07_inicio_activo_oscuro.png | Inicio: Protección activa | Oscuro | Historial apagado (sin contador) |
| 08_pausa_seleccion_oscuro.png | Pausar | Oscuro | 30 min con la hora prevista |
| 09_inicio_en_pausa_oscuro.png | Inicio: En pausa hasta… | Oscuro | |
| 10_ajustes_oscuro.png | Ajustes | Oscuro | |
| 11_privacidad_oscuro.png | Privacidad | Oscuro | Historial apagado |
| 12_consentimiento_historial_oscuro.png | Consentimiento del historial | Oscuro | Finalidad y 30 días |
| 13_historial_oscuro.png | Historial | Oscuro | Dos últimos dígitos |
| 14_detalle_protegido_captura_bloqueada.png | Detalle del rechazo | — | **Sale negra a propósito**: la ventana tiene `FLAG_SECURE` |
| 15_diagnostico_oscuro.png, 15b_diagnostico_latencia_oscuro.png | Diagnóstico | Oscuro | Sin identificadores del equipo |
| 16_aviso_estado_sin_numero_oscuro.png | Aviso de estado (recorte de la barra de notificaciones) | Oscuro | Silencioso y sin número |
| 20_ajustes_claro.png | Ajustes | Claro | |
| 21_inicio_activo_claro.png | Inicio: Protección activa | Claro | Contador real del historial |
| 22_historial_claro.png | Historial | Claro | |
| 23_privacidad_claro.png | Privacidad | Claro | Historial activado |
| 24_pausa_seleccion_claro.png | Pausar | Claro | 15 min |
| 25_inicio_en_pausa_claro.png | Inicio: En pausa hasta… | Claro | |
| 26_falta_autorizacion_claro.png | Inicio: Falta autorización (rol retirado desde el sistema) | Claro | Con «Volver a configurar» |
| 27_bienvenida_claro.png | Bienvenida | Claro | Instalación nueva |
| 28_autorizacion_claro.png | Autoriza el filtro | Claro | Antes de abrir el selector |
| 29_inicio_en_pausa_320dp_fuente200_claro.png | Inicio: En pausa hasta… | Claro | 320 dp de ancho (`wm size 840x1866` a 420 dpi) y fuente al 200 %; muestra la parte superior, el resto se alcanza con desplazamiento |
| 30_privacidad_borrado_apagado_oscuro.png | Privacidad con la opción «Borrar rechazos del registro» | Oscuro | Instalación nueva: apagada de fábrica |
| 31_aviso_borrar_registro_oscuro.png | Aviso de privacidad de la opción | Oscuro | Se muestra antes de pedir el permiso; el último párrafo se alcanza desplazando |
| 32_permiso_android_registro_oscuro.png | Diálogo de permisos | Sistema | Diálogo real de Android para `WRITE_CALL_LOG` (Android lo nombra «call logs») |
| 33_privacidad_borrado_activo_oscuro.png | Privacidad: opción activada | Oscuro | El historial se activó con ella |
| 34_historial_borrado_activo_oscuro.png | Historial con la opción activa | Oscuro | Rechazo simulado guardado (dos últimos dígitos); ya no estaba en el registro de Android |
| 35_privacidad_falta_permiso_oscuro.png | Privacidad: falta el permiso | Oscuro | Tras `pm revoke`; con «Conceder permiso» |
| 36_diagnostico_borrado_oscuro.png | Diagnóstico | Oscuro | Línea «Borrado del registro» y conteo del proceso |
