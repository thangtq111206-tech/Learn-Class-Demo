# LearnClass — Java console + PostgreSQL

Bản demo môn Database Lab, 11 bảng. Clone repository hoặc giải nén toàn bộ ZIP rồi mở thư mục dự án. Cần Windows PowerShell, **JDK 17+**, **PostgreSQL 17+**; không cần Maven/Python để chạy hoặc build source.

## Cấu trúc

| Đường dẫn | Nội dung |
|---|---|
| `src/learnclass/` | Toàn bộ source Java, giữ package learnclass |
| `bin/learnclass/` | File .class sinh ra khi build cho Java 17; không đưa vào Git |
| `lib/` | PostgreSQL JDBC 42.7.8 và giấy phép |
| `sql/` | Database/schema/seed, truy vấn, quyền và transaction demo |
| `diagram/` | Hai file draw.io và năm SVG xem bằng trình duyệt |
| `config/` | application.properties.example để tự cấu hình |
| `.vscode/` | Source path, output path, driver và cấu hình chạy tương đối |
| `docs/` | Cài đặt, luồng demo, ERD, báo cáo và phân quyền |
| `build.ps1`, `run.ps1` | Biên dịch vào bin và mở console |
| `PACKAGE-MANIFEST.json` | Nguồn đầu vào, kích thước và SHA-256 của gói ZIP gốc; không phải manifest của checkout hiện tại |
| `artifacts/` | Video JDBC và kết quả kiểm tra đã lưu |

## Cài và chạy

**Trên máy này (đã cấu hình ngày 19/12/2026):** dùng `teacher01@assessment.test.local` hoặc `student0001@assessment.test.local`, mật khẩu ứng dụng `123456`. Mở VS Code, chọn **Run LearnClass** để dùng menu hoặc **Demo JDBC (2 phut)** để xem kết nối và truy vấn trực tiếp trên terminal. Xem [kết quả kiểm tra và tài khoản hiện tại](docs/local-setup-status.md). Các tài khoản seed gốc trong database đã dùng trước đây không nhận mật khẩu mẫu trong hướng dẫn; bản thiết lập này giữ nguyên các tài khoản đó.

Người dùng lần đầu: đọc [hướng dẫn Word từng bước](docs/LearnClass_Huong_dan_su_dung.docx), hoặc [bản Markdown](docs/LearnClass_Huong_dan_su_dung.md). Tài liệu chỉ rõ cách dùng pgAdmin tạo account/database, chạy 01 rồi 02, kiểm tra dữ liệu, mở terminal và sử dụng từng số menu.

Làm theo [hướng dẫn cài đặt](docs/quickstart.md): tạo **database/account mới** bằng SQL 00, nạp 01/02 bằng account app không phải superuser, rồi copy cấu hình mẫu và điền host/port/database/user/password của máy bạn. Không nạp lại schema/seed vào database đang có dữ liệu.

Nếu lấy dự án từ GitHub:

```powershell
git clone https://github.com/thangtq111206-tech/Learn-Class-Demo.git
cd Learn-Class-Demo
```

Sau khi tạo database/account và nạp dữ liệu theo hướng dẫn, chạy tại thư mục dự án. Chỉ copy file cấu hình ở lần thiết lập đầu tiên; giữ nguyên file đang dùng nếu đã có:

```powershell
Copy-Item config/application.properties.example config/application.properties
notepad config/application.properties
.\build.ps1
.\run.ps1
```

Repository không chứa database PostgreSQL đang chạy hoặc mật khẩu DB trên máy người dùng. File `config/application.properties` được Git bỏ qua; file mẫu `.example` được đưa lên để mỗi máy tự cấu hình. File `.class` trong `bin/` cũng được bỏ qua, vì vậy cần build sau khi clone.

Tài khoản ứng dụng `owner.a@test.local` / **123456**. Đây là password demo ứng dụng; password PostgreSQL do người nhận tự đặt.

Để chuẩn bị dữ liệu chấm điểm với `users` làm bảng chính, nạp thêm `sql/07_seed_large.sql` sau schema và seed ban đầu. Xem [hướng dẫn và kết quả kiểm tra dữ liệu mẫu](docs/assessment-data.md).

Bộ 20 câu SQL cho mỗi thành viên của nhóm gồm ba file tại [sql/individual](sql/individual/README.md), kèm hướng dẫn thực hành và kiểm chứng kết quả.

## Sửa source và build

```powershell
.\build.ps1
.\run.ps1
```

Build biên dịch tất cả `src/**/*.java` bằng `javac --release 17`, thay bin sau khi compile thành công. Package vẫn là learnclass; không chuyển source ra khỏi thư mục package. Từ terminal ở gốc gói có thể chạy trực tiếp:

```powershell
java "-Dfile.encoding=UTF-8" -cp "bin;lib/*" learnclass.Main
```

## Mở trong VS Code

Open Folder → chọn thư mục LearnClass-demo, cài Extension Pack for Java nếu cần. `.vscode/settings.json` nhận src/bin/lib bằng đường dẫn tương đối; sau khi điền properties, mở `src/learnclass/Main.java` → Run Java hoặc cấu hình **Run LearnClass**. Không cần VS Code nếu chạy bằng PowerShell. Phần chạy từ IDE chưa được kiểm chứng tự động; build/run qua PowerShell có bằng chứng riêng.

[Kịch bản demo và expected](docs/demo-walkthrough.md) · [Sơ đồ](diagram/README.md) · [ERD](docs/erd.md) · [Báo cáo](docs/report.md) · [20 query](docs/report-queries.md) · [DCL tùy chọn](docs/postgresql-permissions.md).

Đây là gói source/runtime để gửi bạn học. Bộ Maven/JUnit/gate, kế hoạch và lịch sử kiểm thử được giữ ở dự án phát triển, không cần cho việc chạy gói này. Không gửi config/application.properties thật hoặc dữ liệu PostgreSQL cho người khác. Bản Windows được kiểm chứng bằng giải nén mới trên cùng máy; chưa xác nhận máy/hệ điều hành khác.
