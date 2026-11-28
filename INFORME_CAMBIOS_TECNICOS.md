# Informe técnico de cambios

**Proyecto:** POS UNIVIDA (`prueba-kotlin`)
**Fecha:** 28/11/2026
**Rama:** `master`
**Alcance:** impresión SOAT/SOATC a 56 mm, logo, impresora portátil Bluetooth, detección de POS integrado, corrección de GPS y actualizador automático.

---

## 1. Resumen ejecutivo

Durante esta intervención se realizaron los siguientes bloques de trabajo:

1. **Nuevo formato de impresión de 56 mm** para SOAT y SOATC, con tres y dos secciones respectivamente, códigos QR y líneas de corte.
2. **Eliminación de la colilla** y de su confirmación de impresión.
3. **Actualización del logotipo** en impresiones y pantallas de la app.
4. **Soporte para impresora portátil Bluetooth** (HPRT/iDPRT E3 Plus) vía ESC/POS, con configuración, búsqueda, emparejamiento y prueba de impresión.
5. **Detección de POS con impresora integrada** para decidir si la opción “Impresora del POS” está disponible.
6. **Corrección del falso aviso “Habilitar GPS”** al ingresar.
7. **Reactivación y corrección del actualizador automático**, incluido el diagnóstico del servidor de actualizaciones.

**Estado del repositorio:**

| Commit | Descripción |
|---|---|
| `fcf0fdd` | Ajustes de impresión y logotipo (incluye cambios del equipo) |
| `563f864` | Plantilla de impresión 56 mm y recursos de logo |
| `a9a477e` | Impresora portátil Bluetooth ESC/POS (HPRT E3 Plus) |

Quedaron **sin commitear** los cambios de GPS, actualizador y detección de POS integrado (detalle en la sección 9).

---

## 2. Impresión SOAT/SOATC a 56 mm

### 2.1 Clase nueva: `PlantillaImpresionSoat56`

Archivo: `app/src/main/java/com/emizor/univida/imprime/PlantillaImpresionSoat56.java`

La plantilla compone cada documento como una secuencia de imágenes (`Bitmap`) de **384 puntos de ancho**, equivalente al área imprimible (48 mm) de un rollo de **56 mm a 203 dpi**. Al imprimir imágenes idénticas se garantiza el mismo resultado en terminales POS y teléfonos Android.

Parámetros principales:

| Parámetro | Valor |
|---|---|
| Ancho de composición | 384 puntos |
| Margen lateral | 3 puntos |
| Cuerpo de texto | 18 px |
| Leyendas | 18 px |
| Dirección de sucursal | 16 px |
| Títulos | 22 px |
| Vigencia “Del/Hasta” | 18 px |
| Línea de corte | 18 px |
| Tamaño de QR | 220 px |
| Ancho del logo | 200 px |
| Alto de bloque de impresión | 360 px |

### 2.2 Estructura por documento

**SOAT — 3 secciones con línea `>>>----- CORTE AQUÍ -----<<<`:**

1. **NOTA FISCAL**
   - Logo UNIVIDA, dirección de la sucursal.
   - Título centrado **NOTA FISCAL** (cumple recomendación SIN).
   - Nro. Factura, Fecha, Nombre/Razón Social, NIT/CI/CEX.
   - **CUF inmediatamente debajo de NIT/CI/CEX.**
   - Descripción `SOAT <gestión>` y `Total Bs`.
   - QR de facturación y leyenda “Escanea el QR para descargar la factura.”

2. **COMPROBANTE SOAT `<gestión>`**
   - Fecha de emisión, N° de Comprobante, N° de Roseta.
   - Vigencia de la cobertura (Del/Hasta en una sola línea).
   - QR y leyenda “Escanea el QR para descargar tu Comprobante SOAT”.

3. **ROSETA DIGITAL SOAT `<gestión>`**
   - QR y leyenda de descarga.
   - Título **ACLARACIÓN** y texto:
     “No es necesario que la Roseta Digital sea impresa ni adherida al motorizado.”

**SOATC — 2 secciones:**

1. **NOTA FISCAL** (mismo bloque fiscal, con descripción `SOATC <año>`).
2. **COMPROBANTE SOATC `<año>`**
   - Nro. Certificado, Nombre del Asegurado, CI.
   - Fecha de emisión y vigencia SOATC.
   - QR y leyenda del certificado de cobertura digital y carnet de asegurado.

