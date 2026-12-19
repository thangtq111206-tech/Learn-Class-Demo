-- Optional cleanup of the SPECIFIED demo fixtures after manual T05 testing.
-- Does not delete rows or reset schema; refuses databases without _test suffix.
BEGIN;
DO $$ BEGIN
 IF current_database() !~ '_test$' THEN
  RAISE EXCEPTION 'Refuse fixture cleanup outside a dedicated _test database';
 END IF;
END $$;
UPDATE users SET status='ACTIVE' WHERE user_id=4 AND email='member@test.local';
UPDATE users SET status='BLOCKED' WHERE user_id=7 AND email='blocked@test.local';
UPDATE classes SET status='ACTIVE' WHERE class_id=103 AND join_code='OPEN103';
COMMIT;
