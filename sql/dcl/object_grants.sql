-- T19: execute as application table/view owner after 04_views_routines.sql.
-- Known demo roles only; never revoke privileges from PUBLIC or existing application roles.
DO $$
DECLARE expected text := 'LearnClass DCL v1 db='||(SELECT oid FROM pg_database WHERE datname=current_database())||' owner='||(SELECT oid FROM pg_roles WHERE rolname=current_user);
BEGIN
    IF current_database() !~ '_test$' OR EXISTS(
        SELECT 1 FROM unnest(ARRAY['db_admin','db_teacher','db_student','db_student_login']) AS names(name)
        LEFT JOIN pg_roles r ON r.rolname=names.name
        WHERE r.oid IS NULL OR shobj_description(r.oid,'pg_authid') IS DISTINCT FROM expected) THEN
        RAISE EXCEPTION 'Missing or mismatched managed DCL roles; run 05_permissions.sql as DB administrator first';
    END IF;
END $$;
REVOKE ALL PRIVILEGES ON ALL TABLES IN SCHEMA public FROM db_admin,db_teacher,db_student,db_student_login;
REVOKE ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA public FROM db_admin,db_teacher,db_student,db_student_login;
REVOKE ALL PRIVILEGES ON SCHEMA public FROM db_admin,db_teacher,db_student,db_student_login;
GRANT USAGE ON SCHEMA public TO db_admin,db_teacher,db_student;
GRANT SELECT ON public.v_public_users TO db_admin,db_teacher,db_student;
GRANT SELECT ON public.classes,public.activities,public.quiz_questions,public.quiz_options TO db_teacher;
GRANT SELECT ON public.classes,public.class_members,public.activities,public.activity_recipients,
                public.submissions,public.documents,public.class_documents TO db_admin;
DO $$
BEGIN
    IF has_table_privilege('db_student_login','public.users','SELECT')
       OR has_table_privilege('db_student_login','public.quiz_options','SELECT')
       OR has_table_privilege('db_student_login','public.users','UPDATE')
       OR has_table_privilege('db_student_login','public.v_public_users','UPDATE')
       OR has_schema_privilege('db_student_login','public','CREATE') THEN
        RAISE EXCEPTION 'Student inherits excessive privileges; inspect PUBLIC/role grants instead of silently changing them';
    END IF;
END $$;
