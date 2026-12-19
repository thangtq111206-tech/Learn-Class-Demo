-- T19 bootstrap only: psql as a PostgreSQL administrator, never a Java login.
-- Dedicated _test DB with 01_schema.sql already installed; no DROP/reset/business DML.
-- Password supplied through LEARNCLASS_DCL_DB_PASSWORD; never put it in this file.
\set ON_ERROR_STOP on
\set ECHO none
\getenv dcl_password LEARNCLASS_DCL_DB_PASSWORD
\if :{?dcl_password}
\else
\echo 'Set LEARNCLASS_DCL_DB_PASSWORD (at least 20 characters) before running this script.'
\quit 2
\endif
SELECT current_database() ~ '_test$' AND length(:'dcl_password')>=20 AS valid_inputs \gset
\if :valid_inputs
\else
\echo 'Use a dedicated _test database and a password of at least 20 characters.'
\quit 2
\endif
SELECT pg_get_userbyid(datdba) AS app_owner FROM pg_database WHERE datname=current_database() \gset
BEGIN;
DO $$
DECLARE marker text := 'LearnClass DCL v1 db='||(SELECT oid FROM pg_database WHERE datname=current_database())||' owner='||(SELECT datdba FROM pg_database WHERE datname=current_database());
        n text;
BEGIN
    IF NOT (SELECT rolsuper FROM pg_roles WHERE rolname=current_user) THEN
        RAISE EXCEPTION 'Use a DB administrator for role bootstrap; application Java must remain non-superuser';
    END IF;
    IF (SELECT r.rolsuper FROM pg_database d JOIN pg_roles r ON r.oid=d.datdba WHERE d.datname=current_database()) THEN
        RAISE EXCEPTION 'Database owner must be the non-superuser application account';
    END IF;
    FOREACH n IN ARRAY ARRAY['db_admin','db_teacher','db_student','db_student_login'] LOOP
        IF EXISTS(SELECT 1 FROM pg_roles WHERE rolname=n) THEN
            IF (SELECT shobj_description(oid,'pg_authid') FROM pg_roles WHERE rolname=n) IS DISTINCT FROM marker THEN
                RAISE EXCEPTION 'Refuse to change existing unmanaged role %; use a separate test cluster',n;
            END IF;
        ELSE
            EXECUTE format('CREATE ROLE %I NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS',n);
            EXECUTE format('COMMENT ON ROLE %I IS %L',n,marker);
        END IF;
    END LOOP;
    IF EXISTS(SELECT 1 FROM pg_auth_members m JOIN pg_roles member ON member.oid=m.member JOIN pg_roles parent ON parent.oid=m.roleid
              WHERE member.rolname IN ('db_admin','db_teacher','db_student','db_student_login')
                AND NOT (member.rolname='db_student_login' AND parent.rolname='db_student')) THEN
        RAISE EXCEPTION 'Unexpected inherited memberships in DCL roles; nothing was committed';
    END IF;
END $$;
ALTER ROLE db_admin NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS;
ALTER ROLE db_teacher NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS;
ALTER ROLE db_student NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS;
SELECT format('ALTER ROLE db_student_login LOGIN INHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD %L',:'dcl_password') \gexec
GRANT db_student TO db_student_login WITH INHERIT TRUE,SET FALSE,ADMIN FALSE;
SELECT format('REVOKE ALL PRIVILEGES ON DATABASE %I FROM db_admin,db_teacher,db_student,db_student_login',current_database()) \gexec
SELECT format('GRANT CONNECT ON DATABASE %I TO db_student_login',current_database()) \gexec
SET ROLE :"app_owner";
\ir 04_views_routines.sql
\ir dcl/object_grants.sql
RESET ROLE;
COMMIT;
\unset dcl_password
\echo 'DCL roles/login/view/grants ready. Java still uses its non-superuser application account.'
