# Cài bản demo trên máy bạn học

Muốn làm theo từng nút trong pgAdmin và console: xem [hướng dẫn Word chi tiết](LearnClass_Huong_dan_su_dung.docx) hoặc [bản Markdown](LearnClass_Huong_dan_su_dung.md). Hướng dẫn bên dưới dùng psql để cài nhanh; chỉ chọn một cách tạo database, không tạo lại sau khi đã cài bằng pgAdmin.

Giải nén **toàn bộ LearnClass-demo.zip**, giữ src/bin/lib/sql/config/diagram cùng nhau. Cần Windows PowerShell, **JDK 17+**, **PostgreSQL 17+** đang chạy. Chạy/build source không cần Maven/Python, không cần Windows Administrator/Full Access. Đặt `java`, `javac`, `psql` trên PATH terminal theo đường dẫn cài của máy bạn; có thể đặt JAVA_HOME. Các lệnh bên dưới chạy trong gói dist/LearnClass-demo đã giải nén; dự án phát triển vẫn dùng scripts/build.ps1 và scripts/run.ps1. Không cần scripts/env.ps1 của môi trường phát triển Maven.

## Tạo DB mới từ SQL

Mở terminal tại gốc gói. Hai tên ví dụ phải chưa tồn tại. Khi script báo trùng DB/role, chọn cặp tên khác, không DROP dữ liệu cũ. Account postgres chỉ dùng để tạo DB một lần, **không dùng cho Java**.

```powershell
$lcAppSecret=Read-Host 'New app DB password (12+ characters)' -AsSecureString
$env:LEARNCLASS_BOOTSTRAP_PASSWORD=[System.Net.NetworkCredential]::new('', $lcAppSecret).Password
psql -X -h localhost -p 5432 -U postgres -d postgres -v db_name=learnclass_demo_test -v app_user=learnclass_demo_app -f sql/00_create_database.sql
if ($LASTEXITCODE -ne 0) { throw 'Database bootstrap failed; stop here' }
```

psql hỏi password quản trị PostgreSQL. Nạp schema/seed bằng app owner mới:

```powershell
$env:PGPASSWORD=$env:LEARNCLASS_BOOTSTRAP_PASSWORD
try {
  psql -X -w -h localhost -p 5432 -U learnclass_demo_app -d learnclass_demo_test -v ON_ERROR_STOP=1 -f sql/01_schema.sql
  if ($LASTEXITCODE -ne 0) { throw 'Schema failed; stop here' }
  psql -X -w -h localhost -p 5432 -U learnclass_demo_app -d learnclass_demo_test -v ON_ERROR_STOP=1 -f sql/02_seed.sql
  if ($LASTEXITCODE -ne 0) { throw 'Seed failed; stop here' }
} finally { Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue }
```

01/02 chỉ nạp **một lần trên DB trống**. Cập nhật Java/thêm DCL vào DB đang dùng thì giữ dữ liệu hiện tại. 03 là query chỉ đọc; 06 là demo ROLLBACK tùy chọn, không phải bước cài. Không chạy acceptance gate trên DB lưu test tay.

## Cấu hình và chạy

```powershell
Copy-Item config/application.properties.example config/application.properties
notepad config/application.properties
```

Sửa `db.url=jdbc:postgresql://localhost:5432/learnclass_demo_test`, `db.user=learnclass_demo_app`, `db.password=` password app vừa đặt. UTF-8, cú pháp Java properties; nếu password có backslash thì viết `\\`. Không gửi file thật lên Git/ZIP; chỉ gửi `.example` không có secret.

```powershell
.\run.ps1
```

Login ứng dụng `owner.a@test.local` / **123456**, khác password PostgreSQL. [Luồng demo](demo-walkthrough.md). Script tự chuyển working directory về gói để tìm sql/03_queries.sql, kể cả khi gọi từ thư mục khác. Bản .class trong bin cần sql/lib đi kèm; giữ toàn bộ thư mục giải nén.

Build lại source chỉ cần JDK, không tải dependency:

```powershell
.\build.ps1
.\run.ps1
```

Driver 42.7.8 và licenses đã trong lib; classfile Java 17 (`--release 17`). Nếu chính sách máy tổ chức chặn script, dùng terminal/chính sách được quản trị cho phép hoặc lệnh tương đương từ gốc gói: `java -cp "bin;lib/*" learnclass.Main`.

Biến môi trường LEARNCLASS_DB_*, LEARNCLASS_TEST_DB_*, LEARNCLASS_DCL_DB_* ưu tiên hơn property tương ứng. Để thử properties độc lập, dùng terminal mới không nạp test-env. `run.ps1 -Config <path>` chọn file khác. `-TestDatabase` đọc test.db.url/user/password và chỉ chấp nhận DB `_test`; không tự reset.

## DCL tùy chọn

CRUD/quiz/học liệu/báo cáo không cần SQL groups. Muốn menu **14**, trên DB `_test` riêng:

```powershell
$lcStudentSecret=Read-Host 'New DB Student password (20+ characters)' -AsSecureString
$env:LEARNCLASS_DCL_DB_PASSWORD=[System.Net.NetworkCredential]::new('', $lcStudentSecret).Password
psql -X -h localhost -p 5432 -U postgres -d learnclass_demo_test -v ON_ERROR_STOP=1 -f sql/05_permissions.sql
```

05 include 04 và dcl/object_grants bằng app owner. Điền test.db.* trùng db.*, dcl.db.url trùng URL app, dcl.db.user=db_student_login, dcl.db.password bằng mật khẩu Student vừa đặt. Chạy `run.ps1 -TestDatabase`, login application Admin; kết thúc REVOKE bằng 7 GRANT.

SQL role có phạm vi toàn cluster. Nếu db_admin/db_teacher/db_student/db_student_login thuộc DB khác/phần mềm khác, script dừng/rollback, không xóa role cũ. Dùng cluster demo riêng nếu cần dựng nhiều DB DCL. [Chi tiết](postgresql-permissions.md). Không dùng helper test-env/dcl-env cho server riêng; các helper đó quản lý cluster local của dự án.

## Lỗi thường gặp

| Thông báo / SQLState | Xử lý |
|---|---|
| Missing bin/learnclass/Main.class | Chạy build.ps1 với JDK 17+ |
| Configuration/input: Set ... | Copy .example và điền property hoặc env tương ứng |
| 08001 / 08006 | Kiểm tra PostgreSQL, host, port, database |
| 28P01 | Sai password DB, không dùng 123456 thay password PostgreSQL |
| 42P01 | Kiểm tra 01/02 đã cài đúng DB; riêng view DCL cần 05 |
| 42501 | Thiếu quyền; secret probes và SELECT sau REVOKE cố ý lỗi này, phải stage=QUERY |
| Java refuses superuser | Dùng account app owner do 00 tạo, không phải postgres |

Không reload schema/seed để sửa lỗi kết nối. Bản gói được kiểm chứng từ thư mục giải nén mới trên cùng máy; chỉ khẳng định chạy máy khác khi có xác nhận thực tế.
