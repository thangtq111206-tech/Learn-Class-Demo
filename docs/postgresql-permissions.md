# T19 — Demo phân quyền PostgreSQL

Menu chính **14 PostgreSQL permissions demo (Admin)** chỉ mở cho tài khoản **Admin ACTIVE của ứng dụng**. Đây là demo quyền SQL trên database riêng có hậu tố `_test`. Các chức năng lớp/bài tập/quiz vẫn kiểm tra session và quan hệ Owner/Co-owner/Member trong Java như trước.

## Hai lớp tài khoản

| Tài khoản/role | Dùng ở đâu | Quyền trong demo |
|---|---|---|
| `admin@test.local` | Login console; mật khẩu demo `123456` | Mở menu 14; không phải PostgreSQL superuser |
| Account JDBC ứng dụng, mặc định `learnclass_test_runner` | Biến `LEARNCLASS_TEST_DB_*` | Sở hữu bảng/view; NOSUPERUSER, NOCREATEROLE; có thể GRANT/REVOKE quyền SELECT trên view mình sở hữu |
| `learnclass_bootstrap` của cluster test, hoặc `postgres` trên máy người nhận | Chỉ chạy `psql` bootstrap một lần | Tạo role/login bằng `05_permissions.sql`; không cấu hình account này cho Java |
| `db_student` | PostgreSQL group NOLOGIN | USAGE public và SELECT `v_public_users`; không SELECT bảng gốc, không ghi dữ liệu |
| `db_student_login` | Kết nối JDBC/psql riêng thật | LOGIN, kế thừa `db_student`; không superuser/CREATEROLE/CREATEDB/BYPASSRLS; không được SET ROLE db_teacher/db_admin |
| `db_teacher` | Group NOLOGIN, minh họa quyền SQL | Đọc view, classes, activities, quiz_questions, quiz_options; không có quyền ghi |
| `db_admin` | Group NOLOGIN, minh họa quyền SQL | Đọc view và một số bảng lớp/bài nộp/học liệu; không có quyền ghi hay SELECT users.password_hash |

Các group SQL là profile minh họa, không phải triển khai đầy đủ quyền theo từng lớp. Không dùng `db_teacher` thay tài khoản Teacher của console. Mật khẩu DB Student được sinh riêng và lưu cục bộ; **không phải 123456**. Java luôn mở kết nối mới với login DB Student thật khi chạy probe; không giả SQLState và không SET ROLE từ account ứng dụng.

`v_public_users` có đúng 5 cột `user_id, full_name, email, system_role, status`, không có `password_hash`. View dùng quyền của owner để đọc bảng gốc, nên Student được SELECT view mà không cần SELECT users. Các truy vấn thử chỉ là whitelist cố định; probe UPDATE có `WHERE false` để không sửa hàng nào ngay cả khi quyền bị cấu hình sai.

## Cài từ ZIP trên máy người nhận

Làm theo [quickstart.md](quickstart.md), mục DCL tùy chọn, để chạy SQL 05 và điền dcl.db.*. Gói gửi bạn học dùng run.ps1 ở gốc gói. Các helper scripts/env.ps1, test-env.ps1 và dcl-env.ps1 bên dưới chỉ có trong dự án phát triển.

## Chuẩn bị trên cluster test cục bộ của dự án phát triển

PowerShell tại gốc dự án; thoát console cũ trước:

```powershell
. .\scripts\env.ps1
. .\scripts\test-env.ps1
. .\scripts\dcl-env.ps1 -Bootstrap
. .\scripts\run-console.ps1 -TestDatabase
```

`test-env.ps1` giữ database đã có; **không nạp lại schema/seed khi đã có 11 bảng**. `dcl-env.ps1 -Bootstrap` dùng psql với admin của cluster test sẵn có, chỉ tạo group/login/view/ACL; không DROP/reset/INSERT/UPDATE/DELETE dữ liệu nghiệp vụ. Không cần Full Access hoặc chạy terminal bằng Windows Administrator.

