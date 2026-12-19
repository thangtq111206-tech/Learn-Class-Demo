-- LEARNCLASS | THÀNH VIÊN 1 | Người dùng, lớp học và thành viên
-- Họ tên/MSSV: Thành viên 1 (điền thông tin thật trước khi nộp).
-- Nguồn: learnclass_demo_test sau khi nạp 01_schema, 02_seed, 07_seed_large.
-- Chạy từng khối trong pgAdmin; câu 19 cần DB admin, câu 20 chạy Terminal.
-- Khối có ROLLBACK dùng để luyện tập nhiều lần. Chụp kết quả trước khi hoàn tất khối.

-- CÂU 01 | CB | SELECT
-- Yêu cầu: Liệt kê 20 sinh viên đang hoạt động, theo mã sinh viên tăng dần.
SELECT user_id, full_name, email
FROM users
WHERE system_role = 'STUDENT' AND status = 'ACTIVE'
ORDER BY user_id
LIMIT 20;

-- CÂU 02 | CB | SELECT, JOIN
-- Yêu cầu: Hiển thị tên lớp, mã tham gia và tên giảng viên sở hữu lớp.
SELECT c.class_id, c.class_name, c.join_code, u.full_name AS owner_name
FROM classes c
JOIN users u ON u.user_id = c.owner_id
ORDER BY c.class_id;

-- CÂU 03 | CB | SELECT, JOIN
-- Yêu cầu: Liệt kê thành viên có trạng thái ACTIVE trong lớp LC0001,
-- kèm tên sinh viên, vai trò trong lớp và ngày tham gia.
SELECT u.user_id, u.full_name, m.class_role, m.joined_at
FROM class_members m
JOIN classes c ON c.class_id = m.class_id
JOIN users u ON u.user_id = m.user_id
WHERE c.join_code = 'LC0001' AND m.status = 'ACTIVE' AND u.status = 'ACTIVE'
ORDER BY u.user_id;

-- CÂU 04 | CB | SELECT, GROUP BY
-- Yêu cầu: Đếm số tài khoản theo từng vai trò hệ thống và trạng thái.
SELECT system_role, status, COUNT(*) AS user_count
FROM users
GROUP BY system_role, status
ORDER BY system_role, status;

-- CÂU 05 | CB | SELECT, GROUP BY
-- Yêu cầu: Thống kê số sinh viên đang học thực tế trong mỗi lớp hoạt động,
-- kể cả lớp chưa có sinh viên.
SELECT c.class_id, c.class_name, COUNT(u.user_id) AS active_students
FROM classes c
LEFT JOIN class_members m ON m.class_id = c.class_id AND m.status = 'ACTIVE'
LEFT JOIN users u ON u.user_id = m.user_id AND u.status = 'ACTIVE'
    AND u.system_role = 'STUDENT'
WHERE c.status = 'ACTIVE'
GROUP BY c.class_id, c.class_name
ORDER BY active_students DESC, c.class_id;

-- CÂU 06 | CB | SELECT, GROUP BY, HAVING
-- Yêu cầu: Tìm giảng viên đang sở hữu ít nhất hai lớp hoạt động.
SELECT u.user_id, u.full_name, COUNT(c.class_id) AS class_count
FROM users u
JOIN classes c ON c.owner_id = u.user_id
WHERE u.system_role = 'TEACHER' AND u.status = 'ACTIVE' AND c.status = 'ACTIVE'
GROUP BY u.user_id, u.full_name
HAVING COUNT(c.class_id) >= 2
ORDER BY class_count DESC, u.user_id;

-- CÂU 07 | CB | SELECT, GROUP BY, HAVING
-- Yêu cầu: Tìm những lớp có ít nhất một yêu cầu tham gia đang chờ duyệt.
SELECT c.class_id, c.class_name, COUNT(*) AS pending_requests
FROM classes c
JOIN class_members m ON m.class_id = c.class_id
JOIN users u ON u.user_id = m.user_id
WHERE m.status = 'PENDING' AND c.status = 'ACTIVE' AND u.status = 'ACTIVE'
GROUP BY c.class_id, c.class_name
HAVING COUNT(*) >= 1
ORDER BY pending_requests DESC, c.class_id;