### 2.3 Origen del CUF

El modelo de datos no tenía un campo CUF. Se definió:

```
CUF = codigoControl  (si viene vacío, numeroAutorizacion)
```

Aplica tanto a la factura de SOAT (`FacturaMaestro`) como a la de SOATC (`EmiPolizaObtenerResponse.FacturaMaestro`).

### 2.4 Cortes seguros de imagen

Para evitar el problema de líneas partidas al enviar la imagen por bloques, cada bloque termina en una **posición segura** (espacio entre líneas, nunca dentro de un texto o QR). El render se divide en bloques de hasta 360 px, ajustando el límite al corte seguro más cercano (entre 100 y 400 px). Esto corrigió el corte de la línea `>>>----- CORTE AQUÍ -----<<<`.

### 2.5 Eliminación de la colilla

- Se eliminó el diálogo “Imprimir Colilla?” en `EfectivizarVentaActivity` y `ListaVentasFragment`.
- Se dejó de imprimir la colilla; los tres documentos nuevos la reemplazan.
- `ImpresionManagerSoatc` dejó de imprimir dos veces el mismo documento (pasó de 2 pasadas a 1).

### 2.6 Backends de impresión

- **PAX** (`ImprimirFactura`): los métodos SOAT/SOATC cargan la nueva plantilla.
- **Sunmi** (`ImprimirFacturaSunmi`): mismos métodos, misma plantilla.
- Antes, la impresión SOATC en PAX no estaba implementada (método vacío); ahora imprime.

---

## 3. Logotipo y pantallas de inicio/login

### 3.1 Logo de impresión

- Nuevo recurso `res/raw/logoimpresion.png` (400 × 157 px, color, fondo transparente) con el logotipo:
  **UNIVIDA S.A. — Seguros y Reaseguros Personales**, sin el ícono de colores.
- `PlantillaImpresionSoat56` lo dibuja a 200 px de ancho.
- Se reemplazó también `res/raw/logop.bmp` (384 px) para que las plantillas antiguas que aún lo referencian impriman el logo nuevo.

### 3.2 Logo de inicio y login

- Nuevo `res/drawable-nodpi/logo_app_univida.png` (600 px), extraído del ícono de la app (`ic_launcher_univida2_foreground`), recortado y con fondo transparente.
- `activity_inicio.xml`: `ivLogo` usa ese drawable a 190 dp, centrado.
- `activity_login.xml`: mismo drawable a 140 dp, centrado.

### 3.3 Versión en el login

- Se agregó `tvVersionApp` al layout de login, con el mismo estilo de la pantalla de inicio.
- `LoginActivity` escribe “Versión X.Y.Z” leyendo `versionName` del paquete.
- Ajuste del formulario para que termine por encima de la versión.

### 3.4 Recursos de logo actualizados

- `drawable-*/unividalogo.png` (ldpi a xxxhdpi)
- `drawable/logounivida.png`
- `raw/logop.bmp`

---

## 4. Impresora portátil Bluetooth (HPRT E3 Plus)

### 4.1 Equipo verificado

Autotest de la impresora:

| Dato | Valor |
|---|---|
| Modelo | HPRT E3PLUS |
| Firmware | V1.1.37.05 **ESC** (ESC/POS) |
| Paper type | Receipt (papel continuo) |
| Resolución | 203 dpi |
| Ancho de cabezal | 72 mm (576 puntos) |
| Bluetooth | Clásico `BR_r0716` + BLE |
| Nombre | `E3PLUS-75E0` |
| PIN | `0000` |
| MAC | `60:6E:41:6A:75:E0` |
| Otros | `Auto Pos: on`, `Top Margin: 0 mm` |

Conclusión: se implementó **ESC/POS sobre Bluetooth SPP**, sin SDK del fabricante. La plantilla de 384 puntos se reutiliza; el papel de 56 mm se alinea con un offset configurable.

### 4.2 Arquitectura

| Archivo | Función |
|---|---|
| `imprime/ConfiguracionImpresora.java` | Preferencias: tipo (`pos`/`bluetooth`), MAC, nombre, offset |
| `imprime/EscPosBluetooth.java` | Conexión SPP y envío ESC/POS (raster) |
| `imprime/ImprimirFacturaBluetooth.java` | Backend que envía los `Bitmap` de la plantilla |
| `imprime/ImpresoraIntegrada.java` | Detecta si el equipo tiene impresora integrada |
| `imprime/ImprimirFacturaSinConfigurar.java` | Backend de error cuando no hay impresora configurada |
| `activities/ConfiguracionImpresoraActivity.java` | Pantalla de configuración, búsqueda y prueba |
| `res/layout/activity_configuracion_impresora.xml` | Layout de esa pantalla |