Đây là thao tác DCL bạn chủ động chạy trên DB test 55432 của mình. Trước bàn giao, assistant chỉ kiểm chứng thay đổi trên cluster riêng 55433 và SELECT kiểm tra DB của bạn. Nếu script báo trùng role không do dự án quản lý, dừng và đọc log `.cache/postgresql-test/dcl-setup-output.txt`; không xóa role cũ. Role PostgreSQL có phạm vi toàn cluster nên script đánh dấu DB/owner, từ chối tái sử dụng role cùng tên của DB khác.

Lần sau chỉ cần env + test-env + run-console; test-env tự nạp DCL profile đã tồn tại, không tự tạo role hay cấp lại quyền. Có thể dùng `. .\scripts\dcl-env.ps1` để kiểm tra login. Chỉ dùng `-Bootstrap` khi cài hoặc muốn phục hồi bộ quyền ban đầu. Script giữ nguyên các hàng dữ liệu và chỉ thay ACL của 4 role demo do nó quản lý; không REVOKE từ PUBLIC/app/account khác. Nếu quyền thừa được kế thừa từ PUBLIC thì setup từ chối thay vì âm thầm sửa quyền đó.

## Test tay trong console

Login `admin@test.local` / `123456`, chọn **14**. Mỗi option một dòng, 0 cuối:

| Thứ tự | Chọn | Expected |
|---|---|---|
| 1 | 1 Inspect | DB user là account ứng dụng, `superuser=false`, `createRole=false`; 5 cột view không có hash |
| 2 | 2 SELECT view | `OK, SQLState=00000, stage=QUERY, DB user=db_student_login`; count bằng số user hiện tại (seed sạch 8) |
| 3 | 3 Answer keys | `DENIED, SQLState=42501, stage=QUERY`; không in đáp án |
| 4 | 4 users.password_hash | `DENIED, SQLState=42501, stage=QUERY`; không in hash |
| 5 | 5 UPDATE | `DENIED, SQLState=42501, stage=QUERY`; không thay dữ liệu |
| 6 | 6 REVOKE rồi 2 | REVOKE OK; SELECT view ngay sau đó bị `DENIED, SQLState=42501, stage=QUERY` |
| 7 | 7 GRANT rồi 2 | GRANT OK; SELECT view trở lại `OK, SQLState=00000` |
| 8 | 0, menu chính 3 rồi login Student/Teacher, chọn 14 | DENIED ngay, lý do cần active application Admin; không hỏi DCL choice |

Luôn kết thúc bằng **7 GRANT** để lần demo sau đọc view được. REVOKE chỉ áp dụng DB Student; login Student của console vẫn dùng account JDBC ứng dụng và quy tắc nghiệp vụ. `stage=CONNECT`/SQLState `28P01` là lỗi cấu hình login, **không phải PASS cho ca bị từ chối SELECT**. Thiếu view (42P01), config hoặc role cũng không phải kết quả phân quyền mong muốn.

Đối chiếu metadata chỉ đọc với account ứng dụng:

```powershell
$env:PGPASSWORD=$env:LEARNCLASS_TEST_DB_PASSWORD
try {
  psql -X -w -h 127.0.0.1 -p 55432 -U $env:LEARNCLASS_TEST_DB_USER -d learnclass_test -v ON_ERROR_STOP=1 -f sql/checks/t19_manual_readonly.sql
} finally { Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue }
```

Để thấy quyền SQL trực tiếp ngoài Java, dùng DB Student sau khi GRANT:

```powershell
$env:PGPASSWORD=$env:LEARNCLASS_DCL_DB_PASSWORD
try {
  psql -X -w -h 127.0.0.1 -p 55432 -U $env:LEARNCLASS_DCL_DB_USER -d learnclass_test -c 'SELECT current_user,session_user; SELECT count(*) FROM public.v_public_users;'
  psql -X -w -h 127.0.0.1 -p 55432 -U $env:LEARNCLASS_DCL_DB_USER -d learnclass_test -v VERBOSITY=verbose -c 'SELECT is_correct FROM public.quiz_options;'
} finally { Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue }
```