-- CÂU 08 | CB | INSERT
-- Yêu cầu: Tạo một lớp mới do giảng viên mã 2 sở hữu, cần duyệt tham gia.
-- RETURNING chứng minh lớp được tạo, ROLLBACK giữ nguyên seed.
BEGIN;
INSERT INTO classes(owner_id, class_name, description, join_code, join_policy, status)
VALUES (2, 'Lớp thử TV1', 'Lớp luyện SQL', 'TV1CB8', 'APPROVAL', 'ACTIVE')
RETURNING class_id, class_name, join_code, join_policy, status;
ROLLBACK;

-- CÂU 09 | CB | UPDATE
-- Yêu cầu: Đổi chính sách của lớp 101 thành OPEN để sinh viên vào trực tiếp.
BEGIN;
UPDATE classes
SET join_policy = 'OPEN'
WHERE class_id = 101 AND join_policy = 'APPROVAL'
RETURNING class_id, class_name, join_policy;
ROLLBACK;

-- CÂU 10 | CB | DELETE
-- Yêu cầu: Xóa yêu cầu đang chờ duyệt của sinh viên 6 ở lớp 101.
BEGIN;
DELETE FROM class_members
WHERE class_id = 101 AND user_id = 6 AND status = 'PENDING'
RETURNING class_id, user_id, status;
ROLLBACK;

-- CÂU 11 | NC | Truy vấn lồng
-- Yêu cầu: Tìm 20 sinh viên đang hoạt động chưa tham gia lớp nào với trạng thái ACTIVE.
SELECT u.user_id, u.full_name, u.email
FROM users u
WHERE u.system_role = 'STUDENT' AND u.status = 'ACTIVE'
  AND NOT EXISTS (
      SELECT 1
      FROM class_members m
      JOIN classes c ON c.class_id = m.class_id
      WHERE m.user_id = u.user_id AND m.status = 'ACTIVE' AND c.status = 'ACTIVE'
  )
ORDER BY u.user_id
LIMIT 20;

-- CÂU 12 | NC | CTE (WITH)
-- Yêu cầu: Tính số yêu cầu đã duyệt và số còn chờ theo lớp, sau đó tính tỷ lệ đã duyệt.
WITH membership_stats AS (
    SELECT class_id,
           COUNT(*) FILTER (WHERE status = 'ACTIVE') AS approved,
           COUNT(*) FILTER (WHERE status = 'PENDING') AS pending
    FROM class_members
    GROUP BY class_id
)
SELECT c.class_name, s.approved, s.pending,
       ROUND(100.0 * s.approved / NULLIF(s.approved + s.pending, 0), 2) AS approval_rate
FROM membership_stats s
JOIN classes c ON c.class_id = s.class_id
WHERE c.status = 'ACTIVE'
ORDER BY approval_rate DESC NULLS LAST, c.class_id;

-- CÂU 13 | NC | View
-- Yêu cầu: Tạo view danh sách Co-owner đang hoạt động theo lớp và truy vấn từ view.
BEGIN;
CREATE OR REPLACE VIEW tv1_active_coowners AS
SELECT c.class_id, c.class_name, u.user_id, u.full_name, m.joined_at
FROM class_members m
JOIN classes c ON c.class_id = m.class_id
JOIN users u ON u.user_id = m.user_id
WHERE m.class_role = 'CO_OWNER' AND m.status = 'ACTIVE'
  AND c.status = 'ACTIVE' AND u.status = 'ACTIVE' AND u.system_role = 'STUDENT';

SELECT * FROM tv1_active_coowners ORDER BY class_id, user_id LIMIT 20;
ROLLBACK;

-- CÂU 14 | NC | Index
-- Yêu cầu: Tạo chỉ mục cho truy vấn tìm các yêu cầu PENDING theo lớp.
-- So sánh EXPLAIN trước/sau và kiểm tra pg_indexes. Có thể PostgreSQL vẫn chọn Seq Scan.
BEGIN;
EXPLAIN SELECT class_id, user_id, requested_at FROM class_members
WHERE class_id = 101 AND status = 'PENDING';

