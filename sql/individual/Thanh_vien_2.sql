-- LEARNCLASS | THÀNH VIÊN 2 | Assignment, giao bài, nộp bài và điểm
-- Họ tên/MSSV: Thành viên 2 (điền thông tin thật trước khi nộp).
-- Nguồn: learnclass_demo_test sau khi nạp 01_schema, 02_seed, 07_seed_large.
-- Chạy từng khối trong pgAdmin; câu 19 cần DB admin, câu 20 chạy Terminal.
-- Khối có ROLLBACK dùng để luyện tập nhiều lần. Chụp kết quả trước khi hoàn tất khối.

-- CÂU 01 | CB | SELECT
-- Yêu cầu: Liệt kê 20 Assignment đã phát hành có hạn nộp, hạn gần nhất đứng đầu.
SELECT activity_id, title, deadline, max_score
FROM activities
WHERE type = 'ASSIGNMENT' AND status = 'PUBLISHED' AND deadline IS NOT NULL
ORDER BY deadline, activity_id
LIMIT 20;

-- CÂU 02 | CB | SELECT, JOIN
-- Yêu cầu: Xem sinh viên đã được giao Assignment 201 và thời điểm nhận bài.
SELECT r.recipient_id, u.user_id, u.full_name, a.title, r.assigned_at
FROM activity_recipients r
JOIN users u ON u.user_id = r.student_id
JOIN activities a ON a.activity_id = r.activity_id
WHERE a.activity_id = 201 AND a.type = 'ASSIGNMENT'
ORDER BY u.user_id;

-- CÂU 03 | CB | SELECT, JOIN
-- Yêu cầu: Xem lịch sử điểm Assignment đã chấm của sinh viên 5.
SELECT a.title, s.attempt_number, s.submitted_at, s.score, s.feedback
FROM submissions s
JOIN activity_recipients r ON r.recipient_id = s.recipient_id
JOIN activities a ON a.activity_id = r.activity_id
WHERE r.student_id = 5 AND a.type = 'ASSIGNMENT' AND s.status = 'GRADED'
ORDER BY s.submitted_at DESC;

-- CÂU 04 | CB | SELECT, GROUP BY
-- Yêu cầu: Đếm số lượt nộp Assignment theo từng trạng thái xử lý.
SELECT s.status, COUNT(*) AS submission_count
FROM submissions s
JOIN activity_recipients r ON r.recipient_id = s.recipient_id
JOIN activities a ON a.activity_id = r.activity_id
WHERE a.type = 'ASSIGNMENT'
GROUP BY s.status
ORDER BY s.status;

-- CÂU 05 | CB | SELECT, GROUP BY, HAVING
-- Yêu cầu: Tính điểm trung bình theo tất cả lượt Assignment đã chấm,
-- chỉ lấy bài tập có ít nhất 10 lượt đã chấm.
SELECT a.activity_id, a.title, COUNT(*) AS graded_attempts,
       ROUND(AVG(s.score), 2) AS average_score
FROM activities a
JOIN activity_recipients r ON r.activity_id = a.activity_id
JOIN submissions s ON s.recipient_id = r.recipient_id
WHERE a.type = 'ASSIGNMENT' AND s.status = 'GRADED'
GROUP BY a.activity_id, a.title
HAVING COUNT(*) >= 10
ORDER BY average_score DESC, a.activity_id;

-- CÂU 06 | CB | SELECT, JOIN
-- Yêu cầu: Liệt kê 20 lượt Assignment nộp muộn nhất, kèm số giờ trễ.
SELECT a.title, u.full_name, s.submitted_at, a.deadline,
       ROUND(EXTRACT(EPOCH FROM (s.submitted_at - a.deadline)) / 3600, 2) AS late_hours
FROM submissions s
JOIN activity_recipients r ON r.recipient_id = s.recipient_id
JOIN activities a ON a.activity_id = r.activity_id
JOIN users u ON u.user_id = r.student_id
WHERE a.type = 'ASSIGNMENT' AND s.submitted_at > a.deadline
ORDER BY late_hours DESC, s.submission_id
LIMIT 20;

-- CÂU 07 | CB | SELECT, GROUP BY
-- Yêu cầu: Đếm Assignment của từng lớp, bao gồm lớp không có Assignment.
SELECT c.class_id, c.class_name, COUNT(a.activity_id) AS assignment_count
FROM classes c
LEFT JOIN activities a ON a.class_id = c.class_id AND a.type = 'ASSIGNMENT'
GROUP BY c.class_id, c.class_name
ORDER BY assignment_count DESC, c.class_id;

