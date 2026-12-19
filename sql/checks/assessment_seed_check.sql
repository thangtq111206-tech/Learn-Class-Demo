-- Read-only verification after 07_seed_large.sql.
BEGIN READ ONLY;
SELECT 'users' AS table_name,count(*) AS row_count FROM users
UNION ALL SELECT 'classes',count(*) FROM classes
UNION ALL SELECT 'class_members',count(*) FROM class_members
UNION ALL SELECT 'activities',count(*) FROM activities
UNION ALL SELECT 'activity_recipients',count(*) FROM activity_recipients
UNION ALL SELECT 'submissions',count(*) FROM submissions
UNION ALL SELECT 'quiz_questions',count(*) FROM quiz_questions
UNION ALL SELECT 'quiz_options',count(*) FROM quiz_options
UNION ALL SELECT 'quiz_answers',count(*) FROM quiz_answers
UNION ALL SELECT 'documents',count(*) FROM documents
UNION ALL SELECT 'class_documents',count(*) FROM class_documents;

SELECT 'assessment_students' AS metric,count(*) AS actual FROM users WHERE email LIKE 'student%@assessment.test.local'
UNION ALL SELECT 'assessment_teachers',count(*) FROM users WHERE email LIKE 'teacher%@assessment.test.local'
UNION ALL SELECT 'invalid_recipient_scope',count(*)
FROM activity_recipients r JOIN activities a USING(activity_id) JOIN classes c ON c.class_id=a.class_id
JOIN users u ON u.user_id=r.student_id LEFT JOIN class_members m ON m.class_id=a.class_id AND m.user_id=r.student_id
WHERE c.join_code ~ '^LC[0-9]{4}$' AND (m.status IS DISTINCT FROM 'ACTIVE' OR u.system_role<>'STUDENT' OR u.status<>'ACTIVE' OR c.status<>'ACTIVE' OR a.status='DRAFT')
UNION ALL SELECT 'invalid_quiz_questions',count(*) FROM (
 SELECT q.question_id FROM quiz_questions q JOIN activities a USING(activity_id) JOIN classes c USING(class_id)
 LEFT JOIN quiz_options o USING(question_id) WHERE c.join_code ~ '^LC[0-9]{4}$'
 GROUP BY q.question_id HAVING count(o.option_id)<>4 OR count(*) FILTER(WHERE o.is_correct)<>1
) bad
UNION ALL SELECT 'invalid_quiz_point_totals',count(*) FROM (
 SELECT a.activity_id FROM activities a JOIN classes c USING(class_id) LEFT JOIN quiz_questions q USING(activity_id)
 WHERE c.join_code ~ '^LC[0-9]{4}$' AND a.type='QUIZ' GROUP BY a.activity_id,a.max_score
 HAVING count(q.question_id)<>5 OR sum(q.points) IS DISTINCT FROM a.max_score
) bad
UNION ALL SELECT 'invalid_submission_score',count(*) FROM submissions s JOIN activity_recipients r USING(recipient_id)
 JOIN activities a USING(activity_id) JOIN classes c USING(class_id)
 WHERE c.join_code ~ '^LC[0-9]{4}$' AND (s.score>a.max_score OR (s.status='GRADED' AND s.score IS NULL))
UNION ALL SELECT 'invalid_quiz_answer_activity',count(*) FROM quiz_answers qa JOIN submissions s USING(submission_id)
 JOIN activity_recipients r USING(recipient_id) JOIN activities a USING(activity_id) JOIN classes c USING(class_id)
 JOIN quiz_questions q USING(question_id) WHERE c.join_code ~ '^LC[0-9]{4}$' AND q.activity_id<>r.activity_id
UNION ALL SELECT 'invalid_quiz_score',count(*) FROM (
 SELECT s.submission_id FROM submissions s JOIN activity_recipients r USING(recipient_id)
 JOIN activities a USING(activity_id) JOIN classes c USING(class_id)
 LEFT JOIN quiz_answers qa USING(submission_id) LEFT JOIN quiz_questions q ON q.question_id=qa.question_id
 LEFT JOIN quiz_options o ON o.option_id=qa.option_id
 WHERE c.join_code ~ '^LC[0-9]{4}$' AND a.type='QUIZ'
 GROUP BY s.submission_id,s.score HAVING count(qa.answer_id)<>5 OR s.score IS DISTINCT FROM sum(CASE WHEN o.is_correct THEN q.points ELSE 0 END)
) bad;
COMMIT;
