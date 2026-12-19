-- LEARNCLASS | THÀNH VIÊN 2 | Assignment, giao bài, nộp bài và điểm
-- Họ tên/MSSV: Trần Quang Thắng - 202417196
SELECT '202417196' AS student_id,
       now() AS captured_at,
       (SELECT system_identifier FROM pg_control_system()) AS cluster_id;

-- CÂU 01 | CB | SELECT
-- Yêu cầu: Liệt kê 20 Assignment đã phát hành có hạn nộp, hạn gần nhất đứng đầu.
SELECT activity_id, title, deadline, max_score
FROM activities
WHERE type = 'ASSIGNMENT' AND status = 'PUBLISHED' AND deadline IS NOT NULL
ORDER BY deadline, activity_id
LIMIT 20;

-- CÂU 02 | CB | SELECT, JOIN
-- Yêu cầu: Xem sinh viên đã được giao Assignment 201 và thời điểm nhận bài.
SELECT r.recipient_id, u.user_id, u.full_name, r.assigned_at
FROM activity_recipients r
JOIN users u ON u.user_id = r.student_id
WHERE r.activity_id = 201
ORDER BY u.user_id;

-- CÂU 03 | CB | SELECT, JOIN
-- Yêu cầu: Xem các lần nộp đã chấm của sinh viên 5 trong Assignment 201.
SELECT s.submission_id, s.attempt_number, s.score, s.feedback
FROM submissions s
JOIN activity_recipients r ON r.recipient_id = s.recipient_id
WHERE r.student_id = 5 AND r.activity_id = 201 AND s.status = 'GRADED'
ORDER BY s.attempt_number;

-- CÂU 04 | CB | SELECT, GROUP BY
-- Yêu cầu: Đếm số lượt nộp (Assignment và Quiz) theo từng trạng thái.
SELECT status, COUNT(*) AS submission_count
FROM submissions
GROUP BY status
ORDER BY status;

-- CÂU 05 | CB | SELECT, GROUP BY, HAVING
-- Yêu cầu: Tìm Assignment đã được giao cho ít nhất hai sinh viên.
SELECT a.activity_id, a.title, COUNT(r.recipient_id) AS student_count
FROM activities a
JOIN activity_recipients r ON r.activity_id = a.activity_id
WHERE a.type = 'ASSIGNMENT'
GROUP BY a.activity_id, a.title
HAVING COUNT(r.recipient_id) >= 2
ORDER BY student_count DESC, a.activity_id;

-- CÂU 06 | CB | SELECT
-- Yêu cầu: Liệt kê 20 lượt nộp đã chấm có điểm từ 8 trở lên, điểm cao nhất trước.
SELECT submission_id, recipient_id, score
FROM submissions
WHERE status = 'GRADED' AND score >= 8
ORDER BY score DESC, submission_id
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
-- Yêu cầu: Đổi tiêu đề của Assignment nháp 202.
BEGIN;
UPDATE activities SET title = 'TV2 - Bai tap moi'
WHERE activity_id = 202 AND type = 'ASSIGNMENT' AND status = 'DRAFT'
RETURNING activity_id, title, status;
ROLLBACK;

-- CÂU 10 | CB | DELETE
-- Yêu cầu: Xóa Assignment nháp 202 (bài nháp seed chưa được giao).
BEGIN;
DELETE FROM activities WHERE activity_id = 202 AND type = 'ASSIGNMENT' AND status = 'DRAFT'
RETURNING activity_id, title, status;
ROLLBACK;

-- CÂU 11 | NC | Truy vấn lồng
-- Yêu cầu: Tìm mã sinh viên đã nhận Assignment 201 nhưng chưa có bản ghi nộp bài.
SELECT student_id, recipient_id
FROM activity_recipients
WHERE activity_id = 201
  AND recipient_id NOT IN (SELECT recipient_id FROM submissions)
ORDER BY student_id;

-- CÂU 12 | NC | CTE (WITH)
-- Yêu cầu: Dùng CTE đếm lượt đã chấm theo mã người nhận bài, lấy 20 mã có ít nhất hai lượt.
WITH stats AS (
    SELECT recipient_id, COUNT(*) AS graded_count
    FROM submissions
    WHERE status = 'GRADED'
    GROUP BY recipient_id
)
SELECT * FROM stats
WHERE graded_count >= 2
ORDER BY recipient_id
LIMIT 20;

-- CÂU 13 | NC | View
-- Yêu cầu: Tạo view danh sách Assignment đã phát hành, rồi truy vấn từ view.
BEGIN;
CREATE OR REPLACE VIEW tv2_published_assignments AS
SELECT activity_id, title, max_score
FROM activities
WHERE type = 'ASSIGNMENT' AND status = 'PUBLISHED';

SELECT * FROM tv2_published_assignments ORDER BY activity_id;
ROLLBACK;

-- CÂU 14 | NC | Index
-- Yêu cầu: Tạo chỉ mục trên submissions.status để hỗ trợ tìm bài chưa chấm.
-- So sánh EXPLAIN trước/sau và kiểm tra pg_indexes; có thể vẫn dùng Seq Scan.
BEGIN;
EXPLAIN SELECT submission_id, status FROM submissions WHERE status = 'SUBMITTED';

CREATE INDEX tv2_idx_submission_status ON submissions(status);

SELECT indexname, indexdef FROM pg_indexes
WHERE schemaname = 'public' AND indexname = 'tv2_idx_submission_status';

EXPLAIN SELECT submission_id, status FROM submissions WHERE status = 'SUBMITTED';

