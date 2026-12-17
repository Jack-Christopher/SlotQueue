-- Tablas de negocio con tenant_id (se les aplica RLS).
-- `tenants` es el registro de inquilinos y no lleva tenant_id; `flyway_schema_history` es de Flyway.
ALTER TABLE locations ENABLE ROW LEVEL SECURITY;
ALTER TABLE resources ENABLE ROW LEVEL SECURITY;
ALTER TABLE time_slots ENABLE ROW LEVEL SECURITY;
ALTER TABLE reservation_holds ENABLE ROW LEVEL SECURITY;
ALTER TABLE bookings ENABLE ROW LEVEL SECURITY;
ALTER TABLE processed_commands ENABLE ROW LEVEL SECURITY;
ALTER TABLE panel_users ENABLE ROW LEVEL SECURITY;
ALTER TABLE monthly_counters ENABLE ROW LEVEL SECURITY;

ALTER TABLE locations FORCE ROW LEVEL SECURITY;
ALTER TABLE resources FORCE ROW LEVEL SECURITY;
ALTER TABLE time_slots FORCE ROW LEVEL SECURITY;
ALTER TABLE reservation_holds FORCE ROW LEVEL SECURITY;
ALTER TABLE bookings FORCE ROW LEVEL SECURITY;
ALTER TABLE processed_commands FORCE ROW LEVEL SECURITY;
ALTER TABLE panel_users FORCE ROW LEVEL SECURITY;
ALTER TABLE monthly_counters FORCE ROW LEVEL SECURITY;

DO $$
DECLARE t text;
BEGIN
    FOR t IN
        SELECT tablename FROM pg_tables WHERE schemaname = 'public'
          AND tablename IN ('locations','resources','time_slots','reservation_holds',
                            'bookings','processed_commands','panel_users','monthly_counters')
    LOOP
        EXECUTE format('DROP POLICY IF EXISTS tenant_isolation ON %I', t);
        EXECUTE format(
            'CREATE POLICY tenant_isolation ON %I FOR ALL USING (tenant_id = current_setting(''app.tenant_id'')::uuid)',
            t
        );
    END LOOP;
END $$;
