-- Optional cleanup of the NEW "Manual T11" demo Assignment only.
-- Required psql argument: -v activity_id=<ID created in the T11 manual test>
-- Never use on a demo/personal database or after submission testing has begun.
\set ON_ERROR_STOP on
BEGIN;
SELECT set_config('learnclass.cleanup_activity_id', :'activity_id', true);
DO $$
DECLARE target_id BIGINT := current_setting('learnclass.cleanup_activity_id')::BIGINT;
BEGIN
 IF current_database() !~ '_test$' OR target_id<=206 THEN
  RAISE EXCEPTION 'Refuse cleanup outside _test or for protected seed activity IDs';
 END IF;
 PERFORM 1 FROM activities a JOIN classes c ON c.class_id=a.class_id
 WHERE a.activity_id=target_id AND a.class_id=101 AND a.type='ASSIGNMENT'
   AND a.title='Manual T11' AND c.owner_id=2 AND c.join_code='A101'
 FOR UPDATE OF a FOR SHARE OF c;
 IF NOT FOUND THEN
  RAISE EXCEPTION 'Manual T11 fixture identity mismatch; no cleanup performed';
 END IF;
 -- Block new recipients/submissions while verifying that the test row is safe to remove.
 PERFORM 1 FROM activity_recipients WHERE activity_id=target_id FOR UPDATE;
 IF EXISTS(SELECT 1 FROM submissions s JOIN activity_recipients r ON r.recipient_id=s.recipient_id
           WHERE r.activity_id=target_id) THEN
  RAISE EXCEPTION 'Assignment has submissions; no cleanup performed';
 END IF;
END $$;
DELETE FROM activities WHERE activity_id=current_setting('learnclass.cleanup_activity_id')::BIGINT;
COMMIT;
