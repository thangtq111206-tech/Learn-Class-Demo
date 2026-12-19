-- Read-only T13 fixture and persisted grades; no reset or UPDATE.
\pset pager off
SELECT current_database();
SELECT a.activity_id,a.type,a.status AS activity_status,a.max_score,c.class_id,c.owner_id,
       c.status AS class_status,u.system_role AS owner_role,u.status AS owner_status
FROM activities a JOIN classes c USING(class_id) JOIN users u ON u.user_id=c.owner_id
WHERE a.activity_id IN (201,203) ORDER BY a.activity_id;
SELECT s.submission_id,r.recipient_id,r.student_id,a.activity_id,s.attempt_number,
       s.content,s.file_url,s.submitted_at,s.status,s.score,a.max_score,s.feedback
FROM submissions s JOIN activity_recipients r USING(recipient_id) JOIN activities a USING(activity_id)
WHERE a.activity_id IN (201,203) ORDER BY a.activity_id,r.student_id,s.attempt_number;
