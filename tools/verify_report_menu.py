"""Exercise all 20 console reports and compare results with raw local DB rows.

Run after build.ps1 and compiling tools/VerifySetup.java into bin/. Uses only
Python's standard library, the bundled JDBC driver, and the installed psql.
"""
from collections import Counter, defaultdict
from datetime import datetime, timedelta, timezone
from decimal import Decimal
from pathlib import Path
from urllib.parse import urlparse
import ast
import json
import os
import re
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
ARTIFACTS = ROOT / 'artifacts'
JAVA = [shutil.which('java') or 'java', '-Dfile.encoding=UTF-8',
        '-Dstdout.encoding=UTF-8', '-Dstderr.encoding=UTF-8', '-cp', 'bin;lib/*']
TEACHER = 'teacher01@assessment.test.local'
STUDENT = 'student0001@assessment.test.local'
ACTIVITY_REPORTS = {5, 6, 8, 9, 10, 11}
CLASS_REPORTS = {2, 3, 4, 7, 12, 16, 18, 19, 20}
PARAMETER = re.compile(r':(actor_id|class_id|activity_id)\b')
BLOCK = re.compile(
    r'SQL query:\n(.*?)\nParameters \(in \? order\): (\[[^\n]*\])'
    r'\n\nResults:\nReport: OK\n(.*?)(?=\nReports / SQL queries\n|\Z)', re.S)


def require(condition, message):
    if not condition:
        raise AssertionError(message)


def command(args, **kwargs):
    result = subprocess.run(args, cwd=ROOT, capture_output=True, encoding='utf-8',
                            timeout=90, **kwargs)
    require(result.returncode == 0, f'{Path(args[0]).name} failed: {result.stderr}')
    return result.stdout


def database_snapshot():
    properties = {}
    for line in (ROOT / 'config/application.properties').read_text(encoding='utf-8-sig').splitlines():
        if line.strip() and not line.lstrip().startswith(('#', '!')) and '=' in line:
            key, value = line.split('=', 1)
            properties[key.strip()] = value.strip()
    target = urlparse(os.environ.get('LEARNCLASS_DB_URL', properties['db.url']).removeprefix('jdbc:'))
    require(target.hostname in {'localhost', '127.0.0.1', '::1'}, 'Only a local DB may be checked.')
    env = os.environ.copy()
    env['PGPASSWORD'] = os.environ.get('LEARNCLASS_DB_PASSWORD', properties['db.password'])
    env['PGCLIENTENCODING'] = 'UTF8'
    env['PGTZ'] = 'UTC'
    env['PGOPTIONS'] = '-c default_transaction_read_only=on'
    tables = {
        'users': 'user_id,email,system_role,status',
        'classes': 'class_id,owner_id,status',
        'class_members': 'class_id,user_id,class_role,status',
        'activities': 'activity_id,class_id,type,status,deadline,max_score',
        'activity_recipients': 'recipient_id,activity_id,student_id',
        'submissions': 'submission_id,recipient_id,attempt_number,status,score,submitted_at',
        'documents': 'document_id,created_by',
        'class_documents': 'class_id,document_id',
    }
    parts = [f"'{table}',(SELECT coalesce(jsonb_agg(to_jsonb(raw)), '[]'::jsonb) "
             f'FROM (SELECT {columns} FROM {table}) raw)' for table, columns in tables.items()]
    sql = 'SELECT jsonb_build_object(' + ','.join(parts) + ');'
    psql = shutil.which('psql') or r'C:\Program Files\PostgreSQL\18\bin\psql.exe'
    output = command([psql, '-X', '-w', '-qAt', '-h', target.hostname,
                      '-p', str(target.port or 5432), '-d', target.path.lstrip('/'),
                      '-U', os.environ.get('LEARNCLASS_DB_USER', properties['db.user']),
                      '-v', 'ON_ERROR_STOP=1', '-c', sql], env=env)
    return json.loads(output, parse_float=Decimal)


def parse_rows(body):
    rows = []
    for index, text in re.findall(r'^Row (\d+): (.*)$', body, re.M):
        require(int(index) == len(rows) + 1, 'Console row numbering is not contiguous.')
        fields = list(re.finditer(r'(?:^|, )([a-z_][a-z_0-9]*)=', text))
        rows.append({field.group(1): text[field.end():fields[n+1].start() if n+1 < len(fields) else len(text)]
                     for n, field in enumerate(fields)})
    return rows


