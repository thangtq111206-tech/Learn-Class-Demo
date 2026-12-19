-- LEARNCLASS | THÀNH VIÊN 3 | Quiz, câu hỏi, đáp án và học liệu
-- Họ tên/MSSV: Thành viên 3 (điền thông tin thật trước khi nộp).
-- Nguồn: learnclass_demo_test sau khi nạp 01_schema, 02_seed, 07_seed_large.
-- Chạy từng khối trong pgAdmin; câu 19 cần DB admin, câu 20 chạy Terminal.
-- Khối có ROLLBACK dùng để luyện tập nhiều lần. Chụp kết quả trước khi hoàn tất khối.

-- CÂU 01 | CB | SELECT
-- Yêu cầu: Liệt kê 15 tài liệu được tạo gần đây nhất, kèm URL và thời gian tạo.
SELECT document_id, title, file_url, created_at
FROM documents
ORDER BY created_at DESC, document_id
LIMIT 15;

-- CÂU 02 | CB | SELECT, JOIN
-- Yêu cầu: Xem tài liệu chia sẻ trong lớp 101 và tên người tạo tài liệu.
SELECT c.class_name, d.title, u.full_name AS creator_name, cd.shared_at
FROM class_documents cd
JOIN classes c ON c.class_id = cd.class_id
JOIN documents d ON d.document_id = cd.document_id
JOIN users u ON u.user_id = d.created_by
WHERE c.class_id = 101
ORDER BY cd.shared_at DESC, d.document_id;

-- CÂU 03 | CB | SELECT, JOIN
-- Yêu cầu: Liệt kê câu hỏi và điểm từng câu của Quiz 204.
SELECT a.title, q.question_id, q.question_text, q.points
FROM quiz_questions q
JOIN activities a ON a.activity_id = q.activity_id
WHERE a.activity_id = 204 AND a.type = 'QUIZ'
ORDER BY q.question_id;

-- CÂU 04 | CB | SELECT, GROUP BY
-- Yêu cầu: Kiểm kê 20 câu hỏi Quiz có số phương án và số đáp án đúng.
-- Dùng trong kiểm tra dữ liệu quản trị.
SELECT q.question_id, q.question_text, COUNT(o.option_id) AS option_count,
       COUNT(o.option_id) FILTER (WHERE o.is_correct) AS correct_option_count
FROM quiz_questions q
LEFT JOIN quiz_options o ON o.question_id = q.question_id
GROUP BY q.question_id, q.question_text
ORDER BY q.question_id
LIMIT 20;

-- CÂU 05 | CB | SELECT, GROUP BY, HAVING
-- Yêu cầu: Tìm người đã tạo ít nhất hai học liệu.
SELECT u.user_id, u.full_name, COUNT(d.document_id) AS document_count
FROM users u
JOIN documents d ON d.created_by = u.user_id
GROUP BY u.user_id, u.full_name
HAVING COUNT(d.document_id) >= 2
ORDER BY document_count DESC, u.user_id;

-- CÂU 06 | CB | SELECT, GROUP BY
-- Yêu cầu: Thống kê điểm cao nhất và thấp nhất của các Quiz đã có bài chấm.
SELECT a.activity_id, a.title, MAX(s.score) AS highest_score, MIN(s.score) AS lowest_score
FROM activities a
JOIN activity_recipients r ON r.activity_id = a.activity_id
JOIN submissions s ON s.recipient_id = r.recipient_id
WHERE a.type = 'QUIZ' AND s.status = 'GRADED'
GROUP BY a.activity_id, a.title
ORDER BY highest_score DESC, a.activity_id;

-- CÂU 07 | CB | SELECT, GROUP BY, HAVING
-- Yêu cầu: Tìm tài liệu được chia sẻ vào ít nhất hai lớp khác nhau.
SELECT d.document_id, d.title, COUNT(cd.class_id) AS shared_classes
FROM documents d
JOIN class_documents cd ON cd.document_id = d.document_id
GROUP BY d.document_id, d.title
HAVING COUNT(cd.class_id) >= 2
ORDER BY shared_classes DESC, d.document_id;

