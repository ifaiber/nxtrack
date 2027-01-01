# Saldo Claro

App Android de finanzas personales. Requiere Android 8.0 o posterior. Las cuentas,
los movimientos, las categorías y los presupuestos se guardan en SQLite mediante Room.

## Compilación

Abre esta carpeta en Android Studio con JDK 17 o superior y Android SDK 35.
Con el SDK configurado, ejecuta el siguiente comando.

```sh
./gradlew :app:assemblePreviewDebug
```

Las pruebas unitarias se ejecutan con:

```sh
./gradlew :domain:test :data:testDebugUnitTest :reports:testDebugUnitTest
```

El APK de pruebas usa el paquete `com.saldoclaro.app.reductionpreview`.
Para generar la versión NXTrack de producción, ejecuta
`./gradlew :app:assembleProductionRelease` y firma el APK resultante con la
clave de producción. NXTrack usa el paquete `com.nxtrack.app`.

## Arquitectura

El proyecto sigue una arquitectura limpia. Las dependencias apuntan hacia el
dominio, que es Kotlin puro y no conoce Android, Room ni Gson.

```text
:domain <- :data
:domain <- :ui <- pantallas (:home, :accounts, ...)
:app compone todos los módulos
```

- Los modelos, las reglas, los puertos y los casos de uso viven en `domain`.
- `data` implementa los puertos. Solo `app` depende de `data`.
- Las pantallas dependen de `domain` y `ui`, y no dependen entre sí.
- `AppContainer`, en `app`, construye las implementaciones y las entrega.
- Una regla de negocio incumplida lanza `FinanceRuleException`; `ui` la traduce
  a partir de `FinanceRule`.

## Módulos

| Módulo | Responsabilidad |
|---|---|
| `app` | Arranque, composición de dependencias, navegación e integraciones de Android. |
| `domain` | Modelos, reglas financieras, contratos de IA, puertos y casos de uso. |
| `data` | Room, respaldo JSON, preferencias, clientes de IA y claves cifradas. |
| `ui` | Componentes de formulario y presentación compartidos. |
| `home` | Saldos activos, resumen del mes y gráfica por categoría. |
| `accounts` | Editor de cuentas regulares, de crédito y préstamos, teclado de saldos, cupo, corte y pago de tarjetas, metas de ahorro y notas. |
| `movements` | Registro rápido, búsqueda por texto o importe (por período o en todo el historial) historial agrupado por día, duplicar un movimiento y deshacer su borrado. |
| `categories` | Edición y archivo de categorías y subcategorías. |
| `reports` | Flujo diario, comparativo mensual y gráfica por categoría. |
| `budgets` | Filtros por cuenta y ramas de categorías, períodos, gráfica acumulada e historial. |
| `recurring` | Programaciones recurrentes y revisión de ocurrencias pendientes. |
| `settings` | Moneda principal, tema, versión y preferencias locales. |
| `backup` | Selector de archivos Android, confirmación y estado del respaldo, exportación CSV y copia automática. |
| `assistant` | Conversación, configuración del asistente y lectura de imágenes. |

Room exporta el esquema de la base de datos en `data/schemas`. `MigrationSchemaTest`
ejecuta las migraciones en la JVM desde cada versión exportada y compara el resultado
con el último esquema.

Los movimientos guardan importes en unidades menores. Cada transferencia
registra el importe de origen y el de destino en una operación. El resumen
mantiene COP y USD separados. Los presupuestos cuentan gastos en su propia
moneda. Las categorías admiten varios niveles, y al elegir un padre en
un presupuesto se incluyen sus descendientes. La migración mantiene los
presupuestos anteriores como mensuales de calendario, con su categoría
original y todas las cuentas de la misma moneda.

## Metas de ahorro

Una cuenta que no sea de crédito puede tener una meta y una fecha opcional. El
avance es el saldo real de la cuenta; si hay fecha, la app sugiere cuánto
aportar al mes. La sugerencia no crea movimientos: puedes programar el aporte
como movimiento recurrente.

## Corte y pago de tarjetas

En una cuenta de crédito puedes definir el día de corte y el día de pago (los
dos o ninguno). La app estima el próximo corte, la fecha límite y el valor
pendiente del último extracto; las compras del día de corte entran en él. Si el
mes no tiene ese día se usa el último. No calcula intereses, pago mínimo ni
cargos del banco, y no conoce los cambios de fecha por festivos.

Al registrar un gasto con tarjeta puedes elegir de 1 a 48 cuotas. La compra
completa ocupa cupo, saldo, informes y presupuestos en su fecha; solo el valor
a pagar se reparte, una parte en cada corte, y la última recoge el resto de la
división. El registro rápido y el asistente usan siempre una cuota. No se
pueden adelantar ni refinanciar cuotas: un pago mayor que lo facturado reduce
la deuda. Una tarjeta con compras a cuotas no puede cambiar de tipo.

## Préstamos entre personas

