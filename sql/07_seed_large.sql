-- Assessment dataset. Run once, after 01_schema.sql and 02_seed.sql.
-- All additions use the assessment namespace; existing demo data is preserved.
-- The public demo password is 123456 (PBKDF2 hash from the original seed).
BEGIN;
SET LOCAL search_path TO public, pg_catalog;
SELECT pg_advisory_xact_lock(7012026);

DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM users WHERE email LIKE '%@assessment.test.local')
       OR EXISTS (SELECT 1 FROM classes WHERE join_code ~ '^LC[0-9]{4}$') THEN
        RAISE EXCEPTION 'Assessment dataset already exists or namespace is occupied. No data was deleted.';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM users WHERE email='member@test.local') THEN
        RAISE EXCEPTION 'Run the original seed first.';
    END IF;
END $$;

-- 12 teachers and 1,200 students. Shared public demo credential, no plaintext column.
INSERT INTO users(full_name,email,password_hash,system_role,status)
SELECT (ARRAY['Nguyễn','Trần','Lê','Phạm','Hoàng','Vũ'])[(n-1)%6+1] || ' ' ||
       (ARRAY['Minh','Thanh','Anh','Hải','Ngọc','Tuấn'])[((n-1)/6)%6+1] || ' ' ||
       (ARRAY['An','Bình','Châu','Dũng','Giang','Hà','Khánh','Linh','Nam','Phúc'])[((n-1)/36)%10+1] || ' ' || lpad(n::text,4,'0'),
       'student' || lpad(n::text,4,'0') || '@assessment.test.local',
       'pbkdf2_sha256$210000$LX8aTHL0RsydCCBxHXRScA==$wD5pmg/UHoOnKxKCmSM2rfkpovZvvL1U+MnCS9CE/EM=',
       'STUDENT', CASE WHEN n%100=0 THEN 'BLOCKED' ELSE 'ACTIVE' END
FROM generate_series(1,1200) AS n;

INSERT INTO users(full_name,email,password_hash,system_role,status)
SELECT 'Giảng viên ' || (ARRAY['An','Bình','Châu','Dũng','Hà','Hải','Linh','Minh','Nam','Phúc','Thanh','Trang'])[n],
       'teacher' || lpad(n::text,2,'0') || '@assessment.test.local',
       'pbkdf2_sha256$210000$LX8aTHL0RsydCCBxHXRScA==$wD5pmg/UHoOnKxKCmSM2rfkpovZvvL1U+MnCS9CE/EM=',
       'TEACHER','ACTIVE'
FROM generate_series(1,12) AS n;

CREATE TEMP TABLE assessment_students ON COMMIT DROP AS
SELECT user_id, substring(email FROM 8 FOR 4)::int AS n, status
FROM users WHERE email ~ '^student[0-9]{4}@assessment\.test\.local$';
CREATE TEMP TABLE assessment_teachers ON COMMIT DROP AS
SELECT user_id, substring(email FROM 8 FOR 2)::int AS n
FROM users WHERE email ~ '^teacher[0-9]{2}@assessment\.test\.local$';

INSERT INTO classes(owner_id,class_name,description,join_code,join_policy,status)
SELECT t.user_id, (ARRAY['Cơ sở dữ liệu','Lập trình Java','Mạng máy tính','Cấu trúc dữ liệu','Phân tích dữ liệu','Hệ điều hành'])[(g.n-1)%6+1]
       || ' - Nhóm ' || lpad(g.n::text,2,'0'), 'Lớp thực hành học kỳ, dữ liệu minh họa',
       'LC' || lpad(g.n::text,4,'0'), CASE WHEN g.n%3=0 THEN 'OPEN' ELSE 'APPROVAL' END,
       CASE WHEN g.n=30 THEN 'DISABLED' ELSE 'ACTIVE' END
FROM generate_series(1,30) AS g(n) JOIN assessment_teachers t ON t.n=(g.n-1)%12+1;

CREATE TEMP TABLE assessment_classes ON COMMIT DROP AS
SELECT class_id,owner_id,substring(join_code FROM 3)::int AS n,status
FROM classes WHERE join_code ~ '^LC[0-9]{4}$';

