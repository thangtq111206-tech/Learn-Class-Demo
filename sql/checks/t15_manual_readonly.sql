-- Owner DB inspection, not the Student app view. Includes correct flags for verification.
\pset pager off
\if :{?activity_id}
\else
\set activity_id 204
\endif
SELECT current_database();
SELECT a.activity_id,a.class_id,a.title,a.type,a.status,a.max_score,a.deadline,c.owner_id,c.status AS class_status
FROM activities a JOIN classes c USING(class_id) WHERE a.activity_id=:'activity_id'::bigint;
SELECT q.question_id,q.question_text,q.points,count(o.option_id) AS option_count,
       count(o.option_id) FILTER(WHERE o.is_correct) AS correct_count
FROM quiz_questions q LEFT JOIN quiz_options o USING(question_id)
WHERE q.activity_id=:'activity_id'::bigint GROUP BY q.question_id ORDER BY q.question_id;
SELECT q.question_id,o.option_id,o.option_text,o.is_correct
FROM quiz_questions q JOIN quiz_options o USING(question_id)
WHERE q.activity_id=:'activity_id'::bigint ORDER BY q.question_id,o.option_id;
SELECT coalesce(sum(points),0) AS total_points FROM quiz_questions WHERE activity_id=:'activity_id'::bigint;
SELECT recipient_id,student_id FROM activity_recipients WHERE activity_id=:'activity_id'::bigint ORDER BY student_id;
