-- Read-only T02 checks. No passwords/hashes printed, no database reset.
SELECT system_role, count(*) AS users FROM users GROUP BY system_role ORDER BY system_role;
SELECT u.user_id,u.system_role,cm.class_id,cm.class_role,cm.status
FROM users u JOIN class_members cm USING(user_id) WHERE u.user_id=5 ORDER BY cm.class_id;
SELECT class_id,user_id,status FROM class_members WHERE class_id=101 AND user_id=6;
SELECT activity_id,type,status FROM activities ORDER BY activity_id;
SELECT activity_id,count(*) AS questions FROM quiz_questions GROUP BY activity_id ORDER BY activity_id;
SELECT document_id,count(*) AS shared_classes FROM class_documents GROUP BY document_id;
SELECT count(*) AS quiz_answers FROM quiz_answers;