-- Each student has two distinct classes. Only active users can be co-owners.
INSERT INTO class_members(class_id,user_id,class_role,status,requested_at,joined_at)
SELECT c.class_id,s.user_id,
       CASE WHEN s.status='ACTIVE' AND c.status='ACTIVE' AND s.n%29=1 AND slot=0 THEN 'CO_OWNER' ELSE 'MEMBER' END,
       CASE WHEN s.status='BLOCKED' THEN 'BLOCKED' WHEN s.n%29=1 AND slot=0 THEN 'ACTIVE'
            WHEN (s.n+slot)%23=0 THEN 'PENDING' WHEN (s.n+slot)%37=0 THEN 'REJECTED'
            WHEN (s.n+slot)%41=0 THEN 'LEFT' ELSE 'ACTIVE' END,
       TIMESTAMPTZ '2026-09-01 08:00+07' + (s.n%14)*interval '1 day',
       CASE WHEN s.status='BLOCKED' OR ((s.n%29<>1 OR slot<>0) AND ((s.n+slot)%23=0 OR (s.n+slot)%37=0)) THEN NULL
            ELSE TIMESTAMPTZ '2026-09-02 08:00+07' + (s.n%14)*interval '1 day' END
FROM assessment_students s CROSS JOIN generate_series(0,1) AS slot
JOIN assessment_classes c ON c.n=((s.n-1)+slot*13)%30+1;

-- 10 activities per class, including draft, published and closed items.
INSERT INTO activities(class_id,title,description,type,deadline,max_score,status)
SELECT c.class_id, (CASE WHEN k IN (3,6,9) THEN 'Quiz ' ELSE 'Assignment ' END)||k||' - LC'||lpad(c.n::text,4,'0'),
       'Bài học và đánh giá theo chủ đề tuần '||k,
       CASE WHEN k IN (3,6,9) THEN 'QUIZ' ELSE 'ASSIGNMENT' END,
       TIMESTAMPTZ '2026-09-20 23:59+07'+k*interval '7 days',10,
       CASE WHEN k=10 THEN 'DRAFT' WHEN k<=3 THEN 'CLOSED' ELSE 'PUBLISHED' END
FROM assessment_classes c CROSS JOIN generate_series(1,10) AS k;

CREATE TEMP TABLE assessment_activities ON COMMIT DROP AS
SELECT a.activity_id,a.class_id,a.type,a.deadline,a.status,c.n AS class_n,c.status AS class_status,
       substring(a.title FROM '^[^ ]+ ([0-9]+)')::int AS k
FROM activities a JOIN assessment_classes c USING(class_id);

-- Five questions per Quiz, with genuine question text and exactly one correct option.
INSERT INTO quiz_questions(activity_id,question_text,points)
SELECT a.activity_id, (ARRAY['Khóa chính có mục đích gì?','Khóa ngoại bảo đảm điều gì?','JOIN dùng để làm gì?','GROUP BY dùng để làm gì?','ROLLBACK có tác dụng gì?'])[q],2
FROM assessment_activities a CROSS JOIN generate_series(1,5) AS q WHERE a.type='QUIZ'
ORDER BY a.activity_id,q;

CREATE TEMP TABLE assessment_questions ON COMMIT DROP AS
SELECT q.question_id,q.activity_id,row_number() OVER(PARTITION BY q.activity_id ORDER BY q.question_id)::int AS q
FROM quiz_questions q JOIN assessment_activities a USING(activity_id);

INSERT INTO quiz_options(question_id,option_text,is_correct)
SELECT q.question_id, (ARRAY[
    'Định danh duy nhất dòng','Sắp xếp dữ liệu','Xóa bảng','Đổi tên cột',
    'Toàn vẹn tham chiếu','Mã hóa mật khẩu','Tính tổng','Đổi kiểu dữ liệu',
    'Kết hợp dữ liệu từ bảng','Tạo tài khoản','Sao lưu file','Xóa database',
    'Gom nhóm bản ghi','Đổi mật khẩu','Tạo khóa ngoại','Mở kết nối',
    'Hủy thay đổi chưa commit','Tạo chỉ mục','Tạo bảng','Cấp quyền'
])[(q.q-1)*4+o],o=1
FROM assessment_questions q CROSS JOIN generate_series(1,4) AS o
ORDER BY q.question_id,o;

CREATE TEMP TABLE assessment_options ON COMMIT DROP AS
SELECT o.option_id,o.question_id,row_number() OVER(PARTITION BY o.question_id ORDER BY o.option_id)::int AS o
FROM quiz_options o JOIN assessment_questions q USING(question_id);

-- Published/closed tasks assigned only to active student memberships in active classes.
INSERT INTO activity_recipients(activity_id,student_id,assigned_at)
SELECT a.activity_id,s.user_id,a.deadline-interval '6 days'
FROM assessment_activities a JOIN class_members m USING(class_id)
JOIN assessment_students s ON s.user_id=m.user_id
WHERE a.class_status='ACTIVE' AND a.status<>'DRAFT' AND m.status='ACTIVE' AND s.status='ACTIVE';

