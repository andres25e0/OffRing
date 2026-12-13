# Xiaomi Redmi Note 12 Pro: guía de validación

**Estado: no validado en el equipo físico.** Durante el desarrollo no se conectó ningún Redmi. Los resultados observados de este proyecto provienen del emulador AOSP (PRUEBAS.md §4) y **no se extrapolan** a MIUI ni HyperOS. Las rutas de menú y los códigos de modelo son orientativos y están marcados con *(confirmar)*.

## 1. Identificar la variante. No confundir con el Pro+

Hay dos teléfonos distintos con el nombre «Redmi Note 12 Pro», además del **Pro+**, que es otro modelo y queda fuera del alcance:

| Variante | Indicios *(confirmar en Ajustes › Sobre el teléfono)* | Capa probable |
|---|---|---|
| Redmi Note 12 Pro **4G** | Modelo 2209116AG; nombre interno `sweet_k6a` | MIUI 13 o 14 (Android 11 a 13) |
| Redmi Note 12 Pro **5G** | Modelos 22101316G, 22101316I o 22101316C; nombre interno `ruby` | MIUI 14 o HyperOS (Android 12 a 14) |
| Redmi Note 12 Pro**+** 5G (fuera de alcance) | Modelos 22101316U…; nombre comercial con «+» | — |

```powershell
adb shell getprop ro.product.model
```
```powershell
adb shell getprop ro.product.device
```
```powershell
adb shell getprop ro.build.version.release
```
```powershell
adb shell getprop ro.miui.ui.version.name
```
```powershell
adb shell getprop ro.mi.os.version.name
```

Si `ro.mi.os.version.name` devuelve un valor (por ejemplo, OS1.0), el teléfono tiene HyperOS. Si está vacío y `ro.miui.ui.version.name` devuelve V14, tiene MIUI 14. **No registres** el número de serie de `adb devices`, ni IMEI ni número de línea. La pantalla Diagnóstico muestra fabricante, modelo, Android, marcador predeterminado y estado de batería, sin identificadores. Si detecta Xiaomi, también muestra la ayuda específica de MIUI y HyperOS.

## 2. Instalar

1. Activa Opciones de desarrollador, Depuración USB y, en MIUI, **Instalar vía USB** (puede pedir una cuenta Xiaomi; es un requisito del sistema, no de la app).
2. Instala la versión de depuración:

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

## 3. Autorización

1. En Solo Contactos, toca «Configurar filtro» y luego «Abrir selector de Android».
2. Debe aparecer el diálogo del sistema para la app de identificación de llamadas y spam. Si el marcador es Teléfono de Google, puede que su propio filtro de spam sea el titular actual, y quedará sustituido, como advierte la app.
3. Si MIUI no muestra el diálogo o lo cierra sin asignar el rol, la app lo detecta al volver: dice «Android no asignó el filtro…» y ofrece «Abrir apps predeterminadas». Ruta *(confirmar)*: Ajustes › Aplicaciones › Administrar aplicaciones › ⋮ › Aplicaciones predeterminadas.
4. Para comprobarlo desde la PC:

```powershell
adb shell cmd role get-role-holders android.app.role.CALL_SCREENING
```

## 4. Batería, inicio automático y continuidad en MIUI y HyperOS

MIUI y HyperOS son conocidos por impedir que las apps arranquen en segundo plano. La app **no pide** excepciones ni las evade. Cada prueba debe hacerse primero con los ajustes de fábrica:

| Prueba | Ruta *(confirmar)* | Esperado |
|---|---|---|
| Ajustes de fábrica, interfaz cerrada | — | Rechaza. Si no rechaza, anótalo: puede ser el bloqueo de inicio automático |
| Inicio automático desactivado (valor de fábrica) | Seguridad › Permisos › Inicio automático | Anotar el resultado. Telecom vincula el servicio y no es un inicio automático propio, pero hay que comprobarlo en el equipo |
| Ahorro de batería «Restringir» | Ajustes › Aplicaciones › OffRing › Ahorro de batería | Anotar el resultado |
| Ahorro de batería «Sin restricciones» | Misma ruta | Rechaza. Si solo así funciona, documentarlo como requisito del fabricante (la app lo explica en Ayuda sin exigirlo) |
| Retirar de recientes y limpiar memoria | Recientes › limpiar | Rechaza en la siguiente llamada |
| Forzar detención | Ajustes › Aplicaciones › OffRing › Forzar detención | Anotar el resultado. En AOSP siguió filtrando; MIUI puede impedirlo hasta abrir la app |
| Reinicio con PIN, antes del primer desbloqueo | — | **Las llamadas pasan** (DECISIONES D-43) |
| Reinicio y desbloqueo sin abrir la app | — | Rechaza (comprobar especialmente con el inicio automático desactivado) |