-- CÂU 08 | CB | INSERT
-- Yêu cầu: Tạo một Assignment nháp (chưa giao bài) ở lớp 101, thang điểm 10.
BEGIN;
INSERT INTO activities(class_id, title, description, type, deadline, max_score, status)
VALUES (101, 'TV2 luyện INSERT', 'Assignment mới', 'ASSIGNMENT', NULL, 10, 'DRAFT')
RETURNING activity_id, class_id, title, max_score, status;
ROLLBACK;

-- CÂU 09 | CB | UPDATE
-- Yêu cầu: Sửa hạn nộp của Assignment nháp 202 sang cuối ngày 20/01/2030.
BEGIN;
UPDATE activities SET deadline = TIMESTAMPTZ '2030-01-20 23:59:00+07'
WHERE activity_id = 202 AND type = 'ASSIGNMENT' AND status = 'DRAFT'
RETURNING activity_id, title, deadline;
ROLLBACK;

-- CÂU 10 | CB | DELETE
-- Yêu cầu: Xóa Assignment nháp 202 (bài nháp seed chưa được giao).
BEGIN;
DELETE FROM activities WHERE activity_id = 202 AND type = 'ASSIGNMENT' AND status = 'DRAFT'
RETURNING activity_id, title, status;
ROLLBACK;

-- CÂU 11 | NC | Truy vấn lồng
-- Yêu cầu: Tìm sinh viên đã nhận Assignment 201 nhưng chưa có lượt nộp hoàn tất.
SELECT u.user_id, u.full_name, r.recipient_id
FROM activity_recipients r
JOIN users u ON u.user_id = r.student_id
WHERE r.activity_id = 201
  AND NOT EXISTS (
      SELECT 1 FROM submissions s
      WHERE s.recipient_id = r.recipient_id
        AND s.status IN ('SUBMITTED', 'GRADED') AND s.submitted_at IS NOT NULL
  )
ORDER BY u.user_id;

-- CÂU 12 | NC | CTE (WITH)
-- Yêu cầu: Lấy lượt đã chấm mới nhất của mỗi người nhận Assignment,
-- sau đó tính điểm trung bình theo bài, tránh đếm trùng người nộp nhiều lần.
WITH latest_graded AS (
    SELECT recipient_id, MAX(attempt_number) AS last_attempt
    FROM submissions
    WHERE status = 'GRADED' AND score IS NOT NULL
    GROUP BY recipient_id
)
SELECT a.activity_id, a.title, COUNT(*) AS graded_students,
       ROUND(AVG(s.score), 2) AS average_score
FROM activities a
JOIN activity_recipients r ON r.activity_id = a.activity_id
JOIN latest_graded l ON l.recipient_id = r.recipient_id
JOIN submissions s ON s.recipient_id = l.recipient_id AND s.attempt_number = l.last_attempt
WHERE a.type = 'ASSIGNMENT'
GROUP BY a.activity_id, a.title
ORDER BY a.activity_id;

-- CÂU 13 | NC | View
-- Yêu cầu: Tạo view tổng hợp số lượt Assignment đã nộp và đã chấm theo lớp.
BEGIN;
CREATE OR REPLACE VIEW tv2_assignment_summary AS
SELECT c.class_id, c.class_name,
       COUNT(s.submission_id) FILTER (WHERE s.submitted_at IS NOT NULL AND s.status IN ('SUBMITTED','GRADED')) AS submitted_attempts,
       COUNT(s.submission_id) FILTER (WHERE s.status = 'GRADED') AS graded_attempts
FROM classes c
LEFT JOIN activities a ON a.class_id = c.class_id AND a.type = 'ASSIGNMENT'
LEFT JOIN activity_recipients r ON r.activity_id = a.activity_id
LEFT JOIN submissions s ON s.recipient_id = r.recipient_id
GROUP BY c.class_id, c.class_name;

SELECT * FROM tv2_assignment_summary ORDER BY submitted_attempts DESC, class_id;
ROLLBACK;