### 4.3 Configuración persistente

Claves en `SharedPreferences` por defecto:

| Clave | Tipo | Descripción |
|---|---|---|
| `impresora_tipo` | String | `pos` o `bluetooth` (por defecto `pos`) |
| `impresora_bt_mac` | String | MAC de la impresora |
| `impresora_bt_nombre` | String | Nombre visible |
| `impresora_bt_offset` | int | Desplazamiento horizontal 0–192 puntos |

### 4.4 Pantalla de configuración

- Radio “Impresora del POS (predeterminada)” / “Impresora portátil Bluetooth (ESC/POS)”.
- Indicador **“Impresora activa”**.
- **Solo al seleccionar Bluetooth** se muestra el bloque de configuración: lista de impresoras, búsqueda, casilla de “otros dispositivos”, offset y prueba. Con POS seleccionado el bloque queda oculto para no confundir.
- Lista de **impresoras emparejadas** filtrada.
- Botón **“Buscar y emparejar impresora”**.
- Casilla **“Mostrar otros dispositivos Bluetooth”**.
- Campo de **ajuste de posición** con ayuda en lenguaje simple (“aumenta de 8 en 8 si el texto sale corrido…”) y botón **“Imprimir página de prueba”**.
- **Guardar** (siempre visible).

Comportamientos:

- Al probar la impresión, la selección Bluetooth **se guarda automáticamente**, evitando que la prueba use la portátil pero las ventas sigan saliendo por el POS.
- Si el equipo no tiene impresora integrada, la opción POS se deshabilita y se fuerza Bluetooth.
- Si el Bluetooth está apagado al buscar impresoras, la app intenta activarlo; en Android 13+ muestra el diálogo del sistema y, al aceptar, continúa la búsqueda automáticamente.

### 4.5 Búsqueda y emparejamiento

- Descubrimiento con `BluetoothAdapter.startDiscovery()`.
- Filtro de dispositivos:
  - clase Bluetooth **Imaging** (impresoras/escáneres), o
  - nombre con indicios: `print`, `impres`, `pos`, `hprt`, `idprt`, `e3plus`, `thermal`, `receipt`, `zebra`, `epson`, `star`, `bt-`, `sp-`, `mtp`, `rpp`.
- Los audífonos y otros dispositivos quedan ocultos; la casilla “Mostrar todos” permite verlos.
- Emparejamiento con `createBond()`; Android muestra el diálogo de PIN (`0000`).
- Al completarse el emparejamiento, se selecciona automáticamente.

### 4.6 Transporte ESC/POS

- UUID SPP: `00001101-0000-1000-8000-00805F9B34FB`.
- Conexión por trabajo; intento seguro y fallback a socket inseguro.
- Comandos usados:
  - `ESC @` (init)
  - `ESC a 0` (alineación izquierda)
  - `GS v 0` (raster 1 bit)
  - `ESC d n` (avance)
- Raster:
  - umbral de negro: luminancia < 160;
  - bandas de **64 filas**;
  - cabecera + datos enviados en **una sola escritura atómica**;
  - **200 ms de pausa entre bandas** (~15 KB/s), por debajo de lo que consume el cabezal y con margen para zonas densas (logo/QR);
  - sin avance ni pausa adicional entre bloques de imagen (un avance insertaría líneas en blanco en los cortes internos de una sección);
  - 1 s antes de cerrar el socket.
- Despertar: 400 ms de espera, `ESC @`, 700 ms, `ESC @`, 300 ms.
- Offset horizontal aplicado al bit correspondiente de cada fila (0–192 puntos).

### 4.7 Flujo de generación actual aplicado al lenguaje de la impresora

La app **no genera un documento distinto** para la impresora externa: reutiliza exactamente la misma generación que usa el POS y solo cambia la forma de enviarla.