CREATE INDEX tv1_idx_member_class_status ON class_members(class_id, status);

SELECT indexname, indexdef FROM pg_indexes
WHERE schemaname = 'public' AND indexname = 'tv1_idx_member_class_status';

EXPLAIN SELECT class_id, user_id, requested_at FROM class_members
WHERE class_id = 101 AND status = 'PENDING';

SELECT class_id, user_id, requested_at FROM class_members
WHERE class_id = 101 AND status = 'PENDING';
ROLLBACK;

-- CÂU 15 | NC | Function
-- Yêu cầu: Viết hàm nhận mã lớp, trả về số sinh viên ACTIVE của lớp đó.
BEGIN;
CREATE OR REPLACE FUNCTION tv1_count_active_students(p_class_id bigint)
RETURNS bigint
LANGUAGE sql STABLE
AS $$
    SELECT COUNT(*)
    FROM class_members m
    JOIN classes c ON c.class_id = m.class_id
    JOIN users u ON u.user_id = m.user_id
    WHERE m.class_id = p_class_id AND m.status = 'ACTIVE'
      AND c.status = 'ACTIVE' AND u.status = 'ACTIVE' AND u.system_role = 'STUDENT';
$$;

SELECT tv1_count_active_students(101) AS active_students_class_101;
ROLLBACK;

-- CÂU 16 | NC | Procedure
-- Yêu cầu: Viết thủ tục duyệt một yêu cầu PENDING khi lớp và sinh viên còn ACTIVE.
BEGIN;
CREATE OR REPLACE PROCEDURE tv1_approve_member(p_class_id bigint, p_user_id bigint)
LANGUAGE plpgsql
AS $$
BEGIN
    UPDATE class_members m
    SET status = 'ACTIVE', joined_at = CURRENT_TIMESTAMP
    FROM classes c, users u
    WHERE m.class_id = p_class_id AND m.user_id = p_user_id
      AND c.class_id = m.class_id AND u.user_id = m.user_id
      AND m.status = 'PENDING' AND c.status = 'ACTIVE'
      AND u.status = 'ACTIVE' AND u.system_role = 'STUDENT';
END;
$$;

SELECT class_id, user_id, status, joined_at FROM class_members WHERE class_id = 101 AND user_id = 6;
CALL tv1_approve_member(101, 6);
SELECT class_id, user_id, status, joined_at FROM class_members WHERE class_id = 101 AND user_id = 6;
ROLLBACK;

-- CÂU 17 | NC | Trigger
-- Yêu cầu: Khi tạo tài khoản mới, tự chuẩn hóa email thành chữ thường và bỏ khoảng trắng.
BEGIN;
CREATE OR REPLACE FUNCTION tv1_normalize_email() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    NEW.email := LOWER(BTRIM(NEW.email));
    RETURN NEW;
END;
$$;

CREATE TRIGGER tv1_normalize_email_trigger
BEFORE INSERT ON users
FOR EACH ROW EXECUTE FUNCTION tv1_normalize_email();

INSERT INTO users(full_name, email, password_hash, system_role, status)
SELECT 'TV1 thử trigger', '  TV1_TRIGGER@PRACTICE.TEST.LOCAL  ', password_hash, 'STUDENT', 'ACTIVE'
FROM users WHERE user_id = 4
RETURNING user_id, email;
ROLLBACK;

-- CÂU 18 | NC | Transaction
-- Yêu cầu: Tạo một sinh viên thực hành và cho tham gia lớp 103 trong cùng transaction.
-- COMMIT nhánh hợp lệ; ROLLBACK nhánh hủy thử khóa tài khoản và membership.
-- Chạy toàn bộ khối, bao gồm phần dọn cuối, để không giữ dữ liệu thực hành.
BEGIN;
INSERT INTO users(full_name, email, password_hash, system_role, status)
SELECT 'TV1 Transaction', 'tv1_transaction@practice.test.local', password_hash, 'STUDENT', 'ACTIVE'
FROM users WHERE user_id = 4;

INSERT INTO class_members(class_id, user_id, class_role, status, joined_at)
SELECT 103, user_id, 'MEMBER', 'ACTIVE', CURRENT_TIMESTAMP FROM users
WHERE email = 'tv1_transaction@practice.test.local';
COMMIT;