SELECT submission_id, status FROM submissions
WHERE status = 'SUBMITTED' ORDER BY submission_id LIMIT 20;
ROLLBACK;

-- CÂU 15 | NC | Function
-- Yêu cầu: Viết hàm nhận mã hoạt động và trả về số sinh viên được giao bài.
BEGIN;
CREATE OR REPLACE FUNCTION tv2_count_recipients(p_activity_id bigint)
RETURNS bigint
LANGUAGE sql STABLE
AS $$
    SELECT COUNT(*)
    FROM activity_recipients
    WHERE activity_id = p_activity_id;
$$;

SELECT tv2_count_recipients(201) AS students_assigned_201;
ROLLBACK;

-- CÂU 16 | NC | Procedure
-- Yêu cầu: Viết thủ tục đổi phản hồi của một lượt nộp đã chấm.
BEGIN;
CREATE OR REPLACE PROCEDURE tv2_update_feedback(p_submission_id bigint, p_feedback text)
LANGUAGE sql
AS $$
    UPDATE submissions
    SET feedback = p_feedback
    WHERE submission_id = p_submission_id AND status = 'GRADED';
$$;

SELECT submission_id, feedback FROM submissions WHERE submission_id = 701;
CALL tv2_update_feedback(701, 'Good job');
SELECT submission_id, feedback FROM submissions WHERE submission_id = 701;
ROLLBACK;

-- CÂU 17 | NC | Trigger
-- Yêu cầu: Khi cập nhật phản hồi bài nộp, tự động xóa khoảng trắng hai đầu.
BEGIN;
CREATE OR REPLACE FUNCTION tv2_trim_feedback() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    NEW.feedback := BTRIM(NEW.feedback);
    RETURN NEW;
END;
$$;

CREATE TRIGGER tv2_trim_feedback_trigger
BEFORE UPDATE OF feedback ON submissions
FOR EACH ROW EXECUTE FUNCTION tv2_trim_feedback();

UPDATE submissions SET feedback = '  Good job  '
WHERE submission_id = 701
RETURNING submission_id, feedback, LENGTH(feedback) AS feedback_length;
ROLLBACK;

-- CÂU 18 | NC | Transaction
-- Yêu cầu: Đổi điểm bài nộp 701 thành 9 bằng COMMIT, thử đổi thành 7 rồi ROLLBACK.
-- Chỉ thực hành trên seed sạch: bài 701 đã chấm, điểm gốc 8, thang điểm 10.
-- Kết thúc bằng khôi phục điểm gốc 8.
SELECT submission_id, score FROM submissions WHERE submission_id = 701;
BEGIN;
UPDATE submissions SET score = 9 WHERE submission_id = 701;
COMMIT;

SELECT submission_id, score FROM submissions WHERE submission_id = 701;

BEGIN;
UPDATE submissions SET score = 7 WHERE submission_id = 701;
SELECT submission_id, score FROM submissions WHERE submission_id = 701;
ROLLBACK;

SELECT submission_id, score FROM submissions WHERE submission_id = 701;

-- Khôi phục điểm gốc.
BEGIN;
UPDATE submissions SET score = 8 WHERE submission_id = 701;
COMMIT;
SELECT submission_id, score FROM submissions WHERE submission_id = 701;

-- CÂU 19 | NC | Role/Permission
-- Yêu cầu: Tạo role tra cứu hoạt động, cấp SELECT trên activities rồi thu hồi.
-- Chạy bằng PostgreSQL admin (ví dụ postgres), kết nối learnclass_demo_test.
BEGIN;
CREATE ROLE tv2_activity_reader NOLOGIN;
GRANT USAGE ON SCHEMA public TO tv2_activity_reader;
GRANT SELECT ON TABLE public.activities TO tv2_activity_reader;

SELECT grantee, table_name, privilege_type FROM information_schema.role_table_grants
WHERE grantee = 'tv2_activity_reader';
SET LOCAL ROLE tv2_activity_reader;
SELECT activity_id, title FROM public.activities ORDER BY activity_id LIMIT 5;
RESET ROLE;

REVOKE SELECT ON TABLE public.activities FROM tv2_activity_reader;
SELECT has_table_privilege('tv2_activity_reader', 'public.activities', 'SELECT') AS can_read_after_revoke;
ROLLBACK;

-- CÂU 20 | NC | Backup/Restore
-- Yêu cầu: Sao lưu bảng activities cùng hai bảng phụ thuộc, khôi phục vào kiemtra và so sánh.
-- Chạy SELECT dưới ở database nguồn. Seed sạch: 306.
SELECT COUNT(*) AS activity_count, SUM(activity_id) AS activity_id_total
FROM public.activities;

-- Các lệnh sau chạy trong Terminal Windows, không dán vào Query Tool.
-- Tạo database kiemtra TRỐNG trên máy riêng; PostgreSQL admin có quyền tạo database.
-- Dùng PostgreSQL password của postgres, không dùng mật khẩu Java 123456.
-- createdb -h localhost -p 5432 -U postgres kiemtra
-- pg_dump -h localhost -p 5432 -U postgres -t public.users -t public.classes -t public.activities --no-owner --no-privileges -f tv2_activities.sql learnclass_demo_test
-- psql -h localhost -p 5432 -U postgres -d kiemtra -v ON_ERROR_STOP=1 -f tv2_activities.sql
-- users và classes đi kèm để khôi phục FK activities -> classes -> users.
-- Mở Query Tool của kiemtra, chạy lại SELECT ở đầu câu 20 để so sánh hai giá trị.