```
Venta (SOAT/SOATC)
      │
      ▼
ImprimirFactura.obtenerImpresora(context)
      │  configuración = bluetooth
      ▼
ImprimirFacturaBluetooth
      │
      ├─ prepararImpresionFactura(...) ──► PlantillaImpresionSoat56
      │                                      │
      │                                      ▼
      │                              pImp: Vector<Object> con Bitmaps
      │                              (las mismas secciones de 384 px
      │                               que usa la impresora del POS)
      │
      └─ imprimirFactura2()
             │
             ▼
      EscPosBluetooth.imprimirBitmap(bitmap)
             │
             ▼
      Traducción a comandos ESC/POS (raster 1 bit)
             │
             ▼
      Bluetooth SPP ──► HPRT E3 Plus
```

En otras palabras: el lenguaje propio de la impresora (**ESC/POS**) se usa únicamente como **transporte de la imagen**; no se reescribe la nota fiscal con las fuentes ni los códigos de página nativos de la impresora.

#### 4.7.1 Traducción de la imagen a ESC/POS

`EscPosBluetooth.imprimirBitmap()` recorre el `Bitmap` y genera el comando raster estándar:

```
1D 76 30 00   xL xH   yL yH   <datos>
└─ GS v 0 ─┘  └─ bytes por fila ─┘  └─ filas ─┘
```

- `xL/xH`: ancho en bytes por fila. Con 384 px y offset 0 son **48 bytes** (`384 / 8`).
- `yL/yH`: cantidad de filas de la banda (se usan **64**).
- `datos`: 1 bit por punto, bit más significativo primero, `1 = negro`.
- Conversión de color:
  - se descartan píxeles con alfa < 64;
  - se calcula luminancia `(R·30 + G·59 + B·11)/100`;
  - luminancia < **160** → punto negro.
- El **offset** configurado (0–192) desplaza el bit de cada fila, para alinear la tirilla de 48 mm dentro del cabezal de 72 mm.
- El comando completo (cabecera + datos) se envía en **una sola escritura**; luego se esperan **200 ms** antes de la siguiente banda.
- Secuencia completa del trabajo:
  1. `ESC @` + espera (despertar)
  2. `ESC @` (init)
  3. `ESC a 0` (izquierda)
  4. N × `GS v 0` (bandas de 64 filas)
  5. `ESC d n` (avance para rasgado)
  6. espera de 1 s y cierre del socket.

#### 4.7.2 Consecuencias de este enfoque

**Ventajas:**

- El documento impreso es **idéntico al del POS** (misma plantilla visada, mismas proporciones, mismos QRs).
- No depende de las fuentes, acentos ni páginas de código de la impresora (la E3 Plus reporta PC437; no se usa).
- El QR y el logo se imprimen tal como se diseñaron; no se delega al comando nativo de QR.

**Costos:**

- Se envían más datos (la página es una imagen), por eso el envío se regula a ~15 KB/s y un documento tarda varios segundos.
- No se aprovechan las fuentes nativas de la impresora (impresión de texto más rápida).
- Solo funciona con documentos que ya se generan como `Bitmap` (SOAT/SOATC). Para RCV/RCC, que usan texto, el backend lanza un error en lugar de imprimir caracteres corruptos.

El buffer `pImp` es el mismo que usaría el POS; `ImprimirFacturaBluetooth` solo toma los objetos `Bitmap` y descarta/ignora los demás, y `EscPosBluetooth` se encarga de la traducción al lenguaje del equipo.

### 4.8 Selección de impresora

`ImprimirFactura.obtenerImpresora(Context)`:

1. Si la configuración es Bluetooth y hay MAC → `ImprimirFacturaBluetooth`.
2. Si el equipo tiene impresora integrada → Sunmi (AIDL) o PAX.
3. Si no hay impresora integrada ni Bluetooth configurado → `ImprimirFacturaSinConfigurar`, que falla con:
   “No hay impresora configurada. Vaya a Configuración > Impresora y seleccione una impresora Bluetooth.”

La configuración se **relee antes de preparar cada documento** en los flujos SOAT/SOATC:

- `EfectivizarVentaActivity`
- `ListaVentasFragment`
- `SoatcResumenFragment`
- `ItemSoatcVentaListarAdapter`
- `ImpresionManagerSoatc`

Así, un cambio de impresora se aplica aunque la pantalla ya estuviera abierta.

### 4.9 Permisos

En `AndroidManifest.xml`:

- `BLUETOOTH`
- `BLUETOOTH_ADMIN`
- `BLUETOOTH_CONNECT`
- `BLUETOOTH_SCAN`
- `ACCESS_FINE_LOCATION` (para descubrimiento en versiones antiguas)