-- CÂU 14 | NC | Index
-- Yêu cầu: Tạo chỉ mục cho truy vấn tìm bài đã chấm theo một khoảng thời gian.
-- So sánh EXPLAIN trước/sau và kiểm tra pg_indexes.
BEGIN;
EXPLAIN SELECT submission_id, submitted_at, score FROM submissions
WHERE status = 'GRADED' AND submitted_at >= '2026-10-01' AND submitted_at < '2026-10-15';

CREATE INDEX tv2_idx_submission_status_time ON submissions(status, submitted_at);

SELECT indexname, indexdef FROM pg_indexes
WHERE schemaname = 'public' AND indexname = 'tv2_idx_submission_status_time';

EXPLAIN SELECT submission_id, submitted_at, score FROM submissions
WHERE status = 'GRADED' AND submitted_at >= '2026-10-01' AND submitted_at < '2026-10-15';

SELECT COUNT(*) AS graded_october_attempts FROM submissions
WHERE status = 'GRADED' AND submitted_at >= '2026-10-01' AND submitted_at < '2026-10-15';
ROLLBACK;

-- CÂU 15 | NC | Function
-- Yêu cầu: Viết hàm nhận mã Assignment và trả về số lượt đã nộp muộn.
BEGIN;
CREATE OR REPLACE FUNCTION tv2_count_late_attempts(p_activity_id bigint)
RETURNS bigint LANGUAGE sql STABLE AS $$
    SELECT COUNT(*) FROM submissions s
    JOIN activity_recipients r ON r.recipient_id = s.recipient_id
    JOIN activities a ON a.activity_id = r.activity_id
    WHERE a.activity_id = p_activity_id AND a.type = 'ASSIGNMENT'
      AND s.status IN ('SUBMITTED', 'GRADED') AND s.submitted_at > a.deadline;
$$;

SELECT tv2_count_late_attempts(203) AS late_attempts_activity_203;
ROLLBACK;

-- CÂU 16 | NC | Procedure
-- Yêu cầu: Viết thủ tục cập nhật điểm và phản hồi một lượt Assignment đã nộp,
-- điểm phải từ 0 đến max_score của bài.
BEGIN;
CREATE OR REPLACE PROCEDURE tv2_grade_assignment(p_submission_id bigint, p_score numeric, p_feedback text)
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE submissions s
    SET score = p_score, feedback = p_feedback, status = 'GRADED'
    FROM activity_recipients r, activities a
    WHERE s.submission_id = p_submission_id AND r.recipient_id = s.recipient_id
      AND a.activity_id = r.activity_id AND a.type = 'ASSIGNMENT'
      AND s.status IN ('SUBMITTED','GRADED') AND p_score BETWEEN 0 AND a.max_score;
END;
$$;

SELECT submission_id, score, feedback, status FROM submissions WHERE submission_id = 701;
CALL tv2_grade_assignment(701, 9, 'Hoàn thành tốt');
SELECT submission_id, score, feedback, status FROM submissions WHERE submission_id = 701;
ROLLBACK;

-- CÂU 17 | NC | Trigger
-- Yêu cầu: Tự động chặn bài nộp có điểm cao hơn thang điểm của hoạt động.
BEGIN;
CREATE OR REPLACE FUNCTION tv2_check_max_score() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE allowed_score numeric;
BEGIN
    SELECT a.max_score INTO allowed_score
    FROM activity_recipients r JOIN activities a ON a.activity_id = r.activity_id
    WHERE r.recipient_id = NEW.recipient_id;
    IF NEW.score > allowed_score THEN
        RAISE EXCEPTION 'Điểm vượt quá thang điểm' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER tv2_check_max_score_trigger
BEFORE INSERT OR UPDATE OF score, recipient_id ON submissions
FOR EACH ROW EXECUTE FUNCTION tv2_check_max_score();

UPDATE submissions SET score = 9 WHERE submission_id = 701 RETURNING submission_id, score;
DO $$ BEGIN
    UPDATE submissions SET score = 11 WHERE submission_id = 701;
    RAISE EXCEPTION 'Kiểm tra thất bại: trigger chưa chặn điểm sai';
EXCEPTION WHEN check_violation THEN
    RAISE NOTICE 'Trigger đã chặn score=11';
END $$;
SELECT submission_id, score FROM submissions WHERE submission_id = 701;
ROLLBACK;

