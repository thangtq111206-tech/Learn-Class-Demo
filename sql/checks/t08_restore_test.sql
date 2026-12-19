-- Restore only pending@test.local's original T08 fixture after approval testing.
\set ON_ERROR_STOP on
BEGIN;
DO $$ BEGIN
 IF current_database() !~ '_test$' THEN
  RAISE EXCEPTION 'Refuse fixture cleanup outside a dedicated _test database';
 END IF;
 IF NOT EXISTS(SELECT 1 FROM classes WHERE class_id=101 AND owner_id=2 AND join_code='A101')
    OR NOT EXISTS(SELECT 1 FROM users WHERE user_id=6 AND email='pending@test.local')
    OR NOT EXISTS(SELECT 1 FROM class_members WHERE class_id=101 AND user_id=6 AND class_role='MEMBER'
                  AND requested_at=TIMESTAMPTZ '2030-01-15T10:00:00Z') THEN
  RAISE EXCEPTION 'Fixture identity mismatch; no cleanup performed';
 END IF;
END $$;
UPDATE class_members SET status='PENDING',joined_at=NULL
WHERE class_id=101 AND user_id=6 AND class_role='MEMBER' AND status='ACTIVE'
  AND requested_at=TIMESTAMPTZ '2030-01-15T10:00:00Z';
COMMIT;
