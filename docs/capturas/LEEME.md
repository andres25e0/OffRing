# Capturas

**Origen de todas:** la app real (APK de depuración de este proyecto) en el emulador `Medium_Phone_API_37.0` (Android 17, API 37, 1080×2400 a 420 dpi), tomadas con `adb exec-out screencap -p` (hora del emulador en UTC): el 12 de diciembre de 2026, las 01–25; el 13 de diciembre, las 26–29 (tras arrancar el emulador en frío) y las 30–36 (versión 1.2.0, opción «Borrar rechazos del registro»); y el 14 de diciembre, las 37–42 (versión 1.3.0, estadísticas y aviso fijo). Las capturas 01–29 son de la versión 1.1.0: la pantalla Privacidad ahora tiene una tarjeta más (ver 30 y 33), Historial empieza con la tarjeta «Estadísticas» (ver 37) y el texto de «Aviso de estado» en Ajustes cambió (ver 42); el resto de pantallas no cambió. No hay maquetas, composables aislados ni estados inyectados. Los datos provienen de llamadas **simuladas** con números ficticios 555. Las vistas previas de Android Studio (`src/debug/.../Previews.kt`) **no** se usan como capturas.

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
| 37_historial_resumen_estadisticas_oscuro.png | Historial con la tarjeta «Estadísticas» | Oscuro | Versión 1.3.0. El registro del 13 de diciembre se hizo con la 1.2.0 y entró en los totales al actualizar (migración de la base) |
| 38_estadisticas_totales_oscuro.png | Estadísticas: totales y últimos 30 días | Oscuro | Total, hoy, semana (desde el domingo), mes y año; solo la barra más alta lleva cifra |
| 39_estadisticas_dia_y_hora_inspector_oscuro.png | Estadísticas: por día de la semana y por hora | Oscuro | Barra del lunes tocada: la línea del inspector da su cifra y las demás barras se atenúan |
| 40_estadisticas_numeros_que_insisten_oscuro.png | Estadísticas: números que más insisten | Oscuro | Solo los dos últimos dígitos; el número completo se abre en una ventana protegida (`FLAG_SECURE`) con el teléfono desbloqueado |
| 41_estadisticas_numeros_que_insisten_claro.png | Estadísticas: números que más insisten | Claro | Las barras usan el color de acción del tema claro |
| 42_ajustes_aviso_fijo_oscuro.png | Ajustes: aviso de estado activado | Oscuro | Texto nuevo: el aviso queda fijo y vuelve tras reiniciar; se quita apagándolo aquí |