La pantalla solicita permisos de ubicación (Android 6–11) y Bluetooth (Android 12+) antes de buscar.

### 4.10 Limitaciones conocidas

- En la portátil solo se imprimen documentos basados en imagen (SOAT/SOATC). RCV/RCC y otros formatos de texto lanzan un error claro.
- No se consulta estado por `DLE EOT` (papel/tapa/batería); se detectan errores de E/S.
- Conexión por trabajo (1–2 s adicionales).
- Sin cuchilla: la línea de corte es guía de rasgado; el avance final es de 3 líneas.
- No se envía avance de papel entre los bloques internos de un documento: la plantilla ya contiene los espacios y un avance adicional generaría líneas en blanco en los cortes de bloque.
- El offset debe calibrarse según cómo quede el papel de 56 mm en la guía.

---

## 5. Detección de POS integrado

Archivo: `imprime/ImpresoraIntegrada.java`

Se considera que el equipo tiene impresora integrada si:

1. `AidlUtil.getInstance().isConnect()` es verdadero, o
2. el fabricante/marca/modelo contiene `sunmi` o `pax`, o
3. el SDK Neptune (PAX) devuelve un DAL válido.

Consecuencias:

| Equipo | Opción POS | Por defecto | Al imprimir sin configurar |
|---|---|---|---|
| POS Sunmi/PAX | Habilitada | POS | Usa la impresora integrada |
| Celular / sin impresora | Deshabilitada | Bluetooth | Aviso para configurar |

Además, al entrar a la pantalla principal (`PrincipalActivity`), si no hay impresora integrada ni Bluetooth configurado, se muestra el diálogo **“Configurar impresora”** con las opciones **Configurar** y **Ahora no**.

---

## 6. Corrección del falso aviso “Habilitar GPS”

### 6.1 Causa

`RootActivity` inicializaba `locationManager` **solo si los permisos ya estaban concedidos al crear la actividad**. Si el permiso se concedía después o el proveedor no reportaba el estado en ese momento, `locationManager` quedaba nulo y `isLocationEnabled()` devolvía `false`, mostrando “Habilitar GPS” aunque estuviera activo. Salir y volver a entrar recreaba la actividad y solucionaba el síntoma.

### 6.2 Cambios

- El `LocationManager` se obtiene **siempre** en `onCreate` (no requiere permiso).
- `isLocationEnabled()` consulta el servicio **en cada verificación** (sin caché) y registra en log el estado de GPS y red.
- Tras conceder permisos se reinicializa el manager antes de arrancar actualizaciones.
- Se hace una segunda lectura antes de mostrar el aviso.
- El diálogo ahora:
  - es cancelable;
  - tiene botón **“Reintentar”**;
  - se cierra solo en `onResume` si la ubicación ya está activa.

---

## 7. Actualizador automático

### 7.1 Problemas encontrados

1. La llamada estaba comentada en `LoginActivity`:
   ```java
   // comenzarActualizar();
   ```
2. El archivo remoto de versión anuncia **versionCode 5**, igual al de la app instalada (5): no detecta actualización.
3. El `downloadURL` apunta a `https://app-calidad.univida.bo:7001/...`, **dominio que no resuelve en DNS**.
4. El APK no existe en `ws8.../updates/unividapaxa920/` (HTTP 404).
5. El instalador tenía fallos en Android 8+: permiso de “apps desconocidas”, descarga en almacenamiento externo y `startActivity` desde segundo plano.

### 7.2 Cambios en código

`Autoupdater.java`:

- `dataLoaded` y `lastError` para distinguir “sin actualización” de “error de verificación”.
- `isNewVersionAvailable()` solo verdadero si los datos se cargaron correctamente.
- Comparación de URL de descarga corregida (`TextUtils.isEmpty`).
- Descarga del APK en `getExternalFilesDir(DIRECTORY_DOWNLOADS)` (sin permisos de almacenamiento).
- Cierre correcto de conexiones HTTP y streams.
- Instalación lanzada en el hilo principal (`onPostExecute`).
- En Android 8+ verifica `canRequestPackageInstalls()`; si falta, abre **“Instalar apps desconocidas”** para la app.
- FileProvider para Android 7+ (`${applicationId}.provider`).
- Mensajes de error visibles al usuario.

`LoginActivity.java`:

