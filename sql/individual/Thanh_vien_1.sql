-- LEARNCLASS | Lưu Thành Trung | Người dùng, lớp học và thành viên
SELECT '202417210' AS student_id,
       now() AS captured_at,
       (SELECT system_identifier FROM pg_control_system()) AS cluster_id;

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
-- Yêu cầu: Liệt kê sinh viên có tài khoản và membership ACTIVE trong lớp 101.
SELECT u.user_id, u.full_name, m.class_role, m.joined_at
FROM class_members m
JOIN users u ON u.user_id = m.user_id
WHERE m.class_id = 101 AND m.status = 'ACTIVE' AND u.status = 'ACTIVE'
  AND u.system_role = 'STUDENT'
ORDER BY u.user_id;

-- CÂU 04 | CB | SELECT, GROUP BY
-- Yêu cầu: Đếm số tài khoản theo từng vai trò hệ thống và trạng thái.
SELECT system_role, status, COUNT(*) AS user_count
FROM users
GROUP BY system_role, status
ORDER BY system_role, status;

-- CÂU 05 | CB | SELECT, GROUP BY
-- Yêu cầu: Đếm số membership ACTIVE của mỗi lớp, kể cả lớp chưa có thành viên.
SELECT c.class_id, c.class_name, COUNT(m.user_id) AS active_members
FROM classes c
LEFT JOIN class_members m ON m.class_id = c.class_id AND m.status = 'ACTIVE'
GROUP BY c.class_id, c.class_name
ORDER BY active_members DESC, c.class_id;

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
-- Yêu cầu: Tìm mã lớp có ít nhất hai yêu cầu tham gia đang chờ duyệt.
SELECT class_id, COUNT(*) AS pending_requests
FROM class_members
WHERE status = 'PENDING'
GROUP BY class_id
HAVING COUNT(*) >= 2
ORDER BY pending_requests DESC, class_id;

-- CÂU 08 | CB | INSERT
-- Yêu cầu: Tạo một lớp mới do giảng viên mã 2 sở hữu, cần duyệt tham gia.
BEGIN;
INSERT INTO classes(owner_id, class_name, description, join_code, join_policy, status)
VALUES (2, 'Lớp thử TV1', 'Lớp luyện SQL', 'TV1CB8', 'APPROVAL', 'ACTIVE');

SELECT class_id, class_name, join_code, join_policy, status
FROM classes
WHERE join_code = 'TV1CB8';
ROLLBACK;

-- CÂU 09 | CB | UPDATE
-- Yêu cầu: Đổi chính sách của lớp 101 thành OPEN để sinh viên vào trực tiếp.
BEGIN;
UPDATE classes
SET join_policy = 'OPEN'
WHERE class_id = 101 AND join_policy = 'APPROVAL';

SELECT class_id, class_name, join_policy
FROM classes
WHERE class_id = 101;
ROLLBACK;

-- CÂU 10 | CB | DELETE
-- Yêu cầu: Xóa yêu cầu đang chờ duyệt của sinh viên 6 ở lớp 101.
BEGIN;
SELECT class_id, user_id, status
FROM class_members
WHERE class_id = 101 AND user_id = 6;

DELETE FROM class_members
WHERE class_id = 101 AND user_id = 6 AND status = 'PENDING';

SELECT COUNT(*) AS remaining_memberships
FROM class_members
WHERE class_id = 101 AND user_id = 6;
ROLLBACK;

-- CÂU 11 | NC | Truy vấn lồng
-- Yêu cầu: Tìm tối đa 20 sinh viên ACTIVE chưa có bản ghi tham gia lớp 101.
SELECT user_id, full_name, email
FROM users
WHERE system_role = 'STUDENT' AND status = 'ACTIVE'
  AND user_id NOT IN (SELECT user_id FROM class_members WHERE class_id = 101)
ORDER BY user_id
LIMIT 20;

-- CÂU 12 | NC | CTE (WITH)
-- Yêu cầu: Đếm tổng số membership theo lớp bằng CTE và lấy lớp có ít nhất 10 membership.
WITH stats AS (
    SELECT class_id, COUNT(*) AS total_members
    FROM class_members
    GROUP BY class_id
)
SELECT * FROM stats
WHERE total_members >= 10
ORDER BY class_id;

-- CÂU 13 | NC | View
-- Yêu cầu: Tạo view danh sách giảng viên có tài khoản ACTIVE và truy vấn từ view.
BEGIN;
CREATE OR REPLACE VIEW tv1_active_teachers AS
SELECT user_id, full_name, email
FROM users
WHERE system_role = 'TEACHER' AND status = 'ACTIVE';

SELECT * FROM tv1_active_teachers ORDER BY user_id;
ROLLBACK;

