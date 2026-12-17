# SlotQueue: documentación técnica

## Propósito y alcance

SlotQueue gestiona reservas de instalaciones deportivas para varios clubes en una misma aplicación. Un jugador consulta la disponibilidad pública de un club, retiene un horario durante un tiempo limitado y lo confirma. Si el horario está ocupado, puede unirse a una lista de espera. El personal del club administra recursos, reservas, reglas y disponibilidad desde un panel.

El sistema está orientado a recursos exclusivos por franja: una cancha o un carril se reserva como una unidad independiente. No implementa pagos de reservas, mensajes SMS ni entrega de webhooks a servicios de terceros. La infraestructura Terraform del repositorio levanta un entorno local con Docker; no configura un despliegue en la nube.

## Componentes

| Ruta | Responsabilidad | Tecnologías principales |
| --- | --- | --- |
| `apps/web` | Experiencia pública de reservas y páginas del panel | Next.js App Router, React, TypeScript, Tailwind CSS, Redux Toolkit |
| `services/api` | API REST y lógica de negocio en un monolito modular | Java 21, Spring Boot 3, Spring Security, JPA, Redis |
| PostgreSQL | Fuente de verdad de tenants, catálogo, horarios, holds y reservas | PostgreSQL 16, Flyway, Row-Level Security |
| Redis | Caché de disponibilidad, límite de solicitudes y datos temporales del hold | Redis 7 |
| `infra/terraform` | Red, base de datos, servicios de aplicación y observabilidad local | Terraform, proveedores Docker y Local |
| `load/k6` | Escenario de concurrencia sobre un mismo horario | k6 |

El backend separa el dominio en paquetes `tenant`, `catalog`, `booking`, `waitlist`, `billing`, `observability` y `app`. La aplicación web concentra la reserva efímera en slices de Redux para la sesión de hold, la disponibilidad y la oferta de lista de espera; los datos de administración se consultan desde las páginas del panel.

## Modelo de dominio y aislamiento

Los tenants se identifican por `slug`. Cada tenant tiene sedes, recursos deportivos y franjas horarias materializadas. Las tablas de negocio guardan `tenant_id`; Flyway habilita y fuerza Row-Level Security en las tablas multi-tenant seleccionadas. La política compara `tenant_id` con el parámetro transaccional de PostgreSQL `app.tenant_id`. Las operaciones del backend establecen ese valor dentro de la transacción correspondiente.

Las migraciones describen, entre otras, estas entidades:

- `tenants`, `locations` y `resources`: clubes, sedes y recursos reservables, incluido el deporte y la duración de cada franja.
- `time_slots`: instancias de horario generadas a partir del calendario del recurso. La clave `(resource_id, starts_at)` evita duplicar una franja al regenerar el horizonte.
- `reservation_holds`: retenciones temporales con token UUID, vencimiento, estado y clave de idempotencia.
- `bookings`: reservas confirmadas o canceladas.
- `waitlist_entries` y `priority_rules`: personas en espera y reglas de orden de promoción.
- `processed_commands` y `monthly_counters`: respuestas idempotentes y contadores de cuota mensual.

El aislamiento se prueba con el rol de API de PostgreSQL: al establecer el contexto del tenant A, una consulta no debe revelar una franja del tenant B.

## Reserva sin doble asignación

PostgreSQL es la autoridad para decidir si una franja se puede reservar. Redis acelera lecturas y apoya límites temporales, pero no concede el cupo.

1. La API bloquea la fila de `time_slots` con `SELECT ... FOR UPDATE`.
2. Comprueba que no haya otro hold activo, una reserva confirmada ni otro hold activo del mismo email para ese tenant.
3. Inserta un hold con token aleatorio y vencimiento determinado por el plan. Los índices únicos parciales de la base protegen también contra dos holds activos o dos bookings no cancelados para el mismo slot.
4. `Idempotency-Key` es obligatorio al crear y confirmar un hold. El resultado del comando se guarda por tenant y clave; repetirlo devuelve la respuesta guardada.
5. Para confirmar, la API comprueba que el hold siga activo y vigente, aplica la cuota mensual y, en una misma transacción, marca el hold como confirmado, inserta el booking y actualiza el contador.

