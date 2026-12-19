-- Restore only member@test.local's original class role after T09 manual testing.
\set ON_ERROR_STOP on
BEGIN;
DO $$ BEGIN
 IF current_database() !~ '_test$' THEN
  RAISE EXCEPTION 'Refuse fixture cleanup outside a dedicated _test database';
 END IF;
 IF NOT EXISTS(SELECT 1 FROM classes WHERE class_id=101 AND owner_id=2 AND join_code='A101')
    OR NOT EXISTS(SELECT 1 FROM users WHERE user_id=4 AND email='member@test.local' AND system_role='STUDENT')
    OR NOT EXISTS(SELECT 1 FROM class_members WHERE class_id=101 AND user_id=4 AND status='ACTIVE'
                  AND requested_at=TIMESTAMPTZ '2030-01-10T10:00:00Z') THEN
  RAISE EXCEPTION 'Fixture identity mismatch; no cleanup performed';
 END IF;
END $$;
UPDATE class_members SET class_role='MEMBER'
WHERE class_id=101 AND user_id=4 AND status='ACTIVE' AND class_role='CO_OWNER'
  AND requested_at=TIMESTAMPTZ '2030-01-10T10:00:00Z';
COMMIT;