Una cuenta de tipo **Préstamo** representa lo que hay pendiente con una persona
en una moneda: con saldo positivo te debe y con saldo negativo le debes. Desde
su detalle, **Presté / pagué** y **Recibí** preparan la transferencia con otra
cuenta, así que prestar no cuenta como gasto. Los préstamos no entran en el
saldo total, la proyección ni las alertas de liquidez; Inicio muestra por
separado lo que te deben y lo que debes. Un préstamo perdonado se registra como
gasto desde esa cuenta. No calcula intereses ni vencimientos, y una cuenta
existente no puede convertirse en préstamo ni dejar de serlo. Un respaldo con
préstamos no se puede importar en versiones anteriores de la app.

## Avisos de presupuesto y de tarjeta

La app avisa una vez cuando lo gastado en el período llega al 80 % y otra al
100 % de un presupuesto, y desde tres días antes del vencimiento estimado de una
tarjeta con valor pendiente. Cada aviso se puede apagar en **Ajustes →
Notificaciones**. La revisión usa alarmas inexactas, así que no hay hora fija.
Al actualizar la app no se avisan los presupuestos que ya estaban pasados.

## Widget de la pantalla de inicio

El widget de NXTrack muestra cuánto queda disponible por día en un presupuesto
(el mismo valor de Inicio), el exceso del período y un botón para registrar un
gasto. El presupuesto se elige en **Ajustes → Registrar gasto**; en
«Automático» se usa el general de la moneda principal, si lo hay. Con el bloqueo
de la app activado no muestra nombres ni importes, y tanto el widget como el
botón piden desbloquear. Se actualiza al cambiar los datos o los ajustes; el
cambio de día puede tardar hasta una hora.

## Formato de moneda

En **Opciones → Formato de moneda** puedes cambiar los separadores de miles y
decimales, la posición del código de moneda y los ceros de los importes enteros.
La app aplica la agrupación mientras escribes y guarda los valores en centavos.

## Bloqueo de la app

**Ajustes → Seguridad** permite pedir la huella o la clave del teléfono al abrir
la app, incluido el registro rápido, y al volver después de un minuto en segundo
plano. Está apagado por defecto y solo se activa tras autenticarse. Mientras
está activo, la app no aparece en la vista de recientes ni en capturas. No hay
PIN propio: si se quita el bloqueo de pantalla del teléfono, la app se abre sin
pedirlo. No cifra la base de datos ni oculta el contenido de las
notificaciones.

## Movimientos recurrentes

Activa **Repetir cada mes** al guardar un movimiento nuevo. El registro inicial
queda en el historial y la primera repetición se programa para el mes siguiente.
Si el mes es más corto, se usa su último día y el calendario recupera el día
original cuando vuelve a estar disponible. La app revisa los vencimientos al
abrirla o volver a ella. Las ocurrencias manuales quedan fuera de los saldos y
presupuestos hasta que las confirmes.

En **Movimientos → Recurrentes** puedes editar las próximas ocurrencias, pausar,
reanudar o saltar una fecha. Al reanudar, se omiten las fechas que pasaron en
pausa. Los respaldos guardan también las reglas y las confirmaciones pendientes.

## Importar y exportar datos

Desde Inicio, toca la nube, o entra en **Ajustes → Copia de seguridad**, y
selecciona **Importar respaldo** o **Exportar respaldo**. Los archivos JSON de
Saldo Claro incluyen cuentas, categorías, movimientos y presupuestos. Al
importar, la app valida el archivo, muestra los totales de registros y pide
confirmación. La restauración reemplaza los datos financieros en una sola
transacción. Las preferencias de apariencia y moneda se guardan por separado.

En **Ajustes → Copia de seguridad**, **Exportar movimientos (CSV)** crea una
hoja de cálculo con todo el historial, sin las conciliaciones. Usa `;` y coma
decimal en español, y `,` y punto decimal en inglés. No sirve para restaurar
datos y el archivo no está cifrado.

En la misma pantalla, **Copia automática** guarda el respaldo JSON en una
carpeta que elijas, como máximo una vez al día y solo si los datos cambiaron, y
conserva las 7 copias más recientes. Solo borra archivos con el nombre que ella
misma genera (`<app>-auto-AAAAMMDD-HHMMSS.json`). Se importan con **Importar
respaldo**. No están cifradas, Android decide la hora, y algunos proveedores en
la nube no permiten elegir carpetas.

El archivo de demostración incluye datos ficticios de septiembre a noviembre
de 2026. Está disponible como recurso de prueba del módulo `data`.

## Integración con IA

`domain` define los contratos del proveedor, las consultas de finanzas y la
validación de borradores. `data` integra Groq y Gemini, la conexión y el
almacenamiento de claves. `assistant` contiene las pantallas y la selección de
imágenes. Cada proveedor tiene su propia clave cifrada en el dispositivo y se
selecciona en **Configuración → Asistente IA**.
