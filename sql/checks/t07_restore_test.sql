-- Optional T07 fixture cleanup only: does not reset the schema or other memberships.
\set ON_ERROR_STOP on
BEGIN;
DO $$
BEGIN
    IF right(current_database(), 5) <> '_test' THEN
        RAISE EXCEPTION 'Refuse fixture cleanup outside a dedicated _test database';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM classes WHERE class_id=103 AND join_code='OPEN103' AND owner_id=2)
       OR NOT EXISTS (SELECT 1 FROM classes WHERE class_id=101 AND join_code='A101' AND owner_id=2)
       OR NOT EXISTS (SELECT 1 FROM users WHERE user_id=4 AND email='member@test.local')
       OR NOT EXISTS (SELECT 1 FROM users WHERE user_id=8 AND email='outsider@test.local') THEN
        RAISE EXCEPTION 'Fixture identity mismatch; no cleanup performed';
    END IF;
END $$;
DELETE FROM class_members
WHERE class_id=103 AND user_id=4 AND class_role='MEMBER' AND status='ACTIVE';
DELETE FROM class_members
WHERE class_id=101 AND user_id=8 AND class_role='MEMBER' AND status='PENDING' AND joined_at IS NULL;
COMMIT;
