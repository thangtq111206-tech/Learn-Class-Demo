-- Read-only metadata checks as the application owner. No passwords or row updates.
\set ON_ERROR_STOP on
BEGIN READ ONLY;
SELECT current_database(),current_user,rolsuper,rolcreaterole FROM pg_roles WHERE rolname=current_user;
SELECT rolname,rolcanlogin,rolsuper,rolcreaterole,rolcreatedb,rolbypassrls
FROM pg_roles WHERE rolname IN ('db_admin','db_teacher','db_student','db_student_login') ORDER BY rolname;
SELECT column_name FROM information_schema.columns
WHERE table_schema='public' AND table_name='v_public_users' ORDER BY ordinal_position;
SELECT has_table_privilege('db_student_login','public.v_public_users','SELECT') AS can_select_view,
       has_table_privilege('db_student_login','public.users','SELECT') AS can_select_users,
       has_table_privilege('db_student_login','public.quiz_options','SELECT') AS can_select_keys,
       has_table_privilege('db_student_login','public.users','UPDATE') AS can_update_users;
SELECT member.rolname AS member,parent.rolname AS parent,m.inherit_option,m.set_option,m.admin_option
FROM pg_auth_members m JOIN pg_roles member ON member.oid=m.member JOIN pg_roles parent ON parent.oid=m.roleid
WHERE member.rolname='db_student_login';
SELECT count(*) AS actual_users FROM public.users;
COMMIT;