def main():
    ARTIFACTS.mkdir(exist_ok=True)
    started = datetime.now().astimezone()
    baseline = database_snapshot()
    transcript = []
    checks = []
    reports_checked = []
    summary_path = ARTIFACTS / 'report-menu-verification.md'
    try:
        functional = command(JAVA + ['learnclass.VerifySetup'])
        (ARTIFACTS / 'reports-functional-checks.txt').write_text(functional, encoding='utf-8')
        require('PASS: 38 functional checks' in functional, 'Existing functional checks did not all pass.')
        expected_counts = {int(option): int(count) for option, count in re.findall(
            r'SQL report (\d+) \w+ \(rows=(\d+)\)', functional)}
        scope_match = re.search(r'Report scopes: classId=(\d+); activityId=(\d+)', functional)
        require(scope_match is not None, 'No valid report scope was found.')
        class_id, activity_id = map(int, scope_match.groups())
        definitions = {int(number): (name, label) for number, name, label in re.findall(
            r'new Definition\((\d+),"([^"]+)","([^"]+)"',
            (ROOT / 'src/learnclass/ReportService.java').read_text(encoding='utf-8'))}
        catalogue = dict(re.findall(r'^-- name: (\w+)\n(.*?)^-- end\s*$',
                                   (ROOT / 'sql/03_queries.sql').read_text(encoding='utf-8'), re.M | re.S))
        users = {row['user_id']: row for row in baseline['users']}
        by_email = {row['email']: row for row in users.values()}
        classes = {row['class_id']: row for row in baseline['classes']}
        activities = {row['activity_id']: row for row in baseline['activities']}
        recipients = {row['recipient_id']: row for row in baseline['activity_recipients']}
        documents = {row['document_id']: row for row in baseline['documents']}
        teacher_id, student_id = by_email[TEACHER]['user_id'], by_email[STUDENT]['user_id']
        class_activities = {key: value for key, value in activities.items() if value['class_id'] == class_id}
        visible_activities = {key for key, value in class_activities.items() if value['status'] in {'PUBLISHED', 'CLOSED'}}
        assigned = [row for row in recipients.values() if row['activity_id'] == activity_id]
        submitted = [row for row in baseline['submissions']
                     if row['status'] in {'SUBMITTED', 'GRADED'} and row['submitted_at'] is not None]
        submissions_by_recipient = defaultdict(list)
        for row in submitted:
            submissions_by_recipient[row['recipient_id']].append(row)
        latest = {}
        for row in submitted:
            if row['status'] == 'GRADED' and row['score'] is not None:
                old = latest.get(row['recipient_id'])
                if old is None or (row['attempt_number'], row['submission_id']) > (old['attempt_number'], old['submission_id']):
                    latest[row['recipient_id']] = row
        activity_grades = [latest[row['recipient_id']] for row in assigned if row['recipient_id'] in latest]
        student_classes = {row['class_id'] for row in baseline['class_members']
                           if row['user_id'] == student_id and row['status'] == 'ACTIVE'
                           and classes[row['class_id']]['status'] == 'ACTIVE'}
        student_recipients = {key: row for key, row in recipients.items()
                              if row['student_id'] == student_id
                              and activities[row['activity_id']]['class_id'] in student_classes
                              and activities[row['activity_id']]['status'] in {'PUBLISHED', 'CLOSED'}}
        shared = [row for row in baseline['class_documents'] if row['class_id'] == class_id]
        class_submitted = [row for row in submitted
                           if recipients[row['recipient_id']]['activity_id'] in visible_activities]

        def console(email, choices):
            inputs = ['1', email, '123456'] + list(map(str, choices))
            output = command(JAVA + ['learnclass.Main'], input='\n'.join(inputs) + '\n')
            require('Login OK' in output and 'Goodbye' in output, f'Console session failed for {email}.')
            transcript.append(f'=== {email}; menu inputs: {list(choices)} ===\n{output}')
            return output

        def ids(rows, key):
            return {int(row[key]) for row in rows}

        def same_ids(rows, key, expected):
            require(ids(rows, key) == set(expected), f'Mismatched {key} values.')

        def average_matches(value, grades):
            if not grades:
                require(value == '(none)', 'Empty grades must have a NULL average.')
            else:
                expected = sum(Decimal(row['score']) for row in grades) / len(grades)
                require(abs(Decimal(value) - expected) < Decimal('0.000000000001'), 'Average grade differs from raw submissions.')

        outputs = {}
        for email, options in [(TEACHER, [n for n in range(1, 21) if n not in {13, 14, 15}]),
                               (STUDENT, [13, 14, 15])]:
            choices = [13]
            for option in options:
                choices.append(option)
                if option in ACTIVITY_REPORTS:
                    choices.append(activity_id)
                elif option in CLASS_REPORTS:
                    choices.append(class_id)
            output = console(email, choices + [0, 0])
            blocks = BLOCK.findall(output)
            require(len(blocks) == len(options) == output.count('Report: OK'), 'Unexpected number of successful report outputs.')
            for option, (sql, parameters, body) in zip(options, blocks):
                name, label = definitions[option]
                source_sql = catalogue[name].strip().removesuffix(';')
                actor_id = by_email[email]['user_id']
                values = {'actor_id': actor_id, 'class_id': class_id, 'activity_id': activity_id}
                require(sql == PARAMETER.sub('?', source_sql) + ';', f'Report {option}: displayed SQL differs from the catalogue.')
                require(ast.literal_eval(parameters) == [values[match.group(1)] for match in PARAMETER.finditer(source_sql)],
                        f'Report {option}: displayed JDBC parameter values/order are incorrect.')
                rows = parse_rows(body)
                require(len(rows) == expected_counts[option], f'Report {option}: console row count differs from the JDBC service.')
                outputs[option] = rows
                reports_checked.append({'option': option, 'name': label, 'rows': len(rows), 'account': email})

        # Independent expectations are calculated from raw table rows, rather
        # than executing the report SQL a second time.
        same_ids(outputs[1], 'class_id', [key for key, row in classes.items() if row['owner_id'] == teacher_id and row['status'] == 'ACTIVE'])
        same_ids(outputs[2], 'user_id', [row['user_id'] for row in baseline['class_members'] if row['class_id'] == class_id and row['status'] == 'ACTIVE'])
        same_ids(outputs[3], 'user_id', [row['user_id'] for row in baseline['class_members'] if row['class_id'] == class_id and row['status'] == 'PENDING' and users[row['user_id']]['status'] == 'ACTIVE' and users[row['user_id']]['system_role'] == 'STUDENT'])
        same_ids(outputs[4], 'activity_id', class_activities)
        same_ids(outputs[5], 'recipient_id', [row['recipient_id'] for row in assigned])
        same_ids(outputs[6], 'student_id', [row['student_id'] for row in assigned if not submissions_by_recipient[row['recipient_id']]])
        same_ids(outputs[7], 'submission_id', [row['submission_id'] for row in class_submitted if activities[recipients[row['recipient_id']]['activity_id']]['deadline'] is not None and datetime.fromisoformat(row['submitted_at']) > datetime.fromisoformat(activities[recipients[row['recipient_id']]['activity_id']]['deadline'])])
        submitted_students = sum(bool(submissions_by_recipient[row['recipient_id']]) for row in assigned)
        for key, expected in {'assigned_students': len(assigned), 'submitted_students': submitted_students, 'missing_students': len(assigned) - submitted_students}.items():
            require(int(outputs[8][0][key]) == expected, f'Report 8: incorrect {key}.')
        require(int(outputs[9][0]['graded_students']) == len(activity_grades), 'Report 9: incorrect graded count.')
        average_matches(outputs[9][0]['average'], activity_grades)
        same_ids(outputs[10], 'submission_id', [row['submission_id'] for row in activity_grades])
        bands = Counter('80-100%' if Decimal(row['score']) / activities[activity_id]['max_score'] >= Decimal('.8') else '50-<80%' if Decimal(row['score']) / activities[activity_id]['max_score'] >= Decimal('.5') else '<50%' for row in activity_grades)
        require({row['score_band']: int(row['students']) for row in outputs[11]} == dict(bands), 'Report 11: incorrect grade distribution.')
        same_ids(outputs[12], 'activity_id', visible_activities)
        for row in outputs[12]:
            grades = [grade for recipient, grade in latest.items() if recipients[recipient]['activity_id'] == int(row['activity_id'])]
            require(int(row['graded_students']) == len(grades), 'Report 12: incorrect graded count.')
            average_matches(row['average'], grades)
        same_ids(outputs[13], 'submission_id', [row['submission_id'] for row in submitted if row['recipient_id'] in student_recipients])
        same_ids(outputs[14], 'submission_id', [row['submission_id'] for recipient, row in latest.items() if recipient in student_recipients])
        same_ids(outputs[15], 'recipient_id', student_recipients)
        for row in outputs[15]:
            require(int(row['submitted_attempts']) == len(submissions_by_recipient[int(row['recipient_id'])]), 'Report 15: incorrect attempt count.')
        same_ids(outputs[16], 'document_id', [row['document_id'] for row in shared])
        same_ids(outputs[17], 'document_id', [key for key, row in documents.items() if row['created_by'] == teacher_id])
        creators = Counter(documents[row['document_id']]['created_by'] for row in shared)
        require({int(row['user_id']): int(row['shared_documents']) for row in outputs[18]} == {key: value for key, value in creators.items() if value >= 2}, 'Report 18: incorrect shared-document counts.')
        assigned_activities = {row['activity_id'] for row in recipients.values()}
        same_ids(outputs[19], 'activity_id', set(class_activities) - assigned_activities)
        daily = Counter((datetime.fromisoformat(row['submitted_at']).astimezone(timezone(timedelta(hours=7))).date().isoformat(), row['status']) for row in class_submitted)
        require({(row['submitted_day'], row['status']): int(row['attempts']) for row in outputs[20]} == dict(daily), 'Report 20: incorrect Vietnam-time daily counts.')
        checks.append('All 20 report results match independent calculations from raw database rows.')
        checks.append('All 20 reports print the exact parameterized SQL, bound parameter values in order, then results.')
        print('PASS: 20/20 reports; SQL display, JDBC parameters, row counts and result calculations.')

        def edge(label, email, choices, required, sql_count=0):
            output = console(email, choices)
            for text in required:
                require(text in output, f'{label}: expected message missing: {text}')
            require(output.count('SQL query:\n') == sql_count, f'{label}: unexpected SQL disclosure/count.')
            checks.append(label)
            return output

        edge('Invalid menu choices recover normally.', TEACHER, [13, 'abc', 99, 0, 0], ['Invalid report choice'])
        edge('Non-numeric, overflowing, zero and negative Class IDs are handled.', TEACHER,
             [13, 4, 'abc', 4, '9223372036854775808', 4, 0, 4, -1, 0, 0], ['Invalid report ID', 'Report: INVALID'])
        edge('Nonexistent Class/Activity IDs are handled; a valid report still works afterward.', TEACHER,
             [13, 4, 9223372036854775807, 8, 9223372036854775807, 1, 0, 0], ['Class not found', 'Activity not found', 'Report: OK'], 1)
        denied = edge('A Teacher cannot read another Teacher\'s class/grade reports.', 'teacher02@assessment.test.local',
                      [13, 4, class_id, 9, activity_id, 12, class_id, 0, 0], ['Report: DENIED'])
        require(denied.count('Report: DENIED') == 3, 'Other-Teacher access was not denied consistently.')
        denied = edge('Student grade-report access is denied.', STUDENT, [13, 9, 10, 11, 12, 0, 0], ['Report: DENIED'])
        require(denied.count('Report: DENIED') == 4, 'Student grade access was not denied consistently.')
        denied = edge('Student-only reports reject a Teacher account.', TEACHER, [13, 13, 14, 15, 0, 0], ['Report: DENIED'])
        require(denied.count('Report: DENIED') == 3, 'Teacher personal-report access was not denied consistently.')
        coowners = [row for row in baseline['class_members'] if row['class_id'] == class_id and row['status'] == 'ACTIVE'
                    and row['class_role'] == 'CO_OWNER' and users[row['user_id']]['status'] == 'ACTIVE'
                    and not any(document['created_by'] == row['user_id'] for document in documents.values())]
        require(bool(coowners), 'No active Co-owner without documents exists for the empty-result test.')
        coowner_email = users[coowners[0]['user_id']]['email']
        coowner_output = edge('Co-owner can read class data, cannot see drafts/grades; an empty report still prints SQL.',
                              coowner_email, [13, 4, class_id, 16, class_id, 17, 9, 10, 11, 12, 0, 0],
                              ['No matching rows.', 'Report: DENIED'], 3)
        coowner_blocks = BLOCK.findall(coowner_output)
        same_ids(parse_rows(coowner_blocks[0][2]), 'activity_id', visible_activities)
        require(coowner_output.count('Report: DENIED') == 4, 'Co-owner grade access was not denied consistently.')
        require(not parse_rows(coowner_blocks[2][2]), 'Expected a valid empty document report.')
        ordinary = next(row for row in baseline['class_members'] if row['class_id'] == class_id and row['status'] == 'ACTIVE'
                        and row['class_role'] == 'MEMBER' and users[row['user_id']]['status'] == 'ACTIVE')
        edge('Ordinary Student can read class documents but cannot read management reports.', users[ordinary['user_id']]['email'],
             [13, 16, class_id, 4, class_id, 0, 0], ['Report: OK', 'Report: DENIED'], 1)
        draft = next(row['activity_id'] for row in class_activities.values() if row['status'] == 'DRAFT')
        edge('Activity report rejects a draft activity.', TEACHER, [13, 8, draft, 0, 0], ['PUBLISHED/CLOSED'])
        disabled = next(row for row in classes.values() if row['status'] == 'DISABLED' and users[row['owner_id']]['email'].endswith('@assessment.test.local'))
        edge('Disabled class is rejected even for its Owner.', users[disabled['owner_id']]['email'],
             [13, 4, disabled['class_id'], 0, 0], ['This class is disabled.'])
        edge('Current session menu retains its output.', TEACHER, [2, 0], ['Current: userId='])
        anonymous = command(JAVA + ['learnclass.Main'], input='13\n0\n')
        require('Reports: DENIED' in anonymous and 'SQL query:' not in anonymous, 'Anonymous access was not denied.')
        transcript.append('=== Anonymous report access ===\n' + anonymous)
        checks.append('Anonymous report access is denied.')
        after = database_snapshot()
        require(all(Counter(json.dumps(row, sort_keys=True, default=str) for row in baseline[table]) ==
                    Counter(json.dumps(row, sort_keys=True, default=str) for row in after[table])
                    for table in baseline), 'Database contents changed during verification.')
        checks.append('Raw rows in all 8 report-related tables are unchanged after testing.')
        lines = ['# Kiểm thử toàn bộ menu 13', '', '**Kết quả: PASS — 20/20 báo cáo.**', '',
                 f'- Thời điểm: {started.isoformat(timespec="seconds")}',
                 f'- Class ID: {class_id}; Activity ID: {activity_id}.',
                 '- Đã đạt 38 kiểm tra chức năng có sẵn.',
                 '- Đối chiếu kết quả với dữ liệu bảng gốc, không chạy lại cùng câu SQL để làm đáp án.', '',
                 '| Mục | Báo cáo | Số dòng | Kết quả |', '|---|---|---:|---|']
        for item in sorted(reports_checked, key=lambda row: row['option']):
            lines.append(f"| {item['option']} | {item['name']} | {item['rows']} | PASS |")
        lines += ['', '## Các kiểm tra bổ sung', ''] + [f'- PASS: {check}' for check in checks]
        lines += ['', 'Mục 13–15 dùng tài khoản sinh viên; các mục chính còn lại dùng Teacher Owner.',
                  'Đã kiểm tra thêm Co-owner, thành viên thường, người chưa đăng nhập và Teacher khác lớp.',
                  'Không thay đổi dữ liệu nghiệp vụ hoặc cấu hình chương trình.', '']
        summary_path.write_text('\n'.join(lines), encoding='utf-8')
        print(f'PASS: {len(checks)} grouped checks, including negative paths, empty results and unchanged database rows.')
        print('Summary: artifacts/report-menu-verification.md')
    except Exception as error:
        summary_path.write_text(f'# Report verification failed\n\n{type(error).__name__}: {error}\n', encoding='utf-8')
        raise
    finally:
        (ARTIFACTS / 'report-menu-terminal.txt').write_text('\n\n'.join(transcript), encoding='utf-8')


if __name__ == '__main__':
    if hasattr(sys.stdout, 'reconfigure'):
        sys.stdout.reconfigure(encoding='utf-8')
    main()
