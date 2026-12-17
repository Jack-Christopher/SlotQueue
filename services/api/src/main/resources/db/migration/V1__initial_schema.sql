CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE IF NOT EXISTS tenants (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    slug                   VARCHAR(100) NOT NULL UNIQUE,
    plan                   VARCHAR(20) NOT NULL DEFAULT 'STARTER',
    timezone               VARCHAR(60) NOT NULL DEFAULT 'America/Bogota',
    ttl_hold_minutes       INT,
    max_locations          INT NOT NULL DEFAULT 1,
    max_resources          INT NOT NULL DEFAULT 5,
    max_bookings_per_month INT NOT NULL DEFAULT 500,
    max_panel_users        INT NOT NULL DEFAULT 2,
    metrics_retention_days INT NOT NULL DEFAULT 30,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS locations (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id   UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    name        VARCHAR(150) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS resources (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    location_id     UUID NOT NULL REFERENCES locations(id) ON DELETE CASCADE,
    sport           VARCHAR(30) NOT NULL,
    slot_minutes    INT NOT NULL,
    weekly_schedule TEXT NOT NULL DEFAULT '{}',
    active          BOOLEAN NOT NULL DEFAULT true,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS time_slots (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id    UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    resource_id  UUID NOT NULL REFERENCES resources(id) ON DELETE CASCADE,
    starts_at    TIMESTAMPTZ NOT NULL,
    ends_at      TIMESTAMPTZ NOT NULL,
    version      INT NOT NULL DEFAULT 1,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (resource_id, starts_at)
);

CREATE TABLE IF NOT EXISTS reservation_holds (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id        UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    slot_id          UUID NOT NULL REFERENCES time_slots(id) ON DELETE CASCADE,
    status           VARCHAR(20) NOT NULL DEFAULT 'active',
    expires_at       TIMESTAMPTZ NOT NULL,
    hold_token       UUID NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    email            VARCHAR(255) NOT NULL,
    idempotency_key  VARCHAR(255) NOT NULL,
    member_tier      VARCHAR(50),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS uix_one_active_hold_per_slot
    ON reservation_holds (slot_id)
    WHERE status = 'active';

CREATE TABLE IF NOT EXISTS bookings (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id    UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    slot_id      UUID NOT NULL REFERENCES time_slots(id) ON DELETE CASCADE,
    status       VARCHAR(20) NOT NULL DEFAULT 'confirmed',
    email        VARCHAR(255) NOT NULL,
    confirmed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS uix_one_non_cancelled_booking_per_slot
    ON bookings (slot_id)
    WHERE status <> 'cancelled';

CREATE TABLE IF NOT EXISTS processed_commands (
    tenant_id        UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    idempotency_key  VARCHAR(255) NOT NULL,
    response_code    INT NOT NULL,
    response_body    TEXT NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, idempotency_key)
);

CREATE TABLE IF NOT EXISTS panel_users (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id     UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(20) NOT NULL DEFAULT 'OPERATOR',
    UNIQUE (tenant_id, email),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS monthly_counters (
    tenant_id         UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    year_month        VARCHAR(7) NOT NULL,
    confirmed_bookings INT NOT NULL DEFAULT 0,
    PRIMARY KEY (tenant_id, year_month)
);
