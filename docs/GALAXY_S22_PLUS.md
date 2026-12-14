# Samsung Galaxy S22+: guía de validación

**Estado: no validado en el equipo físico.** Durante el desarrollo no se conectó ningún Galaxy S22+. Los resultados observados de este proyecto provienen del emulador AOSP (PRUEBAS.md §4) y **no se extrapolan** a One UI. Las rutas de menú son orientativas y deben confirmarse en el teléfono; están marcadas con *(confirmar)*.

## 1. Identificar el equipo (sin datos personales)

Referencia: **SM-S906U** (Estados Unidos, operador), Android 13 y One UI 5.x. El teléfono real puede tener otra versión: anota la que tenga.

```powershell
adb shell getprop ro.product.model
```
```powershell
adb shell getprop ro.build.version.release
```
```powershell
adb shell getprop ro.build.version.sdk
```
```powershell
adb shell getprop ro.build.version.oneui
```

`ro.build.version.oneui` devuelve un número (por ejemplo, 50100 es One UI 5.1). Si el modelo empieza con SM-S906 pero no termina en U (B, E, N, 0, U1), anótalo: las variantes difieren en el marcador y en los servicios del operador. **No registres** el número de serie que muestra `adb devices`, ni IMEI ni número de línea. La pantalla Diagnóstico de la app muestra fabricante, modelo, Android, marcador predeterminado, ahorro de batería y grupo de espera, sin identificadores.

## 2. Instalar

1. En el teléfono, activa Opciones de desarrollador y Depuración USB.
2. Instala la versión de depuración (la que tiene el registro de latencia, sin números):

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

## 3. Autorización

1. Abre Solo Contactos, toca «Configurar filtro» y luego «Abrir selector de Android».
2. One UI muestra su propio diálogo para elegir la app de identificación de llamadas y spam. Elige OffRing. Si Smart Call (Hiya, integrado en Teléfono de Samsung) era el predeterminado, queda sustituido, como advierte la app.
3. De vuelta en la app, debe decir «Autorización comprobada. Falta confirmar la activación». Hasta que pulses «Activar filtro» y confirmes, **las llamadas pasan** (caso 01).
4. Ruta alternativa *(confirmar)*: Ajustes › Aplicaciones › Elegir aplicaciones predeterminadas › Identificador de llamadas y app de spam.
5. Para comprobarlo desde la PC:

```powershell
adb shell cmd role get-role-holders android.app.role.CALL_SCREENING
```

## 4. Batería y continuidad en One UI

La app **no pide** excepciones de batería ni las necesita, porque Telecom la vincula en cada llamada. Hay que comprobarlo con los ajustes de fábrica y después con las restricciones más agresivas:

| Prueba | Ruta *(confirmar)* | Esperado |
|---|---|---|
| Ajustes de fábrica | — | Rechaza con la interfaz cerrada |
| Ahorro de energía | Ajustes › Batería › Ahorro de energía | Rechaza |
| App en suspensión profunda | Ajustes › Batería › Límites de uso en segundo plano › Aplicaciones en suspensión profunda › añadir OffRing | Anotar el resultado. Si One UI impide vincularla, documentarlo como límite del fabricante; la app no lo evade |
| Forzar detención | Ajustes › Aplicaciones › OffRing › Forzar detención | Anotar el resultado. En AOSP siguió filtrando; One UI puede comportarse distinto |
| Reinicio con PIN, antes del primer desbloqueo | — | **Las llamadas pasan** (la app no es directBootAware; ver DECISIONES D-43). Tras desbloquear, rechaza |
| Reinicio y desbloqueo sin abrir la app | — | Rechaza |

## 5. Protocolo

Ejecuta los casos 01–07 y V01–V07 de PRUEBAS.md §6 con los temas claro y oscuro. Las llamadas de prueba deben hacerse **desde una segunda línea autorizada por ti**. No uses números de terceros y, en la evidencia, enmascara los números (solo los dos últimos dígitos).

Para registrar la latencia de cada decisión sin números:

```powershell
adb logcat -s OffRingDecision:D
```

Cada línea tiene este formato: `decision=REJECT reason=UNSAVED_NUMBER latency_us=… cold=… process_age_ms=…`. Para el protocolo de 100 decisiones, anota frío y caliente por separado. La meta es que 95 de 100 tarden 1 s o menos y que todas tarden menos de 5 s. En la versión de depuración, Diagnóstico › Tiempo de decisión muestra la serie del proceso actual (cuántas en 1 s o menos, p95 y máximo); se pierde si el proceso muere.

## 6. Qué anotar en la matriz

Por cada caso, en `docs/MATRIZ_DISPOSITIVOS.csv`: modelo y variante, Android, versión de One UI, marcador predeterminado, escenario, resultado observado, evidencia (captura o línea de Logcat), estado (Aprobado, Fallido o Bloqueado) y observaciones.