Respuestas relevantes: `201` al crear el hold, `409` si el slot no está disponible, `410` si el hold no existe o venció y `402` si la confirmación supera la cuota del plan. La API permite liberar un hold activo. Cancelar un booking confirmado deja el slot disponible y puede iniciar la promoción de una entrada en espera.

La disponibilidad pública acepta filtros por sede, deporte, recurso y rango de fechas. Sus respuestas se cachean en Redis durante 15 segundos; la creación y confirmación de reservas siguen verificándose en PostgreSQL. Actualmente la clave de caché incluye tenant, recurso y día, pero no todos los filtros de la consulta, por lo que distintas consultas filtradas pueden compartir una entrada.

## Lista de espera y tareas programadas

Al expirar un hold, el job libera el slot y `WaitlistService` busca las entradas en espera de ese slot. Calcula la prioridad con las reglas activas de la sede, desempata por antigüedad y crea un nuevo hold para la entrada mejor posicionada. La reserva no se confirma automáticamente: la persona debe aceptar la oferta antes de que venza.

El job de expiración se ejecuta con el intervalo configurado (10 segundos por defecto) y solo se registra cuando `slotqueue.scheduler-enabled=true`. El job de materialización corre a las 02:00 y genera franjas hasta 14 días adelante. En Terraform, `api` sirve solicitudes con el scheduler apagado y `api-scheduler` usa la misma imagen con el scheduler activo, evitando iniciar dos planificadores en el stack habitual.

La API pública permite inscribirse en la lista de espera y consultar ofertas por email; la interfaz consulta ofertas periódicamente mientras el jugador permanece en la página. El backend también permite promocionar manualmente desde el panel.

## API, seguridad y cuotas

Rutas públicas principales:

- `GET /public/{slug}/availability`: disponibilidad con filtros opcionales.
- `POST /public/{slug}/holds`, `POST /public/{slug}/holds/{token}/confirm` y `DELETE /public/{slug}/holds/{token}`: ciclo de vida del hold.
- `POST /public/{slug}/waitlist` y `GET /public/{slug}/me/offers`: lista de espera y consulta de ofertas.

El panel ofrece autenticación, consulta de recursos, reservas, lista de espera, ocupación, reglas y ajustes; además permite crear recursos, promocionar entradas y cancelar reservas. Usa JWT en cookie `HttpOnly`, contraseñas BCrypt, cookie `SameSite=Lax` y atributo `Secure` fuera de localhost. Spring Security deja accesibles el login público, la API pública y Actuator, y protege las demás rutas del panel. CORS permite los orígenes locales utilizados por la web.

La API comprueba límites de plan antes de confirmar reservas y al crear recursos o reglas. Los límites de referencia definidos para los planes incluyen una sede, cinco recursos y 500 reservas mensuales para Starter; hasta tres sedes, 30 recursos y 5 000 reservas mensuales para Pro; Enterprise admite hasta 200 recursos como límite de protección. El precio que se muestra en ajustes es informativo: no hay cobro integrado.

El límite de creación de holds usa Redis por dirección IP y tenant; si Redis falla, ese límite se omite temporalmente, mientras PostgreSQL sigue impidiendo que un email mantenga más de un hold activo en el mismo tenant. Las credenciales y contraseñas de demostración se suministran por configuración, no se incluyen como valores secretos en el código.

## Interfaz web

La ruta pública `/b/[slug]` muestra horarios y permite iniciar y confirmar holds. Al recibir un conflicto, ofrece añadir el email a la lista de espera; presenta un contador para un hold propio y para una oferta recibida. La disponibilidad se refresca periódicamente y se puede filtrar por deporte. Redux conserva el estado efímero de reserva y los filtros, mientras que las páginas del panel cargan los datos de administración desde el API.

El panel web incluye páginas bajo `/app` para recursos, reservas, lista de espera, reglas y ajustes. La autenticación y autorización efectivas se aplican en el API, no por ocultar páginas en el cliente.

