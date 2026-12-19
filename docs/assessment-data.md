# Task 1. Dữ liệu mẫu chấm điểm LearnClass

Chọn `users` làm bảng chính để đối chiếu yêu cầu ít nhất 1.000 dòng. Bộ dữ liệu bổ sung 1.200 sinh viên và 12 giảng viên giả lập. Sinh viên có hai lượt thành viên lớp, gồm các tình trạng đang học, chờ duyệt, bị từ chối, bị khóa và đã rời lớp. Bài tập và Quiz đi cùng dữ liệu giao bài, lượt nộp, đáp án và điểm để làm được các truy vấn theo lớp, bài, vai trò và hạn nộp.

`password_hash` và cơ chế PBKDF2 của Java giữ nguyên. Các tài khoản mới dùng chung hash của mật khẩu công khai `123456`, chỉ dành cho bộ dữ liệu demo. Dữ liệu nhận diện dùng miền `assessment.test.local` và mã lớp `LC0001` đến `LC0030`.

## Nạp và kiểm tra

1. Chuẩn bị database demo riêng theo [hướng dẫn cài đặt](quickstart.md). Nạp `01_schema.sql` và `02_seed.sql` trên database mới. Nếu đang dùng database demo riêng đã nạp hai file này, bắt đầu từ bước 2.
2. Kết nối đúng database bằng account sở hữu bảng. Mở `sql/07_seed_large.sql` trong Query Tool của pgAdmin và chạy toàn bộ file một lần. Kết quả cuối phải là `COMMIT`. File chỉ bổ sung dữ liệu trong một transaction và chặn lần chạy thứ hai.
3. Mở `sql/checks/assessment_seed_check.sql` và chạy. Các mục `invalid_*` phải bằng 0. Bảng dưới đây là kết quả khi nạp ngay sau seed gốc trên database trống. Khi đã tạo thêm dữ liệu thủ công, tổng số có thể cao hơn.
4. Mở `run.ps1` với cấu hình trỏ đến database vừa nạp. Chọn **1 Login**, nhập `student0001@assessment.test.local` và `123456`. Mong đợi `Login OK` với vai trò `STUDENT`. Chọn menu **6 → 2** để xem các lớp của sinh viên. ID do database sinh.

Cũng có thể chạy bằng psql từ thư mục LearnClass-demo. Thay database, account, host và port bằng thông tin kết nối của bạn.

```powershell
psql -X -h localhost -p 5432 -U learnclass_demo_app -d learnclass_demo_test -v ON_ERROR_STOP=1 -f sql/07_seed_large.sql
psql -X -h localhost -p 5432 -U learnclass_demo_app -d learnclass_demo_test -v ON_ERROR_STOP=1 -f sql/checks/assessment_seed_check.sql
```

| Bảng | Số dòng sau nạp |
|---|---:|
| **users** | **1.220** |
| classes | 34 |
| class_members | 2.406 |
| activities | 306 |
| activity_recipients | 18.788 |
| submissions | 17.084 |
| quiz_questions | 454 |
| quiz_options | 1.808 |
| quiz_answers | 28.440 |
| documents | 49 |
| class_documents | 118 |

## Kết quả thực chạy

PostgreSQL 18, database cô lập `learnclass_assessment_test`, account JDBC `lc_assessment_app` không phải superuser. Đã cài schema và seed gốc, nạp dữ liệu lớn, chạy báo cáo kiểm tra và đăng nhập từ Java console qua JDBC. Không tìm thấy lượt giao sai phạm vi, câu hỏi sai số lựa chọn, Quiz sai tổng điểm, bài nộp ngoài thang điểm hay đáp án thuộc sai Quiz. Điểm Quiz khớp lựa chọn đã lưu. Thử chạy lần thứ hai bị từ chối và số user vẫn là 1.220.

Đầu ra PostgreSQL và Java được lưu trong `dist/task1-validation/`. Người dùng đã xác nhận kiểm tra dữ liệu các bảng. Bộ SQL cá nhân ở [sql/individual](../sql/individual/README.md).
