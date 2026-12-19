-- Optional: remove only the two named, ungraded manual T12 attempts for recipient 601.
-- Keep submissions for T13 grading unless you explicitly want to repeat T12 from a clean fixture.
\set ON_ERROR_STOP on
BEGIN;
DO $$
BEGIN
    IF current_database() NOT LIKE '%\_test' ESCAPE '\' THEN
        RAISE EXCEPTION 'Cleanup only supports a dedicated _test database';
    END IF;
    PERFORM 1 FROM activities a JOIN classes c USING(class_id)
      WHERE a.activity_id=201 AND a.type='ASSIGNMENT' AND a.status='PUBLISHED'
        AND c.class_id=101 AND c.owner_id=2 AND c.join_code='A101' FOR SHARE OF a,c;
    IF NOT FOUND THEN RAISE EXCEPTION 'Unexpected T12 activity/class fixture'; END IF;
    PERFORM 1 FROM activity_recipients r JOIN users u ON u.user_id=r.student_id
      WHERE r.recipient_id=601 AND r.activity_id=201 AND r.student_id=4
        AND u.email='member@test.local' FOR UPDATE OF r;
    IF NOT FOUND THEN RAISE EXCEPTION 'Unexpected T12 recipient fixture'; END IF;
    PERFORM 1 FROM submissions s WHERE s.recipient_id=601 AND s.submission_id>702
      AND (s.content='Manual T12 first'
        OR (s.content IS NULL AND s.file_url='https://example.test/manual-t12/answer.txt'))
      FOR UPDATE;
    IF EXISTS(SELECT 1 FROM submissions s WHERE s.recipient_id=601 AND s.submission_id>702
      AND (s.content='Manual T12 first'
        OR (s.content IS NULL AND s.file_url='https://example.test/manual-t12/answer.txt'))
      AND (s.status<>'SUBMITTED' OR s.score IS NOT NULL OR s.feedback IS NOT NULL
           OR EXISTS(SELECT 1 FROM quiz_answers q WHERE q.submission_id=s.submission_id))) THEN
        RAISE EXCEPTION 'Refuse to delete graded, changed or quiz-linked attempts';
    END IF;
END $$;
DELETE FROM submissions WHERE recipient_id=601 AND submission_id>702
  AND (content='Manual T12 first'
    OR (content IS NULL AND file_url='https://example.test/manual-t12/answer.txt'))
  AND status='SUBMITTED' AND score IS NULL AND feedback IS NULL;
COMMIT;