## Datos de demostración

Con `slotqueue.seed-demo=true`, un `ApplicationRunner` idempotente prepara los tenants `club-norte` y `club-cuota` si todavía no existen. `club-norte` incluye recursos de tenis, pádel, piscina y básquet, franjas de distintas duraciones y un usuario administrador cuando se proporciona `SEED_DEMO_PASSWORD`. `club-cuota` permite probar el rechazo por límite mensual. Desactivar la propiedad evita sembrar estos datos.

## Entorno local

Se requiere Docker en ejecución, Terraform, Java 21 para las pruebas de API y Node.js 22 para la web. El entorno principal está en `infra/terraform/envs/dev`; `terraform apply` requiere definir las contraseñas sensibles que declaran sus variables.

```bash
terraform -chdir=infra/terraform/envs/dev init
terraform -chdir=infra/terraform/envs/dev apply
```

Puertos publicados en loopback por el entorno de desarrollo:

| Servicio | Dirección |
| --- | --- |
| Web | `http://127.0.0.1:13000` |
| API | `http://127.0.0.1:18080` |
| PostgreSQL | `127.0.0.1:54321` |
| Redis | `127.0.0.1:63791` |
| Prometheus | `http://127.0.0.1:9090` |
| Grafana | `http://127.0.0.1:3001` |

Terraform mantiene el volumen `slotqueue_pg` en el root separado `infra/terraform/envs/data`; destruir el entorno `dev` no está diseñado para borrar ese volumen. El root `envs/demo` contiene actualmente la configuración de red, no es otra instancia completa del stack `dev`.

Para apagar el entorno de desarrollo:

```bash
terraform -chdir=infra/terraform/envs/dev destroy
```

## Observabilidad

Spring Actuator expone salud y métricas Prometheus. La imagen de API incluye el agente Java de OpenTelemetry y exporta OTLP al collector del entorno. Terraform configura collector, Prometheus y Grafana con sus archivos de configuración y dashboard.

La instrumentación incluye contadores de holds creados, bookings confirmados, conflictos, cuota rechazada, holds expirados y promociones, además de gauges para vencimiento pendiente, solapamientos, holds activos y ocupación. Hay una diferencia semántica que debe tenerse en cuenta: `slotqueue_waitlist_accepted_total` cuenta entradas promocionadas, no aceptaciones reales por parte de jugadores. `slotqueue_db_pool_pending` está registrado, pero no está conectado actualmente a una fuente que actualice su valor.

## Pruebas y ejecución de escenarios

Pruebas de API, incluyendo Testcontainers:

```bash
cd services/api
./mvnw test
```

Entre los casos cubiertos están la competencia de 50 hilos (un hold exitoso y 49 conflictos), repetición idempotente, aislamiento RLS, confirmación contra la cuota, vencimiento y promoción, cancelación con promoción y duraciones de franjas. La prueba de configuración verifica que el bean del job solo exista con el flag habilitado; no sustituye una prueba estable de dos instancias del scheduler compartiendo la misma base.

Build y pruebas de navegador:

```bash
cd apps/web
npm ci
npm run build
npm run test:e2e
```

Playwright usa `http://127.0.0.1:13000`; el stack debe estar levantado y el navegador de Playwright instalado. Las pruebas actuales ejercitan el conflicto que lleva a lista de espera, el filtro por deporte y el rechazo `402`. No automatizan todavía el recorrido completo de dos jugadores desde expiración hasta aceptación de la oferta.

Prueba de carga contra un horario válido:

```bash
k6 run \
  -e API_BASE_URL=http://127.0.0.1:18080 \
  -e SLOTQUEUE_SLUG=club-norte \
  -e SLOT_ID=<id-del-horario> \
  load/k6/hold-race.js
```

El escenario envía solicitudes concurrentes al mismo slot y registra holds, conflictos y confirmaciones. Después de la carga, la métrica o consulta de control de solapamientos debe ser cero; el guion k6 y la prueba E2E no reemplazan esa comprobación operacional.
