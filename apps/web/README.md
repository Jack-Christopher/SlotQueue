# SlotQueue Web

Interfaz web de SlotQueue: permite a jugadores consultar la disponibilidad de un club y reservar un horario, y ofrece al personal del club páginas para consultar la operación. Está construida con Next.js App Router, React, TypeScript, Tailwind CSS y Redux Toolkit.

## Rutas y pantallas

| Ruta | Renderizado | Función |
| --- | --- | --- |
| `/` | Client Component | Formulario para introducir el slug de un club y abrir su página pública. |
| `/b/[slug]` | Server Component con interfaz cliente | Consulta de disponibilidad, filtro por deporte, selección de horario, hold, confirmación y espera de ofertas. |
| `/app/login` | Client Component | Envía slug, correo y contraseña al endpoint de login; la sesión se conserva en una cookie HTTP. |
| `/app` | Client Component | Consulta la ocupación del día y enlaza las secciones del panel. |
| `/app/resources` | Client Component | Consulta y muestra los recursos del club. |
| `/app/bookings` | Server Component | Consulta y muestra las reservas, reenviando la cookie recibida en el navegador. |
| `/app/waitlist` | Server Component | Consulta y muestra las entradas en espera y sus puntuaciones. |
| `/app/rules` | Client Component | Consulta las reglas de prioridad de una sede seleccionada por UUID. |
| `/app/settings` | Server Component | Muestra el plan y sus cuotas. |

`app/layout.tsx` define el idioma español, la tipografía, estilos globales y el proveedor Redux. Las páginas que dependen de datos del panel desactivan el renderizado instantáneo de Next y realizan solicitudes sin caché.

## Flujo público de reserva

1. `/b/[slug]` carga los horarios disponibles y permite filtrarlos por deporte. La disponibilidad se vuelve a consultar cada ocho segundos.
2. Al seleccionar un horario, `HoldForm` solicita un hold con el correo del jugador y una clave `Idempotency-Key`.
3. Si la API devuelve un hold, Redux guarda el token y su vencimiento. `Countdown` calcula el tiempo restante a partir del instante absoluto y actualiza la pantalla cada segundo.
4. El jugador confirma el hold. La interfaz distingue, entre otros, el error de cuota `402`, el conflicto `409` y el hold vencido `410`.
5. Si el horario ya está ocupado, el formulario intenta añadir el correo a la lista de espera. Mientras la página siga abierta, la interfaz consulta ofertas cada tres segundos y permite confirmar una oferta recibida.

El botón «Descartar» limpia el estado del hold en la interfaz; no llama al endpoint de liberación. El vencimiento real del hold lo determina la API.

## Estado del cliente

El store está deliberadamente limitado a estado temporal de la experiencia:

- `bookingSession` (`store/slices/hold.ts`): recurso y horario seleccionados, token, correo, vencimiento y estado de la reserva.
- `availability` (`store/slices/slots.ts`): horarios, filtros y estado de carga/error. `loadAvailability` obtiene datos a través del cliente API.
- `waitlistOffer` (`store/slices/waitlistOffer.ts`): token y vencimiento de una oferta promocionada.

`Providers` conecta Redux con el árbol de React. La selección visual del horario y el estado de carga de su formulario son locales a los componentes; el intervalo del contador no se guarda en Redux.

## Cliente HTTP y configuración

`lib/api.ts` centraliza las solicitudes al API. `API_BASE` toma el valor público `NEXT_PUBLIC_API_URL` y, si no está definido, usa `http://localhost:8080`. Las solicitudes públicas se envían sin caché y convierten respuestas HTTP fallidas en `ApiError`, que contiene el código de estado y el cuerpo de la respuesta.

El módulo exporta funciones para consultar disponibilidad y horarios, crear/confirmar/liberar holds, unirse a la lista de espera y consultar ofertas. `panelRequest` envía las credenciales de cookies (`credentials: "include"`). Las páginas de servidor del panel reenvían explícitamente la cookie recibida.

`NEXT_PUBLIC_API_URL` se incorpora al bundle durante la compilación. Para ejecutar la aplicación de desarrollo contra el stack local:

```bash
NEXT_PUBLIC_API_URL=http://127.0.0.1:18080 npm run dev
```

La imagen Docker acepta el argumento de build `NEXT_PUBLIC_API_URL` y usa `http://127.0.0.1:18080` como valor predeterminado. El servidor Next escucha en el puerto `3000` dentro del contenedor.

## Estructura

```text
app/
  app/                 páginas del panel
  b/[slug]/            página pública de cada club
  globals.css          estilos globales y Tailwind
  layout.tsx           layout raíz, metadatos y Redux Provider
components/            grilla, formulario de hold y cuenta atrás
lib/api.ts             cliente HTTP y tipos compartidos
store/                 configuración Redux y slices
tests/                 pruebas Playwright
```

## Desarrollo, build y lint

Desde `apps/web`:

```bash
npm ci
npm run dev
npm run lint
npm run build
npm run start
```

`npm run dev` y `npm run start` usan el puerto `3000` por defecto. El build de producción genera la aplicación de Next.js y `npm run start` la sirve.

## Pruebas de navegador

Playwright está configurado en `playwright.config.ts` para abrir `http://127.0.0.1:13000`. La configuración no inicia servidores automáticamente: antes de ejecutar las pruebas, el entorno debe estar levantado, el API debe responder en `http://127.0.0.1:18080` y los navegadores de Playwright deben estar instalados.

```bash
npm run test:e2e
```

Las pruebas actuales cubren la colisión entre dos contextos de navegador y el alta en lista de espera, el filtro por deporte y el rechazo de confirmación por cuota. El recorrido completo de expiración del hold, promoción, recepción y aceptación de oferta todavía no está automatizado de extremo a extremo.

## Alcance actual de la interfaz

Las páginas de recursos y reglas muestran datos, pero no implementan todavía formularios de alta o edición. La página de lista de espera muestra las entradas, pero no tiene controles de promoción manual; la tabla de reservas no ofrece cancelación. Algunas consultas del panel convierten errores de red en listas vacías o datos ausentes, por lo que la presentación de errores no es uniforme.
