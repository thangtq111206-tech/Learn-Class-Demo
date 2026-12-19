-- Optional: remove only a NEW Manual T15 Quiz with no submissions. Keep it for T16 by default.
-- Required: psql -v activity_id=<new Quiz ID> -f sql/checks/t15_cleanup_test.sql
\set ON_ERROR_STOP on
BEGIN;
SELECT set_config('learnclass.cleanup_quiz_id',:'activity_id',true);
DO $$
DECLARE target_id BIGINT := current_setting('learnclass.cleanup_quiz_id')::BIGINT;
BEGIN
    IF current_database() !~ '_test$' OR target_id<=206 THEN
        RAISE EXCEPTION 'Refuse cleanup outside _test or for protected seed activity IDs';
    END IF;
    PERFORM 1 FROM activities a JOIN classes c USING(class_id)
      WHERE a.activity_id=target_id AND a.type='QUIZ' AND a.title='Manual T15'
        AND c.class_id=101 AND c.owner_id=2 AND c.join_code='A101'
      FOR UPDATE OF a FOR SHARE OF c;
    IF NOT FOUND THEN RAISE EXCEPTION 'Manual T15 fixture mismatch'; END IF;
    PERFORM 1 FROM activity_recipients WHERE activity_id=target_id FOR UPDATE;
    IF EXISTS(SELECT 1 FROM submissions s JOIN activity_recipients r USING(recipient_id) WHERE r.activity_id=target_id) THEN
        RAISE EXCEPTION 'Quiz has submissions; no cleanup performed';
    END IF;
END $$;
DELETE FROM activities WHERE activity_id=current_setting('learnclass.cleanup_quiz_id')::BIGINT;
COMMIT;