-- CÂU 14 | NC | Index
-- Yêu cầu: Tạo chỉ mục trên users.status để hỗ trợ tìm các tài khoản BLOCKED.
-- So sánh EXPLAIN trước/sau và kiểm tra pg_indexes. Có thể PostgreSQL vẫn chọn Seq Scan.
BEGIN;
EXPLAIN SELECT user_id, full_name FROM users WHERE status = 'BLOCKED';

CREATE INDEX tv1_idx_user_status ON users(status);

SELECT indexname, indexdef FROM pg_indexes
WHERE schemaname = 'public' AND indexname = 'tv1_idx_user_status';

EXPLAIN SELECT user_id, full_name FROM users WHERE status = 'BLOCKED';

SELECT user_id, full_name FROM users WHERE status = 'BLOCKED' ORDER BY user_id;
ROLLBACK;

-- CÂU 15 | NC | Function
-- Yêu cầu: Viết hàm nhận mã lớp, trả về số membership ACTIVE của lớp đó.
BEGIN;
CREATE OR REPLACE FUNCTION tv1_count_active_members(p_class_id bigint)
RETURNS bigint
LANGUAGE sql STABLE
AS $$
    SELECT COUNT(*)
    FROM class_members
    WHERE class_id = p_class_id AND status = 'ACTIVE';
$$;

SELECT tv1_count_active_members(101) AS active_members_class_101;
ROLLBACK;

-- CÂU 16 | NC | Procedure
-- Yêu cầu: Viết thủ tục chuyển yêu cầu PENDING thành ACTIVE và ghi thời điểm tham gia.
-- Dùng lớp 101 và sinh viên 6 đang ACTIVE trên seed sạch, chạy bằng account quản lý DB.
BEGIN;
CREATE OR REPLACE PROCEDURE tv1_approve_member(p_class_id bigint, p_user_id bigint)
LANGUAGE sql
AS $$
    UPDATE class_members
    SET status = 'ACTIVE', joined_at = CURRENT_TIMESTAMP
    WHERE class_id = p_class_id AND user_id = p_user_id AND status = 'PENDING';
$$;

SELECT class_id, user_id, status, joined_at FROM class_members WHERE class_id = 101 AND user_id = 6;
CALL tv1_approve_member(101, 6);
SELECT class_id, user_id, status, joined_at FROM class_members WHERE class_id = 101 AND user_id = 6;
ROLLBACK;

-- CÂU 17 | NC | Trigger
-- Yêu cầu: Khi cập nhật tên lớp, tự động loại bỏ khoảng trắng đầu và cuối.
BEGIN;
CREATE OR REPLACE FUNCTION tv1_trim_class_name() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    NEW.class_name := BTRIM(NEW.class_name);
    RETURN NEW;
END;
$$;

CREATE TRIGGER tv1_trim_class_name_trigger
BEFORE UPDATE OF class_name ON classes
FOR EACH ROW EXECUTE FUNCTION tv1_trim_class_name();

UPDATE classes SET class_name = '  Lop TV1  '
WHERE class_id = 101;

SELECT class_id, class_name, LENGTH(class_name) AS name_length
FROM classes
WHERE class_id = 101;
ROLLBACK;

-- CÂU 18 | NC | Transaction
-- Yêu cầu: Khóa tài khoản sinh viên 6 bằng COMMIT, thử mở khóa rồi hủy bằng ROLLBACK.
-- Chạy trên seed sạch khi sinh viên 6 đang ACTIVE. Kết thúc bằng mở khóa để trả lại trạng thái ban đầu.
SELECT user_id, status FROM users WHERE user_id = 6;
BEGIN;
UPDATE users SET status = 'BLOCKED' WHERE user_id = 6;
COMMIT;

SELECT user_id, status FROM users WHERE user_id = 6;

BEGIN;
UPDATE users SET status = 'ACTIVE' WHERE user_id = 6;
SELECT user_id, status FROM users WHERE user_id = 6;
ROLLBACK;

SELECT user_id, status FROM users WHERE user_id = 6;

-- Khôi phục trạng thái seed ban đầu của sinh viên 6.
BEGIN;
UPDATE users SET status = 'ACTIVE' WHERE user_id = 6;
COMMIT;
SELECT user_id, status FROM users WHERE user_id = 6;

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
-- $env:Path = 'C:\Program Files\PostgreSQL\18\bin;' + $env:Path
-- createdb -h localhost -p 5432 -U postgres kiemtra
-- pg_dump -h localhost -p 5432 -U postgres -t public.users -t public.classes -t public.class_members --no-owner --no-privileges -f tv1_class_members.sql learnclass_demo_test
-- psql -h localhost -p 5432 -U postgres -d kiemtra -v ON_ERROR_STOP=1 -f tv1_class_members.sql
-- users và classes là hai bảng phụ thuộc cần có để khôi phục FK của class_members.
-- Mở Query Tool của kiemtra, chạy lại đúng SELECT ở đầu câu 20 để so sánh cả ba giá trị.