## 7. Riesgos conocidos

- Algunas versiones de Teléfono de Samsung muestran su propio aviso de «llamada bloqueada» o registran el rechazo en su lista de bloqueadas. Si ocurre, es comportamiento del marcador.
- Si el operador desvía las llamadas rechazadas al buzón, ese comportamiento depende del operador.
- Las llamadas VoLTE y Wi-Fi Calling pasan por Telecom igual que las demás, pero conviene probar ambas si la línea las admite.

## 8. Borrar rechazos del registro (OP-05, versión 1.2.0)

Opción apagada de fábrica (PRUEBAS.md §6, caso 08). Se probó en el emulador con el registro de AOSP; en One UI hay que comprobar dos cosas: que el instalador del teléfono permita el permiso y que el registro de Samsung guarde los datos del filtro que la app usa para elegir qué borrar.

1. **Instalado con `adb`** (sección 2): Ajustes › Privacidad › Borrar rechazos del registro › Activar › en el diálogo de Android, Permitir. Llama desde la segunda línea, sin guardarla. En Teléfono › Recientes, el rechazo debe desaparecer en unos segundos y aparecer en el Historial de OffRing. Diagnóstico › «Entradas borradas…» debe aumentar.
2. **Instalado desde el teléfono**, como lo harán otras personas: desinstala, copia el APK al teléfono, ábrelo con Mis archivos e instala. Activa la opción y anota si aparece el diálogo de permisos. Si Android no lo muestra o indica que es un ajuste restringido, prueba Ajustes › Aplicaciones › OffRing › ⋮ › Permitir ajustes restringidos y luego Permisos › Registro de llamadas › Permitir *(confirmar la ruta en tu versión de One UI)*. Si no hay forma de concederlo, la opción no se activa y el filtro sigue funcionando.
3. Para comprobarlo desde la PC sin mostrar números (lista solo los rechazos de filtros como OffRing que siguen en el registro):

```powershell
adb shell content query --uri content://call_log/calls --projection _id:date:type:call_screening_app_name --where block_reason=1
```

4. Quita el permiso (Ajustes › Aplicaciones › OffRing › Permisos) y repite la llamada: el rechazo debe quedarse en Recientes y Privacidad debe decir «Falta el permiso de Android». Concédelo de nuevo con «Conceder permiso»: la entrada pendiente debe borrarse.
5. Llama desde un contacto guardado: su llamada debe seguir en Recientes.

**Riesgo propio de One UI:** si el rechazo sigue en Recientes después de 10 s con el permiso concedido y Diagnóstico muestra 0 entradas borradas, el registro de Samsung no guarda el componente del filtro o el motivo del bloqueo. La app no borra por número (para no tocar llamadas ajenas), así que en ese equipo la opción no tendrá efecto: anótalo en la matriz. Si Teléfono de Samsung guarda además su propia lista de bloqueadas, esa lista queda fuera del alcance de la app.

## 9. Versión 1.3.0: APK release, aviso fijo, estadísticas y ajustes del teléfono

Corresponde al caso 09 de PRUEBAS.md §6.

1. **APK release** (optimizado y sin registro de latencia). Se instala encima de la versión de depuración y conserva el rol y los datos, porque tiene la misma firma (DECISIONES D-07). Para medir la latencia (sección 5), vuelve a instalar la de depuración.

```powershell
adb install -r app\build\outputs\apk\release\app-release.apk
```

2. **Ajustes para tu teléfono:** con la protección activa, Inicio muestra «Ajustes recomendados para tu Samsung». Sigue los pasos: batería de OffRing «Sin restricciones» u «Optimizada» (el botón abre la ficha de la app) y OffRing en «Aplicaciones que nunca se suspenden». Anota si tu versión de One UI usa otros nombres. «Ya los revisé» oculta la tarjeta. Si después eliges «Restringida», Inicio debe mostrar la advertencia «Tu teléfono limita a OffRing»; aun así, anota si se siguen rechazando las llamadas.
3. **Aviso fijo:** Ajustes › Aviso de estado. En Android 13 o anterior no se puede deslizar. En Android 14 o superior sí, pero debe volver al momento; «Borrar todo» no debe quitarlo. Reinicia sin abrir la app: el aviso debe volver después de desbloquear (anota cuánto tarda). Apágalo en Ajustes: debe desaparecer y no volver tras otro reinicio.
4. **Estadísticas:** tras varios rechazos, abre Historial › Estadísticas y comprueba que las cifras coinciden con las llamadas hechas. Abre un número de «Números que más insisten» con el teléfono bloqueado (debe pedir desbloquearlo) y desbloqueado (número completo; una captura de pantalla debe salir negra).