-- CÂU 18 | NC | Transaction
-- Yêu cầu: Tạo, giao và phát hành một Assignment trong một transaction.
-- Chứng minh COMMIT thành công; thử đóng bài rồi ROLLBACK để bài vẫn PUBLISHED.
BEGIN;
INSERT INTO activities(class_id, title, type, max_score, status)
VALUES (101, '[TV2 TX] Assignment thực hành', 'ASSIGNMENT', 10, 'DRAFT');

INSERT INTO activity_recipients(activity_id, student_id)
SELECT activity_id, 4 FROM activities
WHERE class_id = 101 AND title = '[TV2 TX] Assignment thực hành';

UPDATE activities SET status = 'PUBLISHED'
WHERE class_id = 101 AND title = '[TV2 TX] Assignment thực hành';
COMMIT;

SELECT a.activity_id, a.status, r.student_id FROM activities a
JOIN activity_recipients r ON r.activity_id = a.activity_id
WHERE a.class_id = 101 AND a.title = '[TV2 TX] Assignment thực hành';

BEGIN;
UPDATE activities SET status = 'CLOSED'
WHERE class_id = 101 AND title = '[TV2 TX] Assignment thực hành';
SELECT activity_id, status FROM activities
WHERE class_id = 101 AND title = '[TV2 TX] Assignment thực hành';
ROLLBACK;

SELECT activity_id, status FROM activities
WHERE class_id = 101 AND title = '[TV2 TX] Assignment thực hành';

-- Dọn Assignment thực hành do chính câu này tạo; recipient được xóa theo FK CASCADE.
BEGIN;
DELETE FROM activities WHERE class_id = 101 AND title = '[TV2 TX] Assignment thực hành';
COMMIT;

-- CÂU 19 | NC | Role/Permission
-- Yêu cầu: Tạo role hỗ trợ xem bài nộp, cấp SELECT riêng hai cột, không cấp điểm/nội dung.
-- Chạy bằng PostgreSQL admin (ví dụ postgres), kết nối learnclass_demo_test.
BEGIN;
CREATE ROLE tv2_submission_reader NOLOGIN;
GRANT USAGE ON SCHEMA public TO tv2_submission_reader;
GRANT SELECT (submission_id, status) ON public.submissions TO tv2_submission_reader;

SELECT grantee, table_name, column_name, privilege_type
FROM information_schema.column_privileges
WHERE grantee = 'tv2_submission_reader' ORDER BY column_name;
SET LOCAL ROLE tv2_submission_reader;
SELECT submission_id, status FROM public.submissions ORDER BY submission_id LIMIT 5;
RESET ROLE;

SELECT has_column_privilege('tv2_submission_reader','public.submissions','score','SELECT') AS can_read_score;
REVOKE SELECT (submission_id, status) ON public.submissions FROM tv2_submission_reader;
SELECT has_column_privilege('tv2_submission_reader','public.submissions','status','SELECT') AS can_read_after_revoke;
ROLLBACK;

-- CÂU 20 | NC | Backup/Restore
-- Yêu cầu: Sao lưu riêng bảng activities, khôi phục vào kiemtra và so sánh số dòng.
-- Chạy SELECT dưới ở database nguồn. Seed sạch: 306.
SELECT COUNT(*) AS activity_count, SUM(activity_id) AS activity_id_total,
       COUNT(*) FILTER (WHERE type = 'QUIZ') AS quiz_count FROM public.activities;

-- Các lệnh sau chạy trong Terminal Windows, không dán vào Query Tool.
-- Tạo database kiemtra TRỐNG trên máy riêng; PostgreSQL admin có quyền tạo database.
-- Dùng PostgreSQL password của postgres, không dùng mật khẩu Java 123456.
-- createdb -h localhost -p 5432 -U postgres kiemtra
-- pg_dump -h localhost -p 5432 -U postgres -t public.users -t public.classes --no-owner --no-privileges -f tv2_phu_thuoc.sql learnclass_demo_test
-- pg_dump -h localhost -p 5432 -U postgres -t public.activities --no-owner --no-privileges -f tv2_activities.sql learnclass_demo_test
-- psql -h localhost -p 5432 -U postgres -d kiemtra -v ON_ERROR_STOP=1 -f tv2_phu_thuoc.sql
-- psql -h localhost -p 5432 -U postgres -d kiemtra -v ON_ERROR_STOP=1 -f tv2_activities.sql
-- File phụ thuộc phục vụ FK activities -> classes -> users.
-- Mở Query Tool của kiemtra, chạy lại SELECT ở đầu câu 20 để so sánh cả ba giá trị.
