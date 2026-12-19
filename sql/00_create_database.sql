-- Run with psql, connected to a maintenance database as a DB administrator.
-- Parameters: -v db_name=learnclass_test -v app_user=learnclass_test_runner
-- Set LEARNCLASS_BOOTSTRAP_PASSWORD in the local process, never in this file.
-- This file creates NEW objects only. Existing database/role => stop.
\set ON_ERROR_STOP on
\set ECHO none

\if :{?db_name}
\else
    \echo 'Missing -v db_name=...'
    \quit 2
\endif
\if :{?app_user}
\else
    \echo 'Missing -v app_user=...'
    \quit 2
\endif
\getenv app_password LEARNCLASS_BOOTSTRAP_PASSWORD
\if :{?app_password}
\else
    \echo 'Set LEARNCLASS_BOOTSTRAP_PASSWORD in your local terminal first.'
    \quit 2
\endif

SELECT :'db_name' ~ '^[a-z][a-z0-9_]{0,62}$'
   AND :'app_user' ~ '^[a-z][a-z0-9_]{0,62}$'
   AND length(:'app_password') >= 12 AS valid_inputs \gset
\if :valid_inputs
\else
    \echo 'Use lowercase SQL names (max 63 characters) and a password of at least 12 characters.'
    \quit 2
\endif

SELECT EXISTS (SELECT FROM pg_database WHERE datname = :'db_name')
    OR EXISTS (SELECT FROM pg_roles WHERE rolname = :'app_user') AS object_exists \gset
\if :object_exists
    \echo 'STOP: database or role already exists. Nothing was dropped or altered.'
    \quit 2
\endif

-- format(%I/%L) quotes identifiers/password correctly; no password is echoed.
SELECT format('CREATE ROLE %I LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION PASSWORD %L',
              :'app_user', :'app_password') \gexec
-- CREATE DATABASE is deliberately outside BEGIN/COMMIT.
SELECT format('CREATE DATABASE %I OWNER %I TEMPLATE template0 ENCODING %L',
              :'db_name', :'app_user', 'UTF8') \gexec
SELECT format('REVOKE ALL ON DATABASE %I FROM PUBLIC', :'db_name') \gexec
SELECT format('GRANT CONNECT, TEMPORARY ON DATABASE %I TO %I', :'db_name', :'app_user') \gexec
\unset app_password
\echo 'Created a new database and a non-superuser login. Run 01_schema.sql in that database next.'
