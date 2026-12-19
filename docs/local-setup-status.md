# LearnClass trên máy này — đã thiết lập ngày 19/12/2026

VS Code đã mở đúng `C:\LearnClass-demo`. Java kết nối JDBC thành công tới `learnclass_demo_test` tại `localhost:5432`, dùng role `learnclass_demo_app`. Mật khẩu role này đã được đặt lại theo yêu cầu và đồng bộ trong file cấu hình cục bộ; báo cáo không chứa mật khẩu DB.

## Cách chạy

Trong VS Code, mở Run and Debug và chọn:

- **Run LearnClass**: mở chương trình với menu nghiệp vụ.
- **Demo JDBC (2 phut)**: trình diễn kết nối, COUNT, JOIN/GROUP BY và PreparedStatement có tham số trên terminal. Có khoảng nghỉ để đọc câu lệnh và kết quả.

Hoặc mở terminal PowerShell tại thư mục dự án và chạy `./run.ps1`. Script này thiết lập UTF-8 cho chính phiên console trước khi mở Java, phù hợp khi terminal Windows mới khởi tạo với code page 437. Đây là cách khuyến nghị để dùng menu có dữ liệu tiếng Việt. Khi sửa mã nguồn, chạy `./build.ps1` trước. Không cần nạp lại schema hoặc seed.

## Tài khoản ứng dụng đã kiểm tra

| Tài khoản | Vai trò | Mật khẩu ứng dụng |
|---|---|---|
| teacher01@assessment.test.local | TEACHER, sở hữu các lớp 105/106/107 | 123456 |
| student0001@assessment.test.local | STUDENT, thuộc bộ dữ liệu mới | 123456 |

Các tài khoản seed gốc `owner.a@test.local` và `member@test.local` trong database đã dùng trước đây không nhận mật khẩu mẫu `123456`. Bản thiết lập này giữ nguyên các tài khoản đó và dùng tài khoản thuộc bộ dữ liệu mới để kiểm tra. Mật khẩu ứng dụng trong bảng này khác mật khẩu PostgreSQL dùng bởi JDBC.

## Môi trường

- JDK 25.0.2; script build dùng `javac --release 17`.
- PostgreSQL 18.4, service đang chạy.
- PostgreSQL JDBC Driver 42.7.8 trong `lib/`.
- Các extension Java trong VS Code đã có, Java language server đã Ready.
- Đã cấu hình JDK, source `src`, output `bin`, driver và terminal UTF-8 trong `.vscode/`.
- Java và script chạy được cấu hình UTF-8 cho stdout/stderr để hiển thị đúng tiếng Việt.
- Role JDBC không có quyền superuser, tạo database hoặc tạo role.

## Dữ liệu đã đối chiếu

Database ban đầu chỉ có 8 users, 4 lớp và chưa có bộ assessment. Đã nạp `07_seed_large.sql` đúng một lần, bằng role sở hữu bảng. Script kết thúc COMMIT; schema và seed gốc không bị nạp lại.

| Bảng | Số dòng |
|---|---:|
| users | 1.220 |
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

Có 1.200 sinh viên và 12 giảng viên trong namespace assessment. Cả 6 chỉ số `invalid_*` trong `assessment_seed_check.sql` đều bằng 0.

## Kết quả chạy thử

- Build source thành công.
- **38 kiểm tra chức năng đạt**, bao gồm đủ 20 báo cáo SQL, đăng nhập Teacher/Student của bộ dữ liệu mới và các kiểm tra phạm vi truy cập. Dùng `tools/VerifySetup.java`; chỉ truy vấn đọc, không thay dữ liệu nghiệp vụ.
- Chương trình `learnclass.Main` đã đăng nhập Teacher, xem current session, chạy báo cáo My active classes trả đúng 3 lớp, rồi thoát bình thường.
- `JdbcDemo` đã kết nối thật, hiển thị metadata, thống kê dữ liệu, JOIN/GROUP BY và truy vấn có tham số `class_id=105`.
- Menu 14 DCL là phần tùy chọn riêng trong hướng dẫn, không thuộc bản trình diễn JDBC này.

Bằng chứng:

- [38 kiểm tra](../artifacts/setup-verification.txt)
- [Menu chính và báo cáo](../artifacts/console-smoke-test.txt)
- [Toàn bộ đầu ra JDBC](../artifacts/jdbc-demo-output.txt)
- [Video khoảng 2 phút](../artifacts/LearnClass_JDBC_demo_2phut.mp4)

Video cuối đã được kiểm tra giải mã: **120 giây, 1.800 frame, 15 fps, H.264, 1920 × 1032**, không có âm thanh. Hình quay trực tiếp VS Code thể hiện mã nguồn, kết nối JDBC thành công, câu SQL, kết quả JOIN bằng tiếng Việt và thông báo hoàn tất. Không hiển thị cấu hình có mật khẩu. Khi pgAdmin yêu cầu đăng nhập lại tài khoản app, dùng mật khẩu DB mới đã chọn.