-- CÂU 08 | CB | INSERT
-- Yêu cầu: Thêm một học liệu mới do giảng viên mã 2 tạo.
BEGIN;
INSERT INTO documents(created_by, title, file_url)
VALUES (2, 'TV3 hướng dẫn SQL', 'demo://practice/tv3-basic.pdf')
RETURNING document_id, created_by, title, file_url, created_at;
ROLLBACK;

-- CÂU 09 | CB | UPDATE
-- Yêu cầu: Đổi tiêu đề học liệu 901 cho dễ nhận biết.
BEGIN;
UPDATE documents SET title = 'Hướng dẫn môn học - bản cập nhật'
WHERE document_id = 901
RETURNING document_id, title;
ROLLBACK;

-- CÂU 10 | CB | DELETE
-- Yêu cầu: Gỡ liên kết chia sẻ tài liệu 901 khỏi lớp 102, kiểm tra tài liệu gốc còn tồn tại.
BEGIN;
DELETE FROM class_documents WHERE class_id = 102 AND document_id = 901
RETURNING class_id, document_id;
SELECT document_id, title FROM documents WHERE document_id = 901;
ROLLBACK;

-- CÂU 11 | NC | Truy vấn lồng
-- Yêu cầu: Liệt kê học liệu chưa được chia sẻ vào lớp 101.
SELECT d.document_id, d.title
FROM documents d
WHERE NOT EXISTS (
    SELECT 1 FROM class_documents cd
    WHERE cd.document_id = d.document_id AND cd.class_id = 101
)
ORDER BY d.document_id;

-- CÂU 12 | NC | CTE (WITH)
-- Yêu cầu: Đếm số lượt trả lời, số đúng của mỗi câu Quiz rồi tính tỷ lệ trả lời đúng.
WITH answer_stats AS (
    SELECT qa.question_id, COUNT(*) AS answer_count,
           COUNT(*) FILTER (WHERE o.is_correct) AS correct_answers
    FROM quiz_answers qa
    JOIN quiz_options o ON o.option_id = qa.option_id AND o.question_id = qa.question_id
    GROUP BY qa.question_id
)
SELECT q.question_id, q.question_text, s.answer_count, s.correct_answers,
       ROUND(100.0 * s.correct_answers / s.answer_count, 2) AS correct_rate
FROM answer_stats s
JOIN quiz_questions q ON q.question_id = s.question_id
ORDER BY correct_rate, q.question_id
LIMIT 20;

-- CÂU 13 | NC | View
-- Yêu cầu: Tạo view tổng số lớp được chia sẻ theo từng học liệu và thông tin người tạo.
BEGIN;
CREATE OR REPLACE VIEW tv3_document_sharing_summary AS
SELECT d.document_id, d.title, u.full_name AS creator_name,
       COUNT(cd.class_id) AS shared_classes
FROM documents d
JOIN users u ON u.user_id = d.created_by
LEFT JOIN class_documents cd ON cd.document_id = d.document_id
GROUP BY d.document_id, d.title, u.full_name;

SELECT * FROM tv3_document_sharing_summary ORDER BY shared_classes DESC, document_id;
ROLLBACK;

-- CÂU 14 | NC | Index
-- Yêu cầu: Tạo chỉ mục trên document_id để tìm mọi lớp đang chia sẻ một tài liệu.
-- PK của class_documents bắt đầu bằng class_id; chỉ mục bổ sung phục vụ tìm theo document_id.
BEGIN;
EXPLAIN SELECT class_id, shared_at FROM class_documents WHERE document_id = 901;

CREATE INDEX tv3_idx_class_documents_document ON class_documents(document_id);

SELECT indexname, indexdef FROM pg_indexes
WHERE schemaname = 'public' AND indexname = 'tv3_idx_class_documents_document';

EXPLAIN SELECT class_id, shared_at FROM class_documents WHERE document_id = 901;

SELECT class_id, shared_at FROM class_documents WHERE document_id = 901;
ROLLBACK;

