-- DB inspection only; test application permissions through the console.
\pset pager off
\if :{?class_id}
\else
\set class_id 101
\endif
\if :{?document_id}
\else
\set document_id 901
\endif
SELECT current_database();
SELECT c.class_id,c.class_name,c.status AS class_status,c.owner_id,u.system_role AS owner_role,u.status AS owner_status
FROM classes c JOIN users u ON u.user_id=c.owner_id WHERE c.class_id=:'class_id'::bigint;
SELECT u.user_id,u.email,u.system_role,u.status AS account_status,cm.class_role,cm.status AS membership_status
FROM users u LEFT JOIN class_members cm ON cm.user_id=u.user_id AND cm.class_id=:'class_id'::bigint
WHERE u.user_id IN (4,5,6,7,8) ORDER BY u.user_id;
SELECT cd.class_id,d.document_id,d.title,d.file_url,d.created_by,d.created_at,cd.shared_at
FROM class_documents cd JOIN documents d USING(document_id)
WHERE cd.class_id=:'class_id'::bigint ORDER BY d.document_id;
SELECT d.document_id,d.title,d.file_url,d.created_by,d.created_at,
       (SELECT coalesce(json_agg(class_id ORDER BY class_id),'[]'::json) FROM class_documents cd WHERE cd.document_id=d.document_id) AS linked_classes
FROM documents d WHERE d.document_id=:'document_id'::bigint;
