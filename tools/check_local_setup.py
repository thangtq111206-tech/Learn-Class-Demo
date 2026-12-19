"""Inspect the configured local DB with psql without printing its password."""
from pathlib import Path
import os
import re
import subprocess
import sys
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[1]
properties = {}
for line in (ROOT / 'config/application.properties').read_text(encoding='utf-8-sig').splitlines():
    if line.strip() and not line.lstrip().startswith(('#', '!')) and '=' in line:
        key, value = line.split('=', 1)
        properties[key.strip()] = value.strip()

url = os.environ.get('LEARNCLASS_DB_URL', properties['db.url'])
target = urlparse(url.removeprefix('jdbc:'))
if target.hostname not in ('localhost', '127.0.0.1', '::1'):
    raise SystemExit('This helper only checks a local PostgreSQL server.')
env = os.environ.copy()
env['PGPASSWORD'] = os.environ.get('LEARNCLASS_DB_PASSWORD', properties['db.password'])
env['PGCLIENTENCODING'] = 'UTF8'
psql = Path(r'C:\Program Files\PostgreSQL\18\bin\psql.exe')
base = [str(psql), '-X', '-w', '-h', target.hostname, '-p', str(target.port or 5432),
        '-U', os.environ.get('LEARNCLASS_DB_USER', properties['db.user']),
        '-d', target.path.lstrip('/'), '-v', 'ON_ERROR_STOP=1', '-P', 'pager=off']

if len(sys.argv) > 1:
    sql_path = (ROOT / sys.argv[1]).resolve()
    if not sql_path.is_relative_to(ROOT / 'sql'):
        raise SystemExit('Choose an SQL file inside this project sql/ directory.')
    command = base + ['-f', str(sql_path)]
else:
    command = base + ['-c', '''SELECT current_database(), current_user,
        current_setting('server_version') AS server_version;
        SELECT rolsuper, rolcreatedb, rolcreaterole FROM pg_roles WHERE rolname=current_user;
        SELECT count(*) AS business_tables FROM information_schema.tables
        WHERE table_schema='public' AND table_type='BASE TABLE';''']
result = subprocess.run(command, cwd=ROOT, env=env, encoding='utf-8', errors='replace')
raise SystemExit(result.returncode)