-- CÂU 15 | NC | Function
-- Yêu cầu: Viết hàm nhận mã lượt nộp Quiz, tính điểm từ các đáp án đúng đã lưu.
BEGIN;
CREATE OR REPLACE FUNCTION tv3_calculate_quiz_score(p_submission_id bigint)
RETURNS numeric LANGUAGE sql STABLE AS $$
    SELECT COALESCE(SUM(CASE WHEN o.is_correct THEN q.points ELSE 0 END), 0)
    FROM quiz_answers qa
    JOIN quiz_questions q ON q.question_id = qa.question_id
    JOIN quiz_options o ON o.option_id = qa.option_id AND o.question_id = qa.question_id
    WHERE qa.submission_id = p_submission_id;
$$;

SELECT s.submission_id, s.score AS stored_score,
       tv3_calculate_quiz_score(s.submission_id) AS calculated_score
FROM submissions s
JOIN activity_recipients r ON r.recipient_id = s.recipient_id
JOIN activities a ON a.activity_id = r.activity_id
WHERE a.type = 'QUIZ' AND s.status = 'GRADED'
ORDER BY s.submission_id
LIMIT 5;
ROLLBACK;

-- CÂU 16 | NC | Procedure
-- Yêu cầu: Viết thủ tục đổi tiêu đề học liệu theo mã tài liệu, loại khoảng trắng thừa.
BEGIN;
CREATE OR REPLACE PROCEDURE tv3_rename_document(p_document_id bigint, p_title text)
LANGUAGE plpgsql AS $$
BEGIN
    IF p_title IS NULL OR BTRIM(p_title) = '' THEN
        RAISE EXCEPTION 'Tiêu đề không được rỗng';
    END IF;
    UPDATE documents SET title = BTRIM(p_title) WHERE document_id = p_document_id;
END;
$$;

SELECT document_id, title FROM documents WHERE document_id = 901;
CALL tv3_rename_document(901, '  Tài liệu SQL nâng cao  ');
SELECT document_id, title FROM documents WHERE document_id = 901;
ROLLBACK;

-- CÂU 17 | NC | Trigger
-- Yêu cầu: Chặn thao tác thêm câu hỏi vào hoạt động loại ASSIGNMENT.
BEGIN;
CREATE OR REPLACE FUNCTION tv3_quiz_question_guard() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM activities WHERE activity_id = NEW.activity_id AND type = 'QUIZ') THEN
        RAISE EXCEPTION 'Chỉ Quiz được có câu hỏi' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER tv3_quiz_question_guard_trigger
BEFORE INSERT OR UPDATE OF activity_id ON quiz_questions
FOR EACH ROW EXECUTE FUNCTION tv3_quiz_question_guard();

INSERT INTO quiz_questions(activity_id, question_text, points) VALUES (205, 'TV3 câu hỏi thử', 0)
RETURNING question_id, activity_id, question_text;
DO $$ BEGIN
    INSERT INTO quiz_questions(activity_id, question_text, points) VALUES (201, 'Câu hỏi sai loại', 1);
    RAISE EXCEPTION 'Kiểm tra thất bại: trigger không chặn Assignment';
EXCEPTION WHEN check_violation THEN
    RAISE NOTICE 'Trigger đã từ chối câu hỏi thuộc Assignment 201';
END $$;
SELECT COUNT(*) AS invalid_questions FROM quiz_questions WHERE question_text = 'Câu hỏi sai loại';
ROLLBACK;

-- CÂU 18 | NC | Transaction
-- Yêu cầu: Tạo học liệu và chia sẻ vào lớp 101 trong một transaction.
-- COMMIT nhánh hợp lệ, sau đó thử gỡ chia sẻ và ROLLBACK để liên kết còn nguyên.
BEGIN;
INSERT INTO documents(created_by, title, file_url)
VALUES (2, 'TV3 Transaction học liệu', 'demo://practice/tv3-transaction.pdf');

