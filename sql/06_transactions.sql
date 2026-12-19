-- Optional transaction illustration. App/table owner on a dedicated seeded _test DB.
-- NOT an installation step. All business row changes below are rolled back.
-- No identity INSERT and no setval, so the demonstration consumes no sequence IDs.
BEGIN;
DO $$ BEGIN
    IF current_database() !~ '_test$' THEN RAISE EXCEPTION 'Transaction demo requires a dedicated _test database'; END IF;
    IF NOT EXISTS(SELECT 1 FROM activities WHERE activity_id=202 AND status='DRAFT') THEN
        RAISE EXCEPTION 'Expected seeded draft 202; do not reset user data to force this demo';
    END IF;
END $$;
SELECT 'before' AS stage,activity_id,title,max_score FROM activities WHERE activity_id=202;
SAVEPOINT demo_changes;
UPDATE activities SET title='T20 temporary transaction title' WHERE activity_id=202;
UPDATE classes SET description='T20 temporary class description' WHERE class_id=101;
SELECT 'within transaction' AS stage,activity_id,title FROM activities WHERE activity_id=202;
DO $$ BEGIN
    BEGIN
        UPDATE activities SET max_score=-1 WHERE activity_id=202;
        RAISE EXCEPTION 'Expected a max_score check violation';
    EXCEPTION WHEN check_violation THEN
        RAISE NOTICE 'Expected SQLState 23514 caught; failed statement rolled back';
    END;
END $$;
ROLLBACK TO SAVEPOINT demo_changes;
SELECT 'after savepoint rollback' AS stage,activity_id,title,max_score FROM activities WHERE activity_id=202;
ROLLBACK;
SELECT 'after full rollback' AS stage,activity_id,title,max_score FROM activities WHERE activity_id=202;
