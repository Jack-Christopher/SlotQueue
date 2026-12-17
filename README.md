# SlotQueue

SlotQueue es una aplicación multi-tenant para gestionar reservas de instalaciones deportivas. Permite consultar horarios, crear reservas temporales (*holds*) para evitar colisiones, confirmar reservas y gestionar listas de espera cuando no hay disponibilidad. Incluye un panel para administrar recursos, reservas, reglas y disponibilidad.

## Arquitectura

- `apps/web`: interfaz web con Next.js App Router, React, TypeScript, Tailwind CSS y Redux Toolkit. Incluye páginas públicas de reserva por club y un panel de administración.
- `services/api`: API REST en Java 21 y Spring Boot 3. Organiza el dominio en módulos de tenants, catálogo, reservas, listas de espera, cuotas y observabilidad.
- PostgreSQL almacena tenants, recursos, horarios y reservas. Flyway gestiona las migraciones; las políticas de seguridad a nivel de fila aíslan los datos de cada tenant.
- Redis proporciona almacenamiento y coordinación de datos temporales.
- `infra/terraform`: módulos Terraform que usan los proveedores Docker y Local para configurar el entorno de desarrollo local.
- `load/k6`: scripts k6 para medir la concurrencia al reservar un mismo horario.

## Tecnologías

| Componente | Tecnologías |
| --- | --- |
| Web | Next.js 16, React 19, TypeScript, Tailwind CSS 4, Redux Toolkit |
| API | Java 21, Spring Boot 3, Spring Security, Spring Data JPA, Spring Data Redis |
| Datos | PostgreSQL 16, Redis 7, Flyway |
| Observabilidad | Spring Actuator, Micrometer, Prometheus, Grafana y OpenTelemetry |
| Entorno local | Docker y Terraform |
| Pruebas | JUnit, Testcontainers, Playwright y k6 |

## Entorno local con Terraform

Se necesita Docker en ejecución y Terraform instalado. Desde la raíz del proyecto:

```bash
terraform -chdir=infra/terraform/envs/dev init
terraform -chdir=infra/terraform/envs/dev apply
```

Terraform solicitará las variables sensibles requeridas por el entorno, como la contraseña de PostgreSQL y la de Grafana. Al completar `apply`, la web queda disponible en `http://127.0.0.1:13000`, la API en `http://127.0.0.1:18080` y Grafana en `http://127.0.0.1:3001`. Prometheus escucha en `http://127.0.0.1:9090`.

El entorno local ejecuta la API y el scheduler en contenedores separados para que el trabajo programado tenga una única instancia activa. La API expone comprobaciones de salud y métricas en sus endpoints de Spring Actuator.

Para detener y eliminar los recursos administrados por este entorno:

```bash
terraform -chdir=infra/terraform/envs/dev destroy
```

## Pruebas

API:

```bash
cd services/api
./mvnw test
```

Web y pruebas de navegador:

```bash
cd apps/web
npm ci
npm run build
npm run test:e2e
```

Las pruebas E2E requieren que Playwright tenga instalado el navegador configurado por el proyecto.

## Prueba de carga

Con el entorno local en ejecución y un identificador de horario válido:

```bash
k6 run \
  -e API_BASE_URL=http://127.0.0.1:18080 \
  -e SLOTQUEUE_SLUG=club-norte \
  -e SLOT_ID=<id-del-horario> \
  load/k6/hold-race.js
```

El escenario simula solicitudes concurrentes para el mismo horario y mide la creación de holds, los conflictos y las confirmaciones.