Lệnh thứ hai cố ý lỗi **42501 permission denied for table quiz_options**; psql trả mã khác 0 là đúng cho truy vấn này. Không cần chạy gate để test tay; gate reset fixture nên chỉ chạy trên DB riêng dành cho kiểm thử.

## Dựng trên PostgreSQL riêng của bạn học

SQL không phụ thuộc cache của máy tác giả. Dùng **PostgreSQL 17+** cho toàn bộ setup của dự án (T19 dùng membership options INHERIT/SET; đã kiểm chứng PostgreSQL 18.6). Tạo database `_test` riêng theo docs/install.md: `00_create_database.sql` chạy bằng DB admin, `01_schema.sql` và `02_seed.sql` chạy bằng account app owner không superuser. Không nạp seed vào DB đã có dữ liệu chỉ để thêm T19.

Sau đó đặt mật khẩu DB Student riêng có ít nhất 20 ký tự trong `LEARNCLASS_DCL_DB_PASSWORD`, ví dụ nhận qua prompt thay vì ghi file/Git:

```powershell
$lcDclSecret=Read-Host 'New dedicated DB Student password (20+ chars)' -AsSecureString
$env:LEARNCLASS_DCL_DB_PASSWORD=[System.Net.NetworkCredential]::new('', $lcDclSecret).Password
# psql hỏi mật khẩu quản trị DB; không phải cấp quyền Windows Administrator.
psql -X -h localhost -p 5432 -U postgres -d learnclass_test -v ON_ERROR_STOP=1 -f sql/05_permissions.sql
```

File 05 tự lấy **database owner**, tạo group/login rồi SET ROLE owner để include **04_views_routines.sql** và **dcl/object_grants.sql** trong cùng transaction. Owner DB phải cũng là owner bảng do 01 tạo. Không chạy 04 trước bằng postgres (sai owner), không sửa app account thành superuser. Không cần chạy riêng 04 hoặc object_grants khi dùng 05. Các file 03 báo cáo chạy riêng, không phải migration. DCL setup lặp lại được với role/view mang đúng marker; không DROP các đối tượng trùng tên ngoài dự án.

Set `LEARNCLASS_TEST_DB_URL/USER/PASSWORD` bằng account app owner, và thêm:

```powershell
$env:LEARNCLASS_DCL_DB_URL=$env:LEARNCLASS_TEST_DB_URL
$env:LEARNCLASS_DCL_DB_USER='db_student_login'
# LEARNCLASS_DCL_DB_PASSWORD giữ giá trị đã đưa vào 05 ở terminal này.
. .\scripts\run-console.ps1 -TestDatabase
```

Hai JDBC URL phải trùng nhau chính xác; host/port/database phải là DB test vừa cài. Java không dùng account postgres. Không dùng `test-env.ps1`/`dcl-env.ps1` cho server riêng vì hai helper đó quản lý cluster cục bộ của dự án.

## File và kiểm chứng

- `sql/04_views_routines.sql`: view an toàn, không có routine mới.
- `sql/05_permissions.sql`: bootstrap group/login bằng psql, transaction toàn bộ setup.
- `sql/dcl/object_grants.sql`: quyền đối tượng bằng app owner, dùng lại cho fixture acceptance test.
- `DclService.java`: JDBC thật; GRANT/REVOKE bằng fresh app connection để không commit/rollback transaction caller; probe DB Student không in giá trị secret.
- `T19DclTest.java`: giữ 3 ca bắt buộc, bổ sung identity/view columns/secret/DML/SET ROLE/GRANT restore; gate T01..T19 là 60 ca.

Tài liệu PostgreSQL chính thức: [GRANT](https://www.postgresql.org/docs/18/sql-grant.html), [role membership](https://www.postgresql.org/docs/18/role-membership.html), [view privileges](https://www.postgresql.org/docs/18/rules-privileges.html). Đây là demo T19; việc đóng ZIP/build bản phát hành mới thuộc T20 sau khi bạn duyệt.
