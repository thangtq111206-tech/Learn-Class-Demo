# Báo cáo bản demo LearnClass

## Mục tiêu và sản phẩm

Java console + JDBC + PostgreSQL, mô hình 11 bảng. Bàn giao thư mục source/SQL cùng bin chứa .class chạy sẵn, JDBC driver và licenses, cấu hình mẫu, script build/run, hướng dẫn cài đặt và kịch bản demo. Không cần Maven/Python nếu chạy/build source của gói bằng terminal Windows với JDK 17+ và PostgreSQL 17+.

Tham khảo [ERD và ràng buộc](erd.md), [cài máy mới](quickstart.md), [kịch bản trình bày/test tay](demo-walkthrough.md), [20 query SQL](report-queries.md), [DCL](postgresql-permissions.md). Kết quả kiểm chứng cụ thể của bản tạo trên máy tác giả nằm trong evidence/steps/T20/report.md; không coi riêng tài liệu này là chứng nhận đã chạy trên máy khác.

## Chức năng và bảo vệ dữ liệu

| Nhóm | Hành vi đã triển khai | Nơi bảo vệ |
|---|---|---|
| Login/session | Password hash có salt, login user ACTIVE, logout thu hồi token | AuthService, session trong process; không lưu password plaintext trong DB |
| Admin | Liệt kê/block/unblock users, disable class; không tự có quyền chấm bài | PermissionService + AdminService |
| Lớp | Teacher tạo, mã tự sinh 6 ký tự; OPEN vào ngay, APPROVAL chờ duyệt; Owner/Co-owner duyệt; chỉ Owner cấp/thu hồi Co-owner | ClassService, FK/UNIQUE, transaction |
| Assignment | Owner tạo/xem/sửa/xóa DRAFT, giao một số Student hoặc 0=toàn bộ eligible; publish và recipients nguyên tử | ActivityService, eligibility và Owner theo lớp |
| Nộp/chấm | Student được giao nộp nhiều attempt; PUBLISHED nhận muộn, CLOSED chặn; Owner chấm 0..max_score, feedback | SubmissionService, UNIQUE attempt, transaction/savepoint |
| Kết quả | Student chỉ xem bài mình; Owner/Co-owner xem trạng thái lớp, không lộ điểm/nội dung người khác qua status | Guard session + JDBC scope |
| Quiz | Soạn câu/option khi DRAFT; publish khi đúng một answer key/câu và tổng points đúng; Student không thấy answer key; submit tự chấm từ DB | QuizService + ActivityService, FK ghép option/question, transaction |
| Học liệu | Owner/Co-owner tạo và chia sẻ; thành viên ACTIVE đọc; unshare giữ document và link lớp khác | DocumentService, PK class_documents |
| Báo cáo | 20 query SELECT/CTE, scope session; missing/late/latest grade/average | ReportService đọc catalogue 03, SQL guard + PreparedStatement |
| SQL permissions | App non-superuser; login DB Student thật chỉ đọc view an toàn, REVOKE/GRANT chứng minh bằng SQLState | DclService, SQL 04/05/object_grants |

Actor luôn từ AuthService session; target IDs chỉ định đối tượng, không thay actor. Co-owner luôn system STUDENT, quyền phụ thuộc membership của từng lớp. Admin không có bypass để đọc/chấm lớp bất kỳ. Console kiểm tra quyền trước form; khi cần xác định scope chỉ hỏi Class/Activity/Recipient ID tối thiểu rồi mới hỏi nội dung.

## Dữ liệu, SQL và transaction

`00_create_database.sql` do DB admin tạo **database/account mới**; `01_schema.sql` và `02_seed.sql` bằng account app owner. File 03 là query chỉ đọc. File 05 (DB admin, chỉ `_test`) include 04 và object_grants bằng app owner. File 06 là ví dụ transaction tùy chọn: SAVEPOINT, CHECK failure, ROLLBACK; không phải bước cài và không commit sửa đổi.

DB đảm bảo PK/FK/UNIQUE/CHECK theo [erd.md](erd.md). Service bảo đảm điều kiện chéo bảng, khóa/kiểm tra quyền trong cùng transaction và rollback khi lỗi. Các service giữ transaction caller, dùng savepoint nếu caller đã tắt autoCommit. DCL cần hiệu lực giữa các connection nên commit trên connection app riêng, không commit công việc đang dở của caller.

Điểm trung bình lấy latest GRADED của mỗi recipient, không nhân đôi attempts, không coi chưa nộp là 0. Bài nộp đúng deadline không muộn; NULL deadline không muộn. Thiếu điểm hiển thị no graded submissions. Dữ liệu test tay có thể khác seed và được giữ nguyên, không reset để ép expected.

## Kiểm thử và giới hạn

Gate cuối kiểm đủ **63 ca bắt buộc T01..T20**, JDBC thật, không mock/skip. T20 chạy Main trong process Java thật: tạo lớp → xin vào → duyệt → giao → nộp → chấm 9 → Student xem kết quả, sau đó SELECT độc lập đối chiếu. Ca nhập sai/Co-owner không được chấm phải thoát sạch và giữ score 701=8. Test adapter reset chỉ database `_test` được cấu hình cho gate; không chạy gate trên DB đang lưu test tay của người dùng.

Đóng gói được kiểm chứng riêng bằng giải nén vào thư mục có khoảng trắng, dựng database `_test` mới từ SQL trong gói, sửa properties và chạy bin/learnclass/Main.class; thử lỗi cấu hình/kết nối và build lại chỉ bằng JDK. Đường dẫn, SHA-256, phiên bản công cụ, output thực tế và hạn chế xác minh được ghi trong báo cáo bàn giao sau khi chạy, không suy ra PASS từ việc đã viết code.

Phạm vi là demo môn Database: URL học liệu/bài nộp là chuỗi mô phỏng, không upload/download; console một session, không có web/API; SQL group profiles không thay thế quyền lớp Java; không triển khai production hardening, migration tự động hoặc server đa người dùng. Chưa khẳng định đã thử trên máy khác/hệ điều hành khác nếu không có bằng chứng thực tế.
