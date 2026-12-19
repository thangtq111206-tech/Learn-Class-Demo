-- Read-only verification; optional psql -v student_id=5 -v activity_id=201.
-- This is a DB inspection script, not an application session/permission check.
\pset pager off
\if :{?student_id}
\else
\set student_id 4
\endif
\if :{?activity_id}
\else
\set activity_id 201
\endif
SELECT current_database();
SELECT u.user_id,u.email,u.system_role,u.status AS account_status,c.class_id,c.status AS class_status,
       cm.class_role,cm.status AS membership_status
FROM users u JOIN class_members cm ON cm.user_id=u.user_id JOIN classes c USING(class_id)
WHERE u.user_id=:'student_id'::bigint ORDER BY c.class_id;

SELECT s.submission_id,r.recipient_id,r.student_id,a.activity_id,a.class_id,s.attempt_number,
       s.content,s.file_url,s.status,s.score,a.max_score,s.feedback,s.submitted_at,
       COALESCE(s.submitted_at>a.deadline,false) AS is_late
FROM submissions s JOIN activity_recipients r USING(recipient_id) JOIN activities a USING(activity_id)
JOIN classes c USING(class_id) JOIN users u ON u.user_id=r.student_id
JOIN class_members cm ON cm.class_id=a.class_id AND cm.user_id=r.student_id
WHERE r.student_id=:'student_id'::bigint AND u.system_role='STUDENT' AND u.status='ACTIVE'
  AND c.status='ACTIVE' AND cm.status='ACTIVE' AND a.status IN ('PUBLISHED','CLOSED')
  AND s.status IN ('SUBMITTED','GRADED') AND s.submitted_at IS NOT NULL
ORDER BY a.class_id,a.activity_id,s.attempt_number,s.submission_id;

SELECT a.activity_id,a.title,a.status AS activity_status,c.class_id,c.owner_id,c.status AS class_status,
       r.recipient_id,r.student_id,u.full_name,
       CASE WHEN EXISTS(SELECT 1 FROM submissions s WHERE s.recipient_id=r.recipient_id
             AND s.status IN ('SUBMITTED','GRADED') AND s.submitted_at IS NOT NULL)
         THEN 'SUBMITTED' ELSE 'MISSING' END AS submission_status
FROM activities a JOIN classes c USING(class_id)
JOIN activity_recipients r USING(activity_id) JOIN users u ON u.user_id=r.student_id
WHERE a.activity_id=:'activity_id'::bigint ORDER BY r.student_id;
