-- T19 public projection. Run as the non-superuser owner of the application tables.
-- No business rows are changed. No functions/routines are required.
DO $$
BEGIN
    IF current_database() !~ '_test$' THEN RAISE EXCEPTION 'DCL demo requires a dedicated _test database'; END IF;
    IF NOT EXISTS(SELECT 1 FROM pg_class WHERE oid='public.users'::regclass AND relowner=(SELECT oid FROM pg_roles WHERE rolname=current_user)) THEN
        RAISE EXCEPTION 'Run view setup as the application table owner';
    END IF;
    IF to_regclass('public.v_public_users') IS NOT NULL AND NOT EXISTS(
        SELECT 1 FROM pg_class WHERE oid=to_regclass('public.v_public_users') AND relkind='v'
          AND relowner=(SELECT oid FROM pg_roles WHERE rolname=current_user)
          AND obj_description(oid,'pg_class')='LearnClass DCL public users v1') THEN
        RAISE EXCEPTION 'Refuse to replace an unmanaged v_public_users object';
    END IF;
END $$;
CREATE OR REPLACE VIEW public.v_public_users WITH (security_barrier=true,security_invoker=false) AS
SELECT user_id,full_name,email,system_role,status FROM public.users;
COMMENT ON VIEW public.v_public_users IS 'LearnClass DCL public users v1';
