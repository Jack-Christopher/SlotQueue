DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'slotqueue_api') THEN
        CREATE ROLE slotqueue_api NOLOGIN NOBYPASSRLS;
    ELSE
        ALTER ROLE slotqueue_api NOLOGIN NOBYPASSRLS;
    END IF;
END $$;

GRANT USAGE ON SCHEMA public TO slotqueue_api;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO slotqueue_api;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO slotqueue_api;