- Se reactivó `comenzarActualizar()` (solo cuando no hay AIDL conectado).
- Mensaje de nueva versión corregido (antes decía “Nueva versión: true”).
- Si falla la verificación, se muestra el motivo en lugar de “no hay actualizaciones”.

### 7.3 Servidor de actualizaciones

| Dato | Valor |
|---|---|
| Archivo de versión | `https://ws8-pos-univida.univida.bo:7001/updates/unividapaxa920/versionfirmaproduccion.txt` |
| Servidor | Microsoft IIS 10.0, IP 181.188.175.133, puerto 7001 |
| JSON actual | `{"versionCode":5,"versionName":"1.4.2","downloadURL":"https://app-calidad.univida.bo:7001/.../UNIVIDA_V1.4.2_sign.apk"}` |
| Estado del APK | 404 en `ws8`; host `app-calidad` no resuelve |

**Para publicar una actualización:**

1. Subir el APK firmado con la misma clave (`unividapax.jks`) a:
   `/updates/unividapaxa920/` del sitio IIS (misma carpeta donde está el `versionfirmaproduccion.txt`).
2. Reemplazar `versionfirmaproduccion.txt` con un `versionCode` **mayor** al instalado, por ejemplo:
   ```json
   {
     "versionCode": 6,
     "versionName": "1.5.3",
     "downloadURL": "https://ws8-pos-univida.univida.bo:7001/updates/unividapaxa920/UNIVIDA_V1.5.3_sign.apk"
   }
   ```
3. Verificar que ambas URLs respondan sin 401/403/404.
4. Compilar el APK con el mismo `versionCode` y `versionName`.

---

## 8. Verificación técnica

- `gradlew compileDebugJavaWithJavac` → **BUILD SUCCESSFUL** después de cada bloque.
- `assembleDebug` en este entorno falla en D8 por incompatibilidad JDK 21 + Gradle 7.5; se comprobó que el fallo ocurre **también sin los cambios** (es del toolchain local, no del código). Compilar/instalar desde Android Studio con el JDK configurado.
- Pruebas en hardware realizadas por el usuario:
  - página de prueba en la E3 Plus: correcta;
  - comprobantes SOAT/SOATC por Bluetooth: correctos tras el ajuste de flujo (envío atómico y pausa entre bandas).

---

## 9. Estado y pendientes

### 9.1 Cambios sin commitear

| Archivo | Cambio |
|---|---|
| `imprime/ImpresoraIntegrada.java` (nuevo) | Detección de POS integrado |
| `imprime/ImprimirFacturaSinConfigurar.java` (nuevo) | Error guiado si no hay impresora |
| `imprime/ImprimirFactura.java` | Selección según POS integrado / Bluetooth |
| `activities/RootActivity.java` | Corrección GPS |
| `activities/LoginActivity.java` | Reactivación y mensajes del actualizador |
| `util/actualizar/Autoupdater.java` | Correcciones de verificación y descarga |
| `activities/PrincipalActivity.java` | Aviso “Configurar impresora” |
| `activities/ConfiguracionImpresoraActivity.java` | POS deshabilitado sin impresora, activación automática de Bluetooth |
| `activities/EfectivizarVentaActivity.java` | Mensaje de error específico |
| `fragmento/ListaVentasFragment.java` | Mensaje de error específico |
| `fragmento/SoatcResumenFragment.java` | Mensaje de error específico |
| `adapter/ItemSoatcVentaListarAdapter.java` | Mensaje de error específico |

### 9.2 Pendientes operativos

- Publicar en el servidor IIS el nuevo `versionfirmaproduccion.txt` y el APK con `versionCode` mayor.
- Verificar la firma del APK con la misma clave del instalado.
- Commit de los cambios pendientes.
- Si apareciera corrupción con la pausa de 200 ms, volver a 300 ms entre bandas.
- Opcional: consultar estado de la impresora (`DLE EOT`) para mensajes de papel/tapa/batería.

---

## 10. Anexo: flujo de configuración de impresora

1. **Configuración → Impresora**.
2. Si el equipo tiene impresora integrada: elegir “POS” o “Bluetooth”.
3. Si no tiene: la opción POS está deshabilitada; pulsar **“Buscar y emparejar impresora”**.
4. Emparejar `E3PLUS-75E0` (PIN `0000`).
5. **Imprimir prueba** (guarda la selección automáticamente).
6. Ajustar el **offset** si la tirilla no queda alineada con el papel de 56 mm.
7. Guardar.

---

*Fin del informe.*