INSERT INTO class_documents(class_id, document_id)
SELECT 101, document_id FROM documents WHERE file_url = 'demo://practice/tv3-transaction.pdf';
COMMIT;

SELECT d.document_id, d.title, cd.class_id FROM documents d JOIN class_documents cd USING(document_id)
WHERE d.file_url = 'demo://practice/tv3-transaction.pdf';

BEGIN;
DELETE FROM class_documents WHERE class_id = 101 AND document_id = (
    SELECT document_id FROM documents WHERE file_url = 'demo://practice/tv3-transaction.pdf'
);
SELECT d.document_id, d.title, cd.class_id FROM documents d LEFT JOIN class_documents cd USING(document_id)
WHERE d.file_url = 'demo://practice/tv3-transaction.pdf';
ROLLBACK;

SELECT d.document_id, d.title, cd.class_id FROM documents d JOIN class_documents cd USING(document_id)
WHERE d.file_url = 'demo://practice/tv3-transaction.pdf';

-- Dọn document thực hành do chính câu này tạo và link đi kèm qua FK CASCADE.
BEGIN;
DELETE FROM documents WHERE file_url = 'demo://practice/tv3-transaction.pdf';
COMMIT;

-- CÂU 19 | NC | Role/Permission
-- Yêu cầu: Tạo role biên tập học liệu, cấp UPDATE riêng cột title và thu hồi quyền.
-- Chạy bằng PostgreSQL admin (ví dụ postgres), kết nối learnclass_demo_test.
BEGIN;
CREATE ROLE tv3_document_editor NOLOGIN;
GRANT USAGE ON SCHEMA public TO tv3_document_editor;
GRANT SELECT (document_id, title), UPDATE (title) ON public.documents TO tv3_document_editor;

SELECT grantee, column_name, privilege_type FROM information_schema.column_privileges
WHERE grantee = 'tv3_document_editor' ORDER BY privilege_type, column_name;
SET LOCAL ROLE tv3_document_editor;
UPDATE public.documents SET title = 'TV3 chỉnh tiêu đề theo quyền'
WHERE document_id = 901 RETURNING document_id, title;
RESET ROLE;

SELECT has_column_privilege('tv3_document_editor','public.documents','file_url','UPDATE') AS can_update_file_url;
REVOKE UPDATE (title) ON public.documents FROM tv3_document_editor;
SELECT has_column_privilege('tv3_document_editor','public.documents','title','UPDATE') AS can_update_after_revoke;
ROLLBACK;

-- CÂU 20 | NC | Backup/Restore
-- Yêu cầu: Sao lưu bảng documents, khôi phục vào kiemtra và so sánh số dòng.
-- Chạy SELECT dưới ở database nguồn. Seed sạch: 49.
SELECT COUNT(*) AS document_count, SUM(document_id) AS document_id_total,
       COUNT(DISTINCT created_by) AS creator_count FROM public.documents;

-- Các lệnh sau chạy trong Terminal Windows, không dán vào Query Tool.
-- Tạo database kiemtra TRỐNG trên máy riêng; PostgreSQL admin có quyền tạo database.
-- Dùng PostgreSQL password của postgres, không dùng mật khẩu Java 123456.
-- createdb -h localhost -p 5432 -U postgres kiemtra
-- pg_dump -h localhost -p 5432 -U postgres -t public.users --no-owner --no-privileges -f tv3_phu_thuoc.sql learnclass_demo_test
-- pg_dump -h localhost -p 5432 -U postgres -t public.documents --no-owner --no-privileges -f tv3_documents.sql learnclass_demo_test
-- psql -h localhost -p 5432 -U postgres -d kiemtra -v ON_ERROR_STOP=1 -f tv3_phu_thuoc.sql
-- psql -h localhost -p 5432 -U postgres -d kiemtra -v ON_ERROR_STOP=1 -f tv3_documents.sql
-- File phụ thuộc phục vụ FK documents.created_by -> users.
-- Mở Query Tool của kiemtra, chạy lại SELECT ở đầu câu 20 để so sánh cả ba giá trị.
