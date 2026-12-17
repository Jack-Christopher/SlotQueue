CREATE TABLE IF NOT EXISTS waitlist_entries (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id        UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    slot_id          UUID REFERENCES time_slots(id) ON DELETE CASCADE,
    resource_id      UUID REFERENCES resources(id) ON DELETE CASCADE,
    starts_at        TIMESTAMPTZ,
    email            VARCHAR(255) NOT NULL,
    priority_score   INT NOT NULL DEFAULT 0,
    status           VARCHAR(20) NOT NULL DEFAULT 'waiting',
    member_tier      VARCHAR(50),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    promoted_at      TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS priority_rules (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    location_id UUID NOT NULL REFERENCES locations(id) ON DELETE CASCADE,
    type        VARCHAR(40) NOT NULL,
    weight      INT NOT NULL DEFAULT 1,
    position    INT NOT NULL DEFAULT 0,
    active      BOOLEAN NOT NULL DEFAULT true,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS outbound_events (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id  UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    type       VARCHAR(40) NOT NULL,
    payload    TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

ALTER TABLE waitlist_entries ENABLE ROW LEVEL SECURITY;
ALTER TABLE waitlist_entries FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation ON waitlist_entries;
CREATE POLICY tenant_isolation ON waitlist_entries
    FOR ALL USING (tenant_id = current_setting('app.tenant_id')::uuid);

ALTER TABLE outbound_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE outbound_events FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation ON outbound_events;
CREATE POLICY tenant_isolation ON outbound_events
    FOR ALL USING (tenant_id = current_setting('app.tenant_id')::uuid);

ALTER TABLE priority_rules ENABLE ROW LEVEL SECURITY;
ALTER TABLE priority_rules FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation ON priority_rules;
CREATE POLICY tenant_isolation ON priority_rules
    FOR ALL USING (
        EXISTS (SELECT 1 FROM locations l
                WHERE l.id = priority_rules.location_id
                  AND l.tenant_id = current_setting('app.tenant_id')::uuid)
    );
