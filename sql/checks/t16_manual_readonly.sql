-- DB verification only; console remains the authority for application session permissions.
\pset pager off
\if :{?recipient_id}
\else
\set recipient_id 602
\endif
SELECT current_database();
SELECT r.recipient_id,r.student_id,u.email,u.status AS account_status,a.activity_id,a.type,
       a.status AS activity_status,a.max_score,a.deadline,c.class_id,c.status AS class_status,
       cm.class_role,cm.status AS membership_status
FROM activity_recipients r JOIN activities a USING(activity_id) JOIN classes c USING(class_id)
JOIN users u ON u.user_id=r.student_id
LEFT JOIN class_members cm ON cm.class_id=a.class_id AND cm.user_id=r.student_id
WHERE r.recipient_id=:'recipient_id'::bigint;
SELECT s.submission_id,s.attempt_number,s.status,s.score,s.started_at,s.submitted_at,
       coalesce(s.submitted_at>a.deadline,false) AS is_late,
       (SELECT count(*) FROM quiz_answers qa WHERE qa.submission_id=s.submission_id) AS answered_questions
FROM submissions s JOIN activity_recipients r USING(recipient_id) JOIN activities a USING(activity_id)
WHERE s.recipient_id=:'recipient_id'::bigint ORDER BY s.attempt_number;
SELECT qa.submission_id,qa.question_id,q.question_text,qa.option_id,o.option_text
FROM quiz_answers qa JOIN submissions s USING(submission_id)
JOIN quiz_questions q USING(question_id) JOIN quiz_options o ON o.option_id=qa.option_id AND o.question_id=qa.question_id
WHERE s.recipient_id=:'recipient_id'::bigint ORDER BY s.attempt_number,qa.question_id;
