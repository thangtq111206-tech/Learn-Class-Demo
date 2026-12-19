-- Read-only fixture and persisted submission checks for T12. Does not reset data.
\pset pager off
SELECT current_database();
SELECT r.recipient_id,r.student_id,u.email,u.status AS account_status,
       a.activity_id,a.class_id,a.type,a.status AS activity_status,a.deadline,
       c.status AS class_status,cm.status AS membership_status,
       (SELECT count(*) FROM submissions s WHERE s.recipient_id=r.recipient_id) AS attempts,
       (SELECT max(attempt_number) FROM submissions s WHERE s.recipient_id=r.recipient_id) AS latest_attempt
FROM activity_recipients r JOIN activities a USING(activity_id)
JOIN classes c USING(class_id) JOIN users u ON u.user_id=r.student_id
LEFT JOIN class_members cm ON cm.class_id=a.class_id AND cm.user_id=r.student_id
WHERE r.recipient_id IN (601,602,603,605) ORDER BY r.recipient_id;

SELECT s.submission_id,s.recipient_id,r.student_id,s.attempt_number,s.content,s.file_url,
       s.status,s.submitted_at,s.score,s.feedback,
       CASE WHEN a.deadline IS NULL THEN false ELSE s.submitted_at>a.deadline END AS is_late
FROM submissions s JOIN activity_recipients r USING(recipient_id)
JOIN activities a USING(activity_id)
WHERE s.recipient_id IN (601,603,605) ORDER BY s.recipient_id,s.attempt_number;
