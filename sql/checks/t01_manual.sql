-- Run with psql in a dedicated *_test database. All inserted rows are rolled back.
\set ON_ERROR_STOP on
\set VERBOSITY verbose
\pset pager off
SELECT current_database() ~ '_test$' AND NOT rolsuper AS safe_test_database
FROM pg_roles WHERE rolname = current_user \gset
\if :safe_test_database
\else
    \echo 'STOP: use a non-superuser login in a dedicated _test database.'
    \quit 2
\endif

\echo 'CASE 1: expect table_count = 11 and the 11 specified table names.'
SELECT current_database() AS database, current_user AS username;
SELECT count(*) AS table_count FROM information_schema.tables
WHERE table_schema = 'public' AND table_type = 'BASE TABLE';
SELECT table_name FROM information_schema.tables
WHERE table_schema = 'public' AND table_type = 'BASE TABLE' ORDER BY table_name;

BEGIN;
INSERT INTO users(user_id, full_name, email, password_hash, system_role, status)
VALUES (900001, 'Manual T01', 'manual-t01@test.local', 'test-only', 'STUDENT', 'ACTIVE');

-- Expected errors are printed for the human to inspect. Savepoints recover the
-- transaction after each expected constraint violation; no row is committed.
\set ON_ERROR_STOP off
\echo 'CASE 2: expect ERROR 23505; then duplicate_email_rows = 1.'
SAVEPOINT duplicate_email;
INSERT INTO users(user_id, full_name, email, password_hash, system_role, status)
VALUES (900002, 'Duplicate', 'manual-t01@test.local', 'test-only', 'STUDENT', 'ACTIVE');
ROLLBACK TO SAVEPOINT duplicate_email;
SELECT count(*) AS duplicate_email_rows FROM users WHERE email = 'manual-t01@test.local';

\echo 'CASE 3: expect ERROR 23503 and no orphan class.'
SAVEPOINT orphan_owner;
INSERT INTO classes(class_id, owner_id, class_name, join_code, join_policy, status)
VALUES (900001, 999999, 'Orphan', 'MANUAL_ORPHAN', 'OPEN', 'ACTIVE');
ROLLBACK TO SAVEPOINT orphan_owner;
SELECT count(*) AS orphan_rows FROM classes WHERE class_id = 900001;

\echo 'CASE 4a: expect ERROR 23514 for invalid system role.'
SAVEPOINT invalid_role;
INSERT INTO users(user_id, full_name, email, password_hash, system_role, status)
VALUES (900003, 'Bad role', 'manual-bad@test.local', 'test-only', 'ROOT', 'ACTIVE');
ROLLBACK TO SAVEPOINT invalid_role;

\echo 'CASE 4b: expect ERROR 23514 for negative question points.'
SAVEPOINT negative_points;
INSERT INTO quiz_questions(question_id, activity_id, question_text, points)
VALUES (900001, 999999, 'Negative points', -1);
ROLLBACK TO SAVEPOINT negative_points;
ROLLBACK;

\set ON_ERROR_STOP on
\echo 'Cleanup: expect manual_test_rows = 0. Inspect actual SQLStates above; exit 0 alone is NOT a PASS.'
SELECT count(*) AS manual_test_rows FROM users WHERE email IN ('manual-t01@test.local', 'manual-bad@test.local');