SELECT u.email, u.status AS user_status, m.status AS membership_status
FROM users u JOIN class_members m USING(user_id) WHERE u.email = 'tv1_transaction@practice.test.local';

BEGIN;
UPDATE users SET status = 'BLOCKED' WHERE email = 'tv1_transaction@practice.test.local';
UPDATE class_members SET status = 'BLOCKED' WHERE class_id = 103
AND user_id = (SELECT user_id FROM users WHERE email = 'tv1_transaction@practice.test.local');
SELECT u.email, u.status AS user_status, m.status AS membership_status
FROM users u JOIN class_members m USING(user_id) WHERE u.email = 'tv1_transaction@practice.test.local';
ROLLBACK;

SELECT u.email, u.status AS user_status, m.status AS membership_status
FROM users u JOIN class_members m USING(user_id) WHERE u.email = 'tv1_transaction@practice.test.local';

-- Dọn bản ghi thực hành do chính câu 18 tạo.
BEGIN;
DELETE FROM class_members WHERE class_id = 103
AND user_id = (SELECT user_id FROM users WHERE email = 'tv1_transaction@practice.test.local');
DELETE FROM users WHERE email = 'tv1_transaction@practice.test.local';
COMMIT;

-- CÂU 19 | NC | Role/Permission
-- Yêu cầu: Tạo role tra cứu lớp, cấp SELECT trên classes rồi thu hồi và kiểm tra.
-- Chạy bằng PostgreSQL admin (ví dụ postgres), kết nối learnclass_demo_test.
BEGIN;
CREATE ROLE tv1_class_reader NOLOGIN;
GRANT USAGE ON SCHEMA public TO tv1_class_reader;
GRANT SELECT ON TABLE public.classes TO tv1_class_reader;

SELECT grantee, table_name, privilege_type FROM information_schema.role_table_grants
WHERE grantee = 'tv1_class_reader';
SET LOCAL ROLE tv1_class_reader;
SELECT class_id, class_name FROM public.classes ORDER BY class_id LIMIT 5;
RESET ROLE;

REVOKE SELECT ON TABLE public.classes FROM tv1_class_reader;
SELECT has_table_privilege('tv1_class_reader', 'public.classes', 'SELECT') AS can_read_after_revoke;
ROLLBACK;

-- CÂU 20 | NC | Backup/Restore
-- Yêu cầu: Sao lưu bảng class_members, khôi phục vào CSDL kiemtra và so sánh số dòng.
-- Trước tiên chạy SELECT dưới ở database nguồn. Seed sạch: 2406.
SELECT COUNT(*) AS membership_count, SUM(class_id) AS class_id_total,
       SUM(user_id) AS user_id_total FROM public.class_members;

-- Các lệnh tiếp theo chạy trong Terminal Windows, không dán vào Query Tool.
-- Tạo database kiemtra TRỐNG trên máy riêng; PostgreSQL admin có quyền tạo database.
-- Mỗi thành viên dùng kiemtra riêng của mình. pg_dump và psql phải có trong PATH.
-- Dùng PostgreSQL password của postgres, không dùng mật khẩu Java 123456.
-- createdb -h localhost -p 5432 -U postgres kiemtra
-- pg_dump -h localhost -p 5432 -U postgres -t public.users -t public.classes --no-owner --no-privileges -f tv1_phu_thuoc.sql learnclass_demo_test
-- pg_dump -h localhost -p 5432 -U postgres -t public.class_members --no-owner --no-privileges -f tv1_class_members.sql learnclass_demo_test
-- psql -h localhost -p 5432 -U postgres -d kiemtra -v ON_ERROR_STOP=1 -f tv1_phu_thuoc.sql
-- psql -h localhost -p 5432 -U postgres -d kiemtra -v ON_ERROR_STOP=1 -f tv1_class_members.sql
-- pg_dump file phụ thuộc chỉ phục vụ khôi phục hai FK tới users và classes.
-- Mở Query Tool của kiemtra, chạy lại đúng SELECT ở đầu câu 20 để so sánh cả ba giá trị.