## 5. Protocolo

Ejecuta los casos 01–07 y V01–V07 de PRUEBAS.md §6 con los temas claro y oscuro y la variante identificada. Las llamadas deben hacerse **desde una segunda línea autorizada por ti**, sin números de terceros. En la evidencia, enmascara los números.

```powershell
adb logcat -s OffRingDecision:D
```

En el protocolo de 100 decisiones, separa frío y caliente. La meta es que 95 de 100 tarden 1 s o menos y que todas tarden menos de 5 s.

## 6. Qué anotar en la matriz

En `docs/MATRIZ_DISPOSITIVOS.csv`: variante (4G o 5G) y modelo, Android, versión de MIUI o HyperOS, marcador predeterminado, escenario, resultado, evidencia, estado y observaciones. Repite la tabla de la sección 4 si cambias de capa (por ejemplo, de MIUI 14 a HyperOS).

## 7. Riesgos conocidos

- La gestión de energía de MIUI y HyperOS es el principal riesgo para CT-01 y CT-05.
- En algunas regiones, el marcador de Xiaomi tiene su propio bloqueo de llamadas; no debe estar activo durante las pruebas, para no confundir resultados.
- Con doble SIM, prueba cada ranura (caso 04).

## 8. Borrar rechazos del registro (OP-05, versión 1.2.0)

Opción apagada de fábrica (PRUEBAS.md §6, caso 08). Se probó en el emulador con el registro de AOSP; en MIUI y HyperOS hay que comprobar el instalador, el sistema de permisos de Xiaomi y si el marcador guarda otra copia.

1. **Instalado con `adb`** (sección 2): Ajustes › Privacidad › Borrar rechazos del registro › Activar › en el diálogo de Android, Permitir. Llama desde la segunda línea, sin guardarla. En el registro del marcador, el rechazo debe desaparecer en unos segundos y aparecer en el Historial de OffRing. Diagnóstico › «Entradas borradas…» debe aumentar.
2. **Instalado desde el teléfono**, como lo harán otras personas: desinstala, copia el APK y ábrelo con el Administrador de archivos (MIUI puede hacer un análisis de seguridad antes de instalar). Activa la opción y anota si aparece el diálogo de permisos. Si no aparece o se rechaza solo, revisa Ajustes › Aplicaciones › Administrar aplicaciones › OffRing › Permisos de la app › Registro de llamadas *(confirmar la ruta; en MIUI también puede estar en Seguridad › Permisos)* y, en Android 13 o superior, ⋮ › Permitir ajustes restringidos. Si no hay forma de concederlo, la opción no se activa y el filtro sigue funcionando.
3. Para comprobarlo desde la PC sin mostrar números (lista solo los rechazos de filtros como OffRing que siguen en el registro):

```powershell
adb shell content query --uri content://call_log/calls --projection _id:date:type:call_screening_app_name --where block_reason=1
```

4. Quita el permiso y repite la llamada: el rechazo debe quedarse en el registro y Privacidad debe decir «Falta el permiso de Android». Concédelo de nuevo con «Conceder permiso»: la entrada pendiente debe borrarse.
5. Llama desde un contacto guardado: su llamada debe seguir en el registro.

**Riesgos propios de Xiaomi:** la app Seguridad (Antispam) y el marcador de Xiaomi pueden guardar su propia lista de llamadas bloqueadas, que queda fuera del alcance de la app; anótalo si los rechazos aparecen ahí. Si el rechazo sigue en el registro después de 10 s con el permiso concedido y Diagnóstico muestra 0 entradas borradas, el registro del sistema no guarda el componente del filtro o el motivo del bloqueo: la app no borra por número, así que en ese equipo la opción no tendrá efecto.