CREATE TEMP TABLE assessment_recipients ON COMMIT DROP AS
SELECT r.recipient_id,r.student_id,a.*,s.n AS student_n
FROM activity_recipients r JOIN assessment_activities a USING(activity_id)
JOIN assessment_students s ON s.user_id=r.student_id;

-- Vary submission status, timing, grade and number of attempts deterministically.
CREATE TEMP TABLE assessment_attempts ON COMMIT DROP AS
SELECT r.*,attempt,
       CASE WHEN r.type='QUIZ' THEN 'GRADED' WHEN (r.student_n+r.k+attempt)%5=0 THEN 'SUBMITTED' ELSE 'GRADED' END AS result_status,
       r.deadline + CASE WHEN (r.student_n+r.k)%6=0 THEN interval '12 hours' ELSE -interval '1 day' END + (attempt-1)*interval '15 minutes' AS submitted_time
FROM assessment_recipients r CROSS JOIN generate_series(1,2) AS attempt
WHERE (r.student_n+r.k)%7<>0 AND (attempt=1 OR ((r.student_n+r.k)%11=0 AND r.status='PUBLISHED'));

INSERT INTO submissions(recipient_id,attempt_number,content,file_url,started_at,submitted_at,score,feedback,status)
SELECT recipient_id,attempt,CASE WHEN type='ASSIGNMENT' THEN 'Bài làm tuần '||k||', lần '||attempt END,
       CASE WHEN type='ASSIGNMENT' THEN 'demo://assessment/student-'||student_n||'/week-'||k||'/attempt-'||attempt||'.pdf' END,
       submitted_time-interval '30 minutes',submitted_time,
       CASE WHEN type='ASSIGNMENT' AND result_status='GRADED' THEN (4+(student_n+k+attempt)%7)::numeric END,
       CASE WHEN type='ASSIGNMENT' AND result_status='GRADED' THEN 'Đã chấm bài thực hành' END,
       result_status
FROM assessment_attempts;

-- Quiz results derive from actual selected options (2 points per correct answer).
INSERT INTO quiz_answers(submission_id,question_id,option_id)
SELECT sub.submission_id,q.question_id,o.option_id
FROM assessment_attempts a JOIN submissions sub ON sub.recipient_id=a.recipient_id AND sub.attempt_number=a.attempt
JOIN assessment_questions q ON q.activity_id=a.activity_id
JOIN assessment_options o ON o.question_id=q.question_id AND o.o=CASE WHEN (a.student_n+a.k+q.q+a.attempt)%5=0 THEN 2 ELSE 1 END
WHERE a.type='QUIZ';

UPDATE submissions sub SET score=calculated.score,feedback='Tự chấm Quiz'
FROM (SELECT qa.submission_id,sum(CASE WHEN o.is_correct THEN q.points ELSE 0 END) AS score
      FROM quiz_answers qa JOIN assessment_questions qmap USING(question_id)
      JOIN quiz_questions q USING(question_id) JOIN quiz_options o ON o.option_id=qa.option_id
      GROUP BY qa.submission_id) calculated
WHERE sub.submission_id=calculated.submission_id;

-- Each teacher creates resources; share to their own active classes.
INSERT INTO documents(created_by,title,file_url,created_at)
SELECT t.user_id,'Học liệu '||k||' - GV '||t.n,'demo://assessment/teacher-'||t.n||'/resource-'||k||'.pdf',
       TIMESTAMPTZ '2026-09-01 09:00+07'+k*interval '1 day'
FROM assessment_teachers t CROSS JOIN generate_series(1,4) AS k;

INSERT INTO class_documents(class_id,document_id,shared_at)
SELECT c.class_id,d.document_id,d.created_at+interval '1 day'
FROM assessment_classes c JOIN documents d ON d.created_by=c.owner_id AND d.file_url LIKE 'demo://assessment/%'
WHERE c.status='ACTIVE';

-- Assert the seed is complete before committing.
DO $$ BEGIN
    IF (SELECT count(*) FROM assessment_students)<>1200 OR (SELECT count(*) FROM assessment_teachers)<>12
       OR (SELECT count(*) FROM assessment_classes)<>30 OR (SELECT count(*) FROM assessment_activities)<>300
       OR (SELECT count(*) FROM assessment_recipients)<5000 THEN
        RAISE EXCEPTION 'Assessment seed is incomplete';
    END IF;
END $$;
COMMIT;
