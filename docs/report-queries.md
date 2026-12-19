# T18 – Danh mục 20 truy vấn

Source SQL dùng chung: `sql/03_queries.sql`, được ReportService đọc theo các block `-- name`/`-- end` và bind parameters qua JDBC. Chạy console ở thư mục gốc dự án có `sql/`. Không dùng view/routine mới ở T18.

| Menu 13 | SQL name | Phạm vi |
|---|---|---|
| 1 | my_classes | Lớp ACTIVE của actor từ session |
| 2 | class_members | Owner/Co-owner đúng lớp, members ACTIVE |
| 3 | pending_members | Owner/Co-owner đúng lớp, requests PENDING |
| 4 | class_activities | Owner/Co-owner; Student Co-owner không thấy metadata DRAFT |
| 5 | activity_recipients | Owner/Co-owner đúng activity/lớp |
| 6 | missing_submissions | NOT EXISTS lượt SUBMITTED/GRADED có submitted_at |
| 7 | late_submissions | Owner/Co-owner; submitted_at > deadline, không có score/content |
| 8 | submission_counts | Đếm mỗi recipient một lần, không đếm trùng attempts |
| 9 | average_grade | Chỉ Owner; latest GRADED mỗi recipient |
| 10 | latest_grades | Chỉ Owner; từng latest GRADED |
| 11 | grade_distribution | Chỉ Owner; nhóm điểm theo % max_score |
| 12 | class_grade_summary | Chỉ Owner; trung bình từng activity |
| 13 | my_submission_history | Student, tất cả attempts đã nộp của chính mình |
| 14 | my_latest_grades | Student, latest GRADED của chính mình |
| 15 | my_assigned_activities | Student, activities được giao của chính mình |
| 16 | class_documents | Owner hoặc Student/membership ACTIVE đúng lớp |
| 17 | my_created_documents | Actor tạo tài liệu, còn quản lý ít nhất một lớp ACTIVE |
| 18 | frequent_document_creators | Owner/Co-owner; tác giả có >=2 tài liệu chia sẻ trong lớp |
| 19 | activities_without_recipients | Owner/Co-owner, NOT EXISTS recipient; DRAFT chỉ Owner |
| 20 | daily_submission_counts | Owner/Co-owner; đếm lượt theo ngày Việt Nam và trạng thái |

## Quy tắc dữ liệu

- Actor luôn từ session. Tên report thuộc whitelist; class/activity ID là số bind bằng PreparedStatement, không nối input thành SQL.
- Report có preflight theo scope và SQL vẫn có điều kiện actor/class/account/membership ACTIVE. Admin không tự có quyền dạy/xem điểm. Co-owner không được đọc class grade reports dù xem được trạng thái nộp.
- Missing dựa trên recipients đã giao, gồm cả người sau đó rời lớp; IN_PROGRESS hoặc thiếu submitted_at chưa được tính nộp. Thành viên chưa được giao không được tự tính missing.
- Late tính mọi lượt đã nộp, chỉ khi deadline khác NULL và submitted_at > deadline; bằng deadline không muộn. Không so với ngày chạy máy.
- AVG lấy score GRADED mới nhất theo attempt_number DESC/submission_id DESC của mỗi recipient, không trung bình mọi attempts, không lấy điểm cao nhất, không biến missing thành 0. Lượt SUBMITTED mới hơn không che mất điểm đã chấm trước. Không có điểm thì average NULL, không phải 0.
- Queries chỉ SELECT/CTE, không reset/ghi dữ liệu hoặc commit/rollback transaction của caller. File psql chạy trong BEGIN READ ONLY.

## Chạy trực tiếp SQL

Trong gói ZIP, mở console bằng run.ps1 sau khi cài theo docs/quickstart.md. Lệnh psql bên dưới dùng biến môi trường của dự án phát triển; người nhận thay host/port/database/user theo cấu hình máy mình.

```powershell
$env:PGPASSWORD = $env:LEARNCLASS_TEST_DB_PASSWORD
psql -X -w -h 127.0.0.1 -p 55432 -U $env:LEARNCLASS_TEST_DB_USER -d learnclass_test -v actor_id=2 -v class_id=101 -v activity_id=201 -f sql/03_queries.sql
Remove-Item Env:PGPASSWORD
```

`actor_id/class_id/activity_id` trong psql là tham số kiểm tra DB, không phải đăng nhập hoặc cơ chế GRANT/REVOKE. Test quyền ứng dụng bằng console/session thật. Actor 2 là Teacher nên các truy vấn cá nhân Student trả rỗng; đổi actor_id=5 để xem nhóm cá nhân. SQL tự lọc actor nhưng tài khoản JDBC của chủ dự án vẫn là tài khoản DB demo, chưa dùng luồng DCL T19.

Seed sạch: missing bài 201=[4], late class 101=[702], average bài 201=8, lớp của user 5=[101,102], documents lớp 101=[901]. Sau test T12–T17, kết quả thực tế có thể khác đúng theo bài/điểm/tài liệu đã thêm; không reset DB chỉ để ép các con số về seed.
