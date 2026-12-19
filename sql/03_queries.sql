-- T18: 20 read-only teaching/report queries. Java binds actor_id from AuthService.
-- psql parameters are DB inspection settings, NOT a replacement for application login.
\set ON_ERROR_STOP on
\pset pager off
\if :{?actor_id}
\else
\set actor_id 2
\endif
\if :{?class_id}
\else
\set class_id 101
\endif
\if :{?activity_id}
\else
\set activity_id 201
\endif
BEGIN READ ONLY;
SET LOCAL search_path TO public, pg_catalog;

\echo '01 my_classes'
-- name: my_classes
SELECT c.class_id,c.class_name,c.owner_id,CASE WHEN (actor.system_role='TEACHER' AND c.owner_id=actor.user_id) THEN 'OWNER' ELSE cm.class_role END AS relation
FROM classes c JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE'
LEFT JOIN class_members cm ON cm.class_id=c.class_id AND cm.user_id=actor.user_id
WHERE c.status='ACTIVE' AND ((actor.system_role='TEACHER' AND c.owner_id=actor.user_id) OR (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE'))) ORDER BY c.class_id;
-- end

\echo '02 class_members'
-- name: class_members
SELECT student.user_id,student.full_name,cm.class_role,cm.status AS membership_status,student.status AS account_status
FROM classes c JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE' JOIN class_members cm ON cm.class_id=c.class_id JOIN users student ON student.user_id=cm.user_id
WHERE c.class_id=:class_id AND c.status='ACTIVE' AND ((actor.system_role='TEACHER' AND c.owner_id=actor.user_id) OR (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE' AND scope_member.class_role='CO_OWNER'))) AND cm.status='ACTIVE' ORDER BY student.user_id;
-- end

\echo '03 pending_members'
-- name: pending_members
SELECT student.user_id,student.full_name,cm.requested_at
FROM classes c JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE' JOIN class_members cm ON cm.class_id=c.class_id JOIN users student ON student.user_id=cm.user_id
WHERE c.class_id=:class_id AND c.status='ACTIVE' AND ((actor.system_role='TEACHER' AND c.owner_id=actor.user_id) OR (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE' AND scope_member.class_role='CO_OWNER'))) AND cm.status='PENDING' AND student.system_role='STUDENT' AND student.status='ACTIVE'
ORDER BY cm.requested_at,student.user_id;
-- end

\echo '04 class_activities'
-- name: class_activities
SELECT a.activity_id,a.title,a.type,a.status,a.deadline,a.max_score
FROM activities a JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE'
WHERE c.class_id=:class_id AND c.status='ACTIVE' AND ((actor.system_role='TEACHER' AND c.owner_id=actor.user_id) OR (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE' AND scope_member.class_role='CO_OWNER'))) AND (actor.system_role='TEACHER' OR a.status IN ('PUBLISHED','CLOSED')) ORDER BY a.activity_id;
-- end

\echo '05 activity_recipients'
-- name: activity_recipients
SELECT r.recipient_id,r.student_id,student.full_name,r.assigned_at
FROM activity_recipients r JOIN activities a USING(activity_id) JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE'
JOIN users student ON student.user_id=r.student_id
WHERE a.activity_id=:activity_id AND c.status='ACTIVE' AND ((actor.system_role='TEACHER' AND c.owner_id=actor.user_id) OR (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE' AND scope_member.class_role='CO_OWNER'))) AND a.status IN ('PUBLISHED','CLOSED') ORDER BY r.student_id;
-- end

\echo '06 missing_submissions'
-- name: missing_submissions
SELECT r.recipient_id,r.student_id,student.full_name,a.activity_id
FROM activity_recipients r JOIN activities a USING(activity_id) JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE'
JOIN users student ON student.user_id=r.student_id
WHERE a.activity_id=:activity_id AND c.status='ACTIVE' AND ((actor.system_role='TEACHER' AND c.owner_id=actor.user_id) OR (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE' AND scope_member.class_role='CO_OWNER'))) AND a.status IN ('PUBLISHED','CLOSED')
AND NOT EXISTS(SELECT 1 FROM submissions s WHERE s.recipient_id=r.recipient_id AND s.status IN ('SUBMITTED','GRADED') AND s.submitted_at IS NOT NULL) ORDER BY r.student_id;
-- end

\echo '07 late_submissions'
-- name: late_submissions
SELECT s.submission_id,r.student_id,student.full_name,a.activity_id,a.title,s.attempt_number,a.deadline,s.submitted_at
FROM submissions s JOIN activity_recipients r USING(recipient_id) JOIN activities a USING(activity_id) JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE'
JOIN users student ON student.user_id=r.student_id
WHERE c.class_id=:class_id AND c.status='ACTIVE' AND ((actor.system_role='TEACHER' AND c.owner_id=actor.user_id) OR (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE' AND scope_member.class_role='CO_OWNER'))) AND a.status IN ('PUBLISHED','CLOSED') AND s.status IN ('SUBMITTED','GRADED') AND s.submitted_at IS NOT NULL AND s.submitted_at>a.deadline
ORDER BY s.submitted_at,s.submission_id;
-- end

\echo '08 submission_counts'
-- name: submission_counts
SELECT a.activity_id,count(r.recipient_id) AS assigned_students,
 count(r.recipient_id) FILTER(WHERE EXISTS(SELECT 1 FROM submissions s WHERE s.recipient_id=r.recipient_id AND s.status IN ('SUBMITTED','GRADED') AND s.submitted_at IS NOT NULL)) AS submitted_students,
 count(r.recipient_id) FILTER(WHERE NOT EXISTS(SELECT 1 FROM submissions s WHERE s.recipient_id=r.recipient_id AND s.status IN ('SUBMITTED','GRADED') AND s.submitted_at IS NOT NULL)) AS missing_students
FROM activities a JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE' LEFT JOIN activity_recipients r USING(activity_id)
WHERE a.activity_id=:activity_id AND c.status='ACTIVE' AND ((actor.system_role='TEACHER' AND c.owner_id=actor.user_id) OR (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE' AND scope_member.class_role='CO_OWNER'))) AND a.status IN ('PUBLISHED','CLOSED') GROUP BY a.activity_id;
-- end

\echo '09 average_grade'
-- name: average_grade
WITH ranked AS (
 SELECT s.*,row_number() OVER(PARTITION BY recipient_id ORDER BY attempt_number DESC,submission_id DESC) AS rn
 FROM submissions s WHERE s.status='GRADED' AND s.score IS NOT NULL AND s.submitted_at IS NOT NULL
)
SELECT avg(s.score) AS average,count(s.submission_id) AS graded_students
FROM ranked s JOIN activity_recipients r USING(recipient_id) JOIN activities a USING(activity_id) JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE'
WHERE a.activity_id=:activity_id AND c.status='ACTIVE' AND (actor.system_role='TEACHER' AND c.owner_id=actor.user_id) AND a.status IN ('PUBLISHED','CLOSED') AND s.rn=1;
-- end

\echo '10 latest_grades'
-- name: latest_grades
WITH ranked AS (
 SELECT s.*,row_number() OVER(PARTITION BY recipient_id ORDER BY attempt_number DESC,submission_id DESC) AS rn
 FROM submissions s WHERE s.status='GRADED' AND s.score IS NOT NULL AND s.submitted_at IS NOT NULL
)
SELECT r.student_id,student.full_name,s.submission_id,s.attempt_number,s.score,a.max_score,s.submitted_at
FROM ranked s JOIN activity_recipients r USING(recipient_id) JOIN activities a USING(activity_id) JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE'
JOIN users student ON student.user_id=r.student_id
WHERE a.activity_id=:activity_id AND c.status='ACTIVE' AND (actor.system_role='TEACHER' AND c.owner_id=actor.user_id) AND a.status IN ('PUBLISHED','CLOSED') AND s.rn=1 ORDER BY r.student_id;
-- end

\echo '11 grade_distribution'
-- name: grade_distribution
WITH ranked AS (
 SELECT s.*,row_number() OVER(PARTITION BY recipient_id ORDER BY attempt_number DESC,submission_id DESC) AS rn
 FROM submissions s WHERE s.status='GRADED' AND s.score IS NOT NULL AND s.submitted_at IS NOT NULL
)
SELECT CASE WHEN s.score/a.max_score>=0.8 THEN '80-100%' WHEN s.score/a.max_score>=0.5 THEN '50-<80%' ELSE '<50%' END AS score_band,count(*) AS students
FROM ranked s JOIN activity_recipients r USING(recipient_id) JOIN activities a USING(activity_id) JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE'
WHERE a.activity_id=:activity_id AND c.status='ACTIVE' AND (actor.system_role='TEACHER' AND c.owner_id=actor.user_id) AND a.status IN ('PUBLISHED','CLOSED') AND s.rn=1
GROUP BY score_band ORDER BY score_band;
-- end

\echo '12 class_grade_summary'
-- name: class_grade_summary
WITH ranked AS (
 SELECT s.*,row_number() OVER(PARTITION BY recipient_id ORDER BY attempt_number DESC,submission_id DESC) AS rn
 FROM submissions s WHERE s.status='GRADED' AND s.score IS NOT NULL AND s.submitted_at IS NOT NULL
)
SELECT a.activity_id,a.title,a.max_score,count(s.submission_id) AS graded_students,avg(s.score) AS average
FROM activities a JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE' LEFT JOIN activity_recipients r USING(activity_id)
LEFT JOIN ranked s ON s.recipient_id=r.recipient_id AND s.rn=1
WHERE c.class_id=:class_id AND c.status='ACTIVE' AND (actor.system_role='TEACHER' AND c.owner_id=actor.user_id) AND a.status IN ('PUBLISHED','CLOSED')
GROUP BY a.activity_id,a.title,a.max_score ORDER BY a.activity_id;
-- end

\echo '13 my_submission_history'
-- name: my_submission_history
SELECT a.activity_id,a.title,s.submission_id,s.attempt_number,s.status,s.score,s.feedback,s.submitted_at
FROM submissions s JOIN activity_recipients r USING(recipient_id) JOIN activities a USING(activity_id) JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE'
WHERE actor.system_role='STUDENT' AND r.student_id=actor.user_id AND c.status='ACTIVE' AND (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE')) AND a.status IN ('PUBLISHED','CLOSED') AND s.status IN ('SUBMITTED','GRADED') AND s.submitted_at IS NOT NULL ORDER BY a.activity_id,s.attempt_number;
-- end

\echo '14 my_latest_grades'
-- name: my_latest_grades
WITH ranked AS (
 SELECT s.*,row_number() OVER(PARTITION BY recipient_id ORDER BY attempt_number DESC,submission_id DESC) AS rn
 FROM submissions s WHERE s.status='GRADED' AND s.score IS NOT NULL AND s.submitted_at IS NOT NULL
)
SELECT a.activity_id,a.title,s.submission_id,s.attempt_number,s.score,a.max_score
FROM ranked s JOIN activity_recipients r USING(recipient_id) JOIN activities a USING(activity_id) JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE'
WHERE actor.system_role='STUDENT' AND r.student_id=actor.user_id AND c.status='ACTIVE' AND (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE')) AND a.status IN ('PUBLISHED','CLOSED') AND s.rn=1 ORDER BY a.activity_id;
-- end

\echo '15 my_assigned_activities'
-- name: my_assigned_activities
SELECT r.recipient_id,a.activity_id,a.class_id,a.title,a.type,a.status,a.deadline,
 (SELECT count(*) FROM submissions s WHERE s.recipient_id=r.recipient_id AND s.status IN ('SUBMITTED','GRADED') AND s.submitted_at IS NOT NULL) AS submitted_attempts
FROM activity_recipients r JOIN activities a USING(activity_id) JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE'
WHERE actor.system_role='STUDENT' AND r.student_id=actor.user_id AND c.status='ACTIVE' AND (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE')) AND a.status IN ('PUBLISHED','CLOSED') ORDER BY a.activity_id;
-- end

\echo '16 class_documents'
-- name: class_documents
SELECT d.document_id,d.title,d.file_url,d.created_by,cd.shared_at
FROM class_documents cd JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE' JOIN documents d USING(document_id)
WHERE c.class_id=:class_id AND c.status='ACTIVE' AND ((actor.system_role='TEACHER' AND c.owner_id=actor.user_id) OR (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE'))) ORDER BY d.document_id;
-- end

\echo '17 my_created_documents'
-- name: my_created_documents
SELECT d.document_id,d.title,d.file_url,d.created_at
FROM documents d JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE' WHERE d.created_by=actor.user_id
AND EXISTS(SELECT 1 FROM classes c WHERE c.status='ACTIVE' AND ((actor.system_role='TEACHER' AND c.owner_id=actor.user_id) OR (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE' AND scope_member.class_role='CO_OWNER')))) ORDER BY d.document_id;
-- end

\echo '18 frequent_document_creators'
-- name: frequent_document_creators
SELECT creator.user_id,creator.full_name,count(*) AS shared_documents
FROM class_documents cd JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE' JOIN documents d USING(document_id) JOIN users creator ON creator.user_id=d.created_by
WHERE c.class_id=:class_id AND c.status='ACTIVE' AND ((actor.system_role='TEACHER' AND c.owner_id=actor.user_id) OR (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE' AND scope_member.class_role='CO_OWNER')))
GROUP BY creator.user_id,creator.full_name HAVING count(*)>=2 ORDER BY shared_documents DESC,creator.user_id;
-- end

\echo '19 activities_without_recipients'
-- name: activities_without_recipients
SELECT a.activity_id,a.title,a.type,a.status
FROM activities a JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE'
WHERE c.class_id=:class_id AND c.status='ACTIVE' AND ((actor.system_role='TEACHER' AND c.owner_id=actor.user_id) OR (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE' AND scope_member.class_role='CO_OWNER'))) AND (actor.system_role='TEACHER' OR a.status IN ('PUBLISHED','CLOSED'))
AND NOT EXISTS(SELECT 1 FROM activity_recipients r WHERE r.activity_id=a.activity_id) ORDER BY a.activity_id;
-- end

\echo '20 daily_submission_counts'
-- name: daily_submission_counts
SELECT CAST(s.submitted_at AT TIME ZONE 'Asia/Ho_Chi_Minh' AS date) AS submitted_day,s.status,count(*) AS attempts
FROM submissions s JOIN activity_recipients r USING(recipient_id) JOIN activities a USING(activity_id) JOIN classes c USING(class_id) JOIN users actor ON actor.user_id=:actor_id AND actor.status='ACTIVE'
WHERE c.class_id=:class_id AND c.status='ACTIVE' AND ((actor.system_role='TEACHER' AND c.owner_id=actor.user_id) OR (actor.system_role='STUDENT' AND EXISTS(SELECT 1 FROM class_members scope_member WHERE scope_member.class_id=c.class_id AND scope_member.user_id=actor.user_id AND scope_member.status='ACTIVE' AND scope_member.class_role='CO_OWNER'))) AND a.status IN ('PUBLISHED','CLOSED') AND s.status IN ('SUBMITTED','GRADED') AND s.submitted_at IS NOT NULL
GROUP BY submitted_day,s.status ORDER BY submitted_day,s.status;
-- end

COMMIT;

