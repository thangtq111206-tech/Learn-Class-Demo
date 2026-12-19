# LearnClass — Hướng dẫn sử dụng

Từ cài database đến thao tác từng menu trong terminal

Bản hướng dẫn cho người nhận LearnClass-demo.zip, cập nhật ngày 12/12/2026. Làm lần lượt Phần 1–5 để mở ứng dụng lần đầu; sau đó đọc bảng menu hoặc thực hành theo Phần 16. Các tên tiếng Anh được giữ giống console để bạn nhận ra đúng chỗ cần nhập.

## 1. Chuẩn bị thư mục và công cụ

### 1.1. Giải nén và nhận biết các file

1. Chép LearnClass-demo.zip vào máy của bạn. Nhấp phải ZIP → Extract All / Giải nén tất cả.
2. Mở thư mục LearnClass-demo bên trong. Thư mục đúng phải có run.ps1, build.ps1, src, bin, lib, sql, config và docs.
3. Nếu mở bằng VS Code: File → Open Folder → chọn đúng LearnClass-demo; không chỉ mở một file Main.java.
4. Giữ nguyên toàn bộ thư mục. File JDBC trong lib và các truy vấn trong sql cần đi cùng chương trình.

| Công cụ | Dùng để làm gì | Cần chuẩn bị |
|---|---|---|
| PostgreSQL 17 trở lên | Lưu dữ liệu 11 bảng | Cài PostgreSQL Server, ghi lại port và mật khẩu quản trị postgres; server đang chạy |
| pgAdmin 4 | Tạo database, chạy SQL và xem dữ liệu | Dùng kết nối tới PostgreSQL trên máy bạn |
| JDK 17 trở lên | Chạy Java; javac để build khi sửa code | Đặt java và javac trên PATH, hoặc cấu hình JAVA_HOME |
| PowerShell | Nhập lệnh mở console | Dùng terminal Windows hoặc terminal PowerShell trong VS Code |
| VS Code | Xem và sửa source, mở terminal | Tùy chọn; chạy bằng PowerShell riêng cũng được |

Nếu chưa cài công cụ, cài xong mới làm bước tiếp theo. Tài liệu này giả định PostgreSQL ở localhost:5432. Nếu máy bạn dùng port khác, thay 5432 ở mọi chỗ bằng đúng port đó. pgAdmin chỉ là công cụ quản lý; mở được pgAdmin chưa đồng nghĩa PostgreSQL Server đã chạy.

### 1.2. Phân biệt hai loại mật khẩu

| Loại | Nhập ở đâu | Giá trị |
|---|---|---|
| Mật khẩu quản trị PostgreSQL | Khi pgAdmin kết nối bằng postgres | Mật khẩu đặt lúc cài PostgreSQL; dùng cho bước tạo account/database |
| Mật khẩu account DB ứng dụng | pgAdmin kết nối learnclass_demo_app và file properties | Bạn tự đặt ở Phần 2; đây là mật khẩu kết nối JDBC |
| Mật khẩu người dùng LearnClass | Ô Password sau khi chọn 1 Login trong console | Dữ liệu mẫu dùng 123456 |

Chương trình Java phải kết nối bằng account learnclass_demo_app không phải superuser. Tài khoản admin@test.local của LearnClass là người dùng trong bảng users, khác account postgres.

## 2. Tạo account và database bằng pgAdmin

Đây là luồng cài mới. Nếu database đã có dữ liệu, giữ nguyên và chuyển tới bước kiểm tra/cấu hình tương ứng. Không xóa database để xử lý lỗi kết nối. Nếu tên ví dụ đã tồn tại nhưng bạn chưa biết chứa gì, chọn tên mới và thay thống nhất trong toàn bộ hướng dẫn.

### 2.1. Kết nối quản trị

1. Mở pgAdmin. Mở Servers → kết nối PostgreSQL đang cài bằng tài khoản postgres.
2. Nếu chưa có kết nối: nhấp phải Servers → Register → Server. Đặt tên tùy ý, ví dụ PostgreSQL local admin.
3. Tab Connection: Host name/address = localhost; Port = 5432; Maintenance database = postgres; Username = postgres; Password = mật khẩu quản trị PostgreSQL của bạn.
4. Bấm Save. Mở cây server; phải thấy Databases và Login/Group Roles. Nếu không kết nối được, kiểm tra server/port/mật khẩu trước khi tiếp tục.

### 2.2. Tạo account JDBC

1. Trong server quản trị, nhấp phải Login/Group Roles → Create → Login/Group Role.
2. Tab General: Name = learnclass_demo_app.
3. Tab Definition: nhập mật khẩu DB riêng của bạn, tối thiểu 12 ký tự; ghi nhớ để điền properties.
4. Tab Privileges: Can login? = Yes. Giữ Superuser, Create roles?, Create databases, Replication và Bypass RLS ở No. Không thêm account này vào role quản trị trong Membership.
5. Bấm Save. Kết quả mong đợi: có role learnclass_demo_app, được đăng nhập nhưng không có quyền superuser.

### 2.3. Tạo database rỗng

1. Vẫn trong kết nối quản trị: nhấp phải Databases → Create → Database.
2. Tab General: Database = learnclass_demo_test; Owner = learnclass_demo_app. Nếu chưa thấy owner, refresh danh sách sau khi tạo role.
3. Tab Definition: Encoding = UTF8; Template = template0. Giữ các thiết lập khác phù hợp với PostgreSQL trên máy.
4. Bấm Save. Nếu cần, nhấp phải Databases → Refresh để thấy database mới.
5. Nhấp phải learnclass_demo_test → Query Tool. Kiểm tra tab này đang ở database mới, không phải postgres.
6. Copy khối SQL sau, chọn toàn bộ khối rồi bấm Execute script để cấp quyền kết nối giống bộ cài của dự án. Không thay tên bằng database cá nhân khác.

```sql
SELECT current_database();
REVOKE ALL ON DATABASE learnclass_demo_test FROM PUBLIC;
GRANT CONNECT, TEMPORARY ON DATABASE learnclass_demo_test
TO learnclass_demo_app;
```

Kết quả mong đợi: current_database là learnclass_demo_test; REVOKE/GRANT không báo lỗi. Chỉ thực hiện hai lệnh quyền này trên database mới vừa tạo, chưa có người dùng khác.

### 2.4. Mở kết nối bằng account ứng dụng

1. Nhấp phải Servers → Register → Server lần nữa. Đây là tạo hồ sơ kết nối khác, không phải cài thêm PostgreSQL Server.
2. General → Name = LearnClass app connection.
3. Connection: Host = localhost; Port = 5432; Maintenance database = learnclass_demo_test; Username = learnclass_demo_app; Password = mật khẩu DB vừa đặt.
4. Save → mở kết nối mới → Databases → learnclass_demo_test → nhấp phải → Query Tool.
5. Chạy câu kiểm tra dưới đây trước khi tạo bảng.

```sql
SELECT current_database(), current_user;
SELECT rolsuper, rolcreatedb, rolcreaterole
FROM pg_roles WHERE rolname = current_user;
```

Kết quả mong đợi: database = learnclass_demo_test; user = learnclass_demo_app; ba cột quyền đều false. Nếu user vẫn là postgres, bạn đang ở nhầm tab/kết nối; mở đúng kết nối ứng dụng rồi mới tiếp tục.

File sql/00_create_database.sql là cách tạo account/database tự động bằng psql. File đó có lệnh bắt đầu bằng dấu backslash, không dán vào Query Tool. Khi đã làm Phần 2 bằng giao diện, bỏ qua 00; không tạo lại. Người muốn dùng psql thay cho pgAdmin có thể theo docs/quickstart.md.

## 3. Chạy SQL tạo bảng, nạp dữ liệu và kiểm tra

### 3.1. Chạy 01_schema.sql để tạo bảng

1. Giữ Query Tool ở learnclass_demo_test, đăng nhập bằng learnclass_demo_app như Phần 2.4.
2. Mở file sql/01_schema.sql trong VS Code hoặc trình soạn thảo; Ctrl+A → Ctrl+C để copy toàn bộ file.
3. Quay lại SQL editor của Query Tool. Xóa nội dung kiểm tra cũ trong ô soạn thảo, dán toàn bộ schema. Xóa chữ trong editor không xóa dữ liệu DB.
4. Chọn toàn bộ nội dung vừa dán và bấm Execute script. Không chỉ chạy một dòng CREATE TABLE vì file có BEGIN/COMMIT và các khóa ngoại cần đúng thứ tự.
5. Xem tab Messages: script phải kết thúc thành công, có COMMIT và không có ERROR. Nếu có lỗi, dừng; xem Phần 17. Không chuyển sang seed khi schema chưa thành công.
6. Cây trái: Schemas → public → Tables → nhấp phải Refresh. Cần có đúng 11 bảng bên dưới.

| Bảng | Dữ liệu chính |
|---|---|
| users | Người dùng và system role |
| classes | Lớp, Owner, mã tham gia |
| class_members | Thành viên và Co-owner theo lớp |
| activities | Assignment và Quiz |
| activity_recipients | Từng Student được giao từng bài |
| submissions | Các lượt nộp bài |
| quiz_questions | Câu hỏi Quiz |
| quiz_options | Lựa chọn của câu hỏi |
| quiz_answers | Lựa chọn Student đã nộp |
| documents | Thông tin học liệu |
| class_documents | Học liệu được chia sẻ vào từng lớp |

Xóa phần SQL trong editor, dán câu kiểm tra này và chạy. Kết quả mong đợi là 11.

```sql
SELECT count(*) AS table_count
FROM information_schema.tables
WHERE table_schema = 'public' AND table_type = 'BASE TABLE';
```

### 3.2. Chạy 02_seed.sql để insert dữ liệu mẫu

1. Mở sql/02_seed.sql → copy toàn bộ.
2. Trong Query Tool đúng database/account ở trên, thay nội dung editor bằng toàn bộ file seed.
3. Chọn toàn bộ script → Execute script; Messages phải kết thúc COMMIT, không có ERROR.
4. File seed chỉ nạp một lần vào schema rỗng. Nếu báo Seed requires an empty schema, dừng và kiểm tra dữ liệu đang có; không xóa rồi nạp lại.

### 3.3. Kiểm tra dữ liệu sau insert

Chạy riêng khối sau trong Query Tool. Mỗi dòng trả số hàng của một bảng. Expected áp dụng ngay sau lần nạp seed mới, trước khi bạn thực hành.

```sql
SELECT 'users' AS table_name, count(*) AS row_count FROM users
UNION ALL SELECT 'classes', count(*) FROM classes
UNION ALL SELECT 'class_members', count(*) FROM class_members
UNION ALL SELECT 'activities', count(*) FROM activities
UNION ALL SELECT 'activity_recipients', count(*) FROM activity_recipients
UNION ALL SELECT 'submissions', count(*) FROM submissions
UNION ALL SELECT 'quiz_questions', count(*) FROM quiz_questions
UNION ALL SELECT 'quiz_options', count(*) FROM quiz_options
UNION ALL SELECT 'quiz_answers', count(*) FROM quiz_answers
UNION ALL SELECT 'documents', count(*) FROM documents
UNION ALL SELECT 'class_documents', count(*) FROM class_documents;
```

| Bảng | Số hàng seed | Bảng | Số hàng seed |
|---|---|---|---|
| users | 8 | classes | 4 |
| class_members | 6 | activities | 6 |
| activity_recipients | 5 | submissions | 2 |
| quiz_questions | 4 | quiz_options | 8 |
| quiz_answers | 0 | documents | 1 |
| class_documents | 2 | | |

Kiểm tra nhanh tài khoản và lớp bằng truy vấn chỉ đọc dưới đây. Không cần xem password_hash.

```sql
SELECT user_id, full_name, email, system_role, status
FROM users ORDER BY user_id;
SELECT class_id, class_name, owner_id, join_code, status
FROM classes ORDER BY class_id;
```

Expected: user 2 là owner.a@test.local/TEACHER; user 4 là member@test.local/STUDENT; lớp 101 là Class A, owner_id=2, join_code=A101. Sau khi bạn tạo lớp/nộp bài, các số hàng tăng là bình thường.

Đến đây đã đủ database cho menu nghiệp vụ. Không cần chạy mọi file SQL theo số: 03 là truy vấn báo cáo; 04/05 thuộc phần phân quyền tùy chọn; 06 minh họa transaction. Riêng 05 có lệnh psql và không dán trực tiếp vào Query Tool.

## 4. Cấu hình kết nối và mở giao diện terminal

### 4.1. Kiểm tra Java

1. Mở VS Code → Open Folder → chọn LearnClass-demo.
2. Terminal → New Terminal; chọn PowerShell. Hoặc mở PowerShell ngay trong thư mục giải nén.
3. Dùng lệnh Get-Location và Get-ChildItem. Bạn phải đang đứng ở nơi có run.ps1 và config.
4. Chạy hai lệnh kiểm tra. Cần java/javac phiên bản 17 trở lên.

```powershell
java -version
javac -version
```

Nếu không nhận lệnh, cài/cấu hình JDK rồi mở terminal mới. Không nhập các lệnh PowerShell vào Query Tool của pgAdmin.

### 4.2. Tạo file properties thật

Chỉ copy file mẫu lần đầu. Nếu application.properties đã có cấu hình của bạn, mở để kiểm tra thay vì ghi đè.

```powershell
Copy-Item config/application.properties.example config/application.properties
notepad config/application.properties
```

Trong Notepad, sửa ba dòng db.* như sau. Thay MAT_KHAU_DB_BAN_VUA_DAT bằng mật khẩu account learnclass_demo_app ở Phần 2, không giữ nguyên chữ mẫu. Lưu bằng Ctrl+S rồi đóng Notepad.

```properties
db.url=jdbc:postgresql://localhost:5432/learnclass_demo_test
db.user=learnclass_demo_app
db.password=MAT_KHAU_DB_BAN_VUA_DAT
```

Giữ file UTF-8; nếu mật khẩu có dấu backslash, viết thành hai backslash theo cú pháp Java properties. Các dòng test.db.* và dcl.db.* chưa cần cho chạy nghiệp vụ thông thường; Phần 15 giải thích khi cần menu 14. Không chia sẻ application.properties đã có mật khẩu thật; gói gửi người khác chỉ kèm file .example.

### 4.3. Chạy lần đầu

```powershell
.\run.ps1
```

Expected: hiện LearnClass console, Main menu và Choice:. Đây là giao diện của dự án; không mở cửa sổ web. Khi đã hiện Choice:, nhập số menu rồi Enter, không tiếp tục gõ lệnh PowerShell vào đó.

Gói đã có bin/.class. Nếu thiếu bin hoặc vừa sửa source: thoát ứng dụng bằng 0 tại Main menu, rồi chạy hai lệnh sau trong PowerShell.

```powershell
.\build.ps1
.\run.ps1
```

Expected build: Built bin/learnclass/. Sau đó run mở lại Main menu. Không cần Maven/Python để chạy hoặc build gói bàn giao. Nếu PowerShell bị chặn script, dùng chính sách terminal được phép trên máy hoặc từ gốc gói chạy trực tiếp:

```powershell
java "-Dfile.encoding=UTF-8" -cp "bin;lib/*" learnclass.Main
```

Những lần dùng sau: bật PostgreSQL → mở terminal đúng thư mục → .\run.ps1 → đăng nhập. Không chạy lại schema/seed mỗi lần mở ứng dụng.

## 5. Quy tắc nhập liệu và tài khoản mẫu

### 5.1. Hiểu cách đi qua các màn hình

Mỗi số là lựa chọn của menu đang hiển thị. Ví dụ Main → 6 → 2 nghĩa là ở Main nhập 6 Enter, sau đó ở Classes nhập 2 Enter. Không gõ nguyên chuỗi “6 → 2” vào một ô. Sau khi thực hiện, chương trình thường quay lại menu con; chọn 0 ở menu con để về Main, rồi chọn chức năng khác.

| Đang đứng ở đâu | Nhập 0 / phím khác có nghĩa gì |
|---|---|
| Main menu, Choice: | 0 thoát chương trình, kết thúc session |
| Menu con, ví dụ Class menu choice: | 0 quay về Main; không tự logout |
| Ô Student user IDs khi giao Assignment/Quiz | 0 giao cho toàn bộ Student hợp lệ đang được liệt kê |
| Ô Option ID khi đang làm Quiz | Enter hoặc 0 bỏ qua câu hiện tại; q hủy cả lượt |
| Xác nhận sau khi trả lời Quiz | 1 nộp, 0 hủy lượt chưa lưu |
| Hỏi lựa chọn có đúng không khi soạn Quiz | 1 Yes, 2 No, 0 hủy thao tác lựa chọn |
| Ô khác, ví dụ Class ID / điểm / tên | Nhập theo prompt; không mặc định 0 là hủy |

Đa số ô nhập chỉ nhận một dòng; nội dung nộp bài/feedback nhập trên một dòng. Điểm dùng dấu chấm, ví dụ 8.5 hoặc 9.25; tối đa hai chữ số thập phân. Deadline nhập yyyy-MM-dd HH:mm theo UTC+07, ví dụ 2030-01-20 23:59. Enter để bỏ trống chỉ khi prompt ghi optional/blank/Enter.

### 5.2. ID nào dùng ở bước nào

| Tên | Ý nghĩa | Lấy ở đâu và dùng ở đâu |
|---|---|---|
| User ID / Student user ID | Số định danh người dùng, ví dụ 4 | Admin list users hoặc danh sách thành viên; dùng duyệt/giao/cấp Co-owner |
| Class ID | Số định danh lớp, ví dụ 101 | My classes hoặc Create class; dùng quản lý lớp và tạo bài |
| Join code | Mã để Student xin vào lớp, ví dụ A101 | Output tạo lớp hoặc thông tin lớp; nhập ở Join by code |
| Activity ID | Số của Assignment hoặc Quiz, ví dụ 201/204 | Output tạo bài hoặc báo cáo hoạt động; dùng xem/giao và thống kê bài |
| Recipient ID | Một Student được giao một bài cụ thể | Main 8 → 1 cho Assignment; Main 11 → 10 cho Quiz; dùng khi nộp bài |
| Submission ID | Một lượt nộp cụ thể | Output nộp hoặc danh sách lượt nộp; dùng xem/chấm bài |
| Question ID / Option ID | Số câu hỏi / lựa chọn của Quiz | View quiz; dùng sửa câu/lựa chọn và chọn đáp án khi làm bài |
| Document ID | Số học liệu | Create, My created documents hoặc danh sách lớp; dùng share/unshare |

Các bảng có thể trùng số ID nhưng chỉ những đối tượng khác nhau. Ví dụ Recipient 602 khác Option 602. Luôn đọc tên ô nhập và lấy ID từ danh sách tương ứng, không đoán ID mới bằng cách cộng 1.

### 5.3. Tài khoản sau seed mới

Tất cả dùng mật khẩu ứng dụng 123456. Đây là dữ liệu demo công khai. Các quan hệ dưới đây có thể thay đổi sau thực hành; dùng kết quả thật trong console để kiểm tra lại.

| Email | User ID / vai trò ban đầu | Dùng để thử |
|---|---|---|
| admin@test.local | 1, ADMIN ACTIVE | Quản trị tài khoản, disable lớp, DCL |
| owner.a@test.local | 2, TEACHER; Owner lớp 101/103/104 | Tạo/quản lý lớp, giao bài, chấm và xem điểm lớp |
| owner.b@test.local | 3, TEACHER; Owner lớp 102 | Kiểm tra quyền Owner lớp khác |
| member@test.local | 4, STUDENT; MEMBER lớp 101 | Xin vào lớp, nộp bài, làm Quiz, xem kết quả cá nhân |
| coowner@test.local | 5, STUDENT; CO_OWNER lớp 101, MEMBER lớp 102 | Duyệt thành viên/học liệu/trạng thái ở lớp 101 |
| pending@test.local | 6, STUDENT; đang PENDING lớp 101 | Thử duyệt thành viên |
| blocked@test.local | 7, account BLOCKED | Login bị từ chối; Admin có thể mở account |
| outsider@test.local | 8, STUDENT; chỉ lớp 102 | Thử từ chối truy cập lớp 101 |

Owner là Teacher sở hữu từng lớp. Co-owner vẫn có system role STUDENT, chỉ có thêm quyền ở lớp được cấp; không được tạo/giao/chấm bài thay Owner. Admin không tự có quyền đọc/chấm mọi lớp. Nhiều mục vẫn xuất hiện trên menu nhưng tài khoản sai quyền sẽ nhận DENIED.

## 6. Menu chính: ý nghĩa từng số

| Số | Tên trên console | Dùng để làm gì |
|---|---|---|
| 1 | Login | Nhập email/password ứng dụng để đăng nhập |
| 2 | Current session | Xem userId và system role đang đăng nhập |
| 3 | Logout | Đăng xuất và bỏ lớp đã chọn; vẫn giữ console mở |
| 4 | Check permission (read-only) | Kiểm tra một quyền trong một lớp; không thực hiện hành động |
| 5 | Admin menu | Danh sách user, block/unblock, disable lớp; chỉ hiện khi Admin hợp lệ |
| 6 | My classes / create / select | Tạo/xem/chọn/xin vào lớp; duyệt thành viên và Co-owner |
| 7 | Assignments (Owner) | Tạo/xem/sửa/xóa Assignment nháp; giao và publish |
| 8 | Assignment submissions (Student) | Xem Assignment được giao và nộp lượt mới |
| 9 | Assignment grading (Owner) | Liệt kê/xem/chấm hoặc chấm lại lượt nộp Assignment |
| 10 | Results / submission status | Điểm cá nhân hoặc trạng thái đã nộp/chưa nộp của lớp |
| 11 | Quizzes / questions | Soạn câu/đáp án, giao Quiz; Student xem/làm/nộp Quiz |
| 12 | Class documents | Tạo học liệu dạng URL, chia sẻ và gỡ khỏi lớp |
| 13 | Reports / SQL queries | 20 báo cáo có phạm vi theo session/lớp |
| 14 | PostgreSQL permissions demo (Admin) | Thử GRANT/REVOKE trên DB _test đã cài DCL |
| 0 | Exit | Đóng console; dữ liệu đã lưu trong database vẫn còn |

### 6.1. Đăng nhập, xem session, đổi tài khoản

1. Tại Choice: nhập 1 → Enter.
2. Email: nhập owner.a@test.local → Enter.
3. Password: nhập 123456 → Enter. Khi chạy bằng console thật, mật khẩu có thể không hiện ký tự; vẫn gõ rồi Enter.
4. Expected: Login OK: userId=2, role=TEACHER.
5. Ở Main nhập 2: expected Current: userId=2, role=TEACHER.
6. Muốn đổi sang Student: ở Main nhập 3, sau đó 1 và đăng nhập member@test.local. Tại menu con, nhập 0 để về Main trước khi Logout.

Login DENIED nghĩa là email/password sai hoặc account bị block. Nếu đăng nhập thất bại trong lúc đang có session cũ, kiểm tra mục 2; login thất bại không tự thay session cũ. Để tránh thao tác nhầm vai trò, Logout rồi Login lại đúng account.

### 6.2. Kiểm tra quyền bằng mục 4

1. Login Owner A, tại Main chọn 4.
2. Class ID: nhập 101.
3. Action: nhập đúng tên được liệt kê, ví dụ GRADE_SUBMISSION. Không nhập số menu ở ô này.
4. Expected Owner A: Permission: GRADE_SUBMISSION classId=101 → OK. Với Co-owner lớp 101: DENIED.

| Action | Ý nghĩa |
|---|---|
| APPROVE_MEMBER | Duyệt thành viên; Owner/Co-owner đúng lớp |
| GRADE_SUBMISSION | Chấm bài; chỉ Owner đúng lớp |
| PROMOTE_CO_OWNER | Cấp/thu hồi Co-owner; chỉ Owner đúng lớp |
| READ_DOCUMENT | Đọc học liệu; Owner hoặc Student ACTIVE trong lớp |
| CREATE_ACTIVITY | Tạo bài; chỉ Owner đúng lớp |

Mục 4 chỉ đọc quyền, không duyệt hay chấm thật. Muốn làm thao tác, vào menu nghiệp vụ tương ứng.

## 7. Menu 5: quản trị

Login admin@test.local trước. Mục 5 chỉ xuất hiện khi session Admin hợp lệ.

| Số trong Admin | Nhập tiếp | Tác dụng / kết quả |
|---|---|---|
| 1 List users | Không cần ID | In userId, tên, email, systemRole, status |
| 2 Block user | User ID | Đổi account sang BLOCKED; user đó bị hạn chế sử dụng |
| 3 Unblock user | User ID | Đổi account về ACTIVE; không tự duyệt membership PENDING |
| 4 Disable class | Class ID | Đổi lớp sang DISABLED; các luồng hoạt động của lớp bị chặn |
| 0 Back | Không | Về Main |

Ví dụ ít ảnh hưởng: Main 5 → 1 xem user 7 đang BLOCKED; chọn 3 → User ID 7 để mở account; expected Unblock user 7: OK. Nếu muốn giữ đúng trạng thái seed ban đầu, chọn 2 → 7 để block lại. Không block tài khoản Admin đang dùng. Disable class không có nút bật lại trong console; chỉ thử trên lớp riêng không còn cần cho demo, không thử trên lớp đang học.

## 8. Menu 6: lớp, thành viên và Co-owner

| Số trong Classes | Ai dùng | Nhập tiếp / kết quả |
|---|---|---|
| 1 Create | Teacher | Tên → policy 1/2 → mô tả; tạo lớp và sinh code 6 ký tự |
| 2 List mine | User có session hợp lệ | Xem lớp mình sở hữu/tham gia; Student chỉ thấy lớp đang ACTIVE và membership ACTIVE |
| 3 Select | Người có quyền vào lớp | Class ID; ghi Selected class ID nếu hợp lệ |
| 4 Join by code | Student | Join code; OPEN vào ngay, APPROVAL chờ duyệt |
| 5 Pending requests | Owner/Co-owner đúng lớp | Class ID; liệt kê Student đang PENDING |
| 6 Approve member | Owner/Co-owner đúng lớp | Class ID → Student user ID; PENDING thành ACTIVE |
| 7 Active members | Owner/Co-owner đúng lớp | Class ID; xem Student ACTIVE và class role |
| 8 Promote Co-owner | Owner đúng lớp | Class ID → Student user ID ACTIVE; MEMBER thành CO_OWNER |
| 9 Revoke Co-owner | Owner đúng lớp | Class ID → Student user ID; về MEMBER, vẫn là thành viên |
| 0 Back | Mọi người trong menu | Về Main |

### 8.1. Teacher tạo lớp mới

1. Login owner.a@test.local. Main chọn 6, trong Classes chọn 1.
2. Class name: nhập Lop demo ban hoc.
3. Join policy: nhập 2 để yêu cầu duyệt, hoặc 1 để OPEN. Có thể nhập a/o theo prompt.
4. Description: nhập Lop thuc hanh hoặc Enter nếu không có mô tả.
5. Expected: Create class: OK, classId=..., joinCode=.... Ghi lại Class ID là C và code là K; đây là ký hiệu trong hướng dẫn, phải thay bằng giá trị thật.
6. Chọn 2 List mine để xem lại thông tin lớp mới. Chọn 3 rồi C nếu muốn hiển thị lớp đang chọn ở Main.

Select chỉ chọn ngữ cảnh hiển thị; các menu khác vẫn hỏi Class ID/Activity ID riêng. Không bỏ qua ô ID vì đã Select một lớp.

### 8.2. Student xin vào, Owner duyệt

1. Về Main bằng 0, Logout 3; Login member@test.local.
2. Main 6 → 4 → nhập code K. Nếu policy=APPROVAL, expected membership=PENDING, waiting for approval. Khi còn PENDING chưa được dùng chức năng thành viên ACTIVE.
3. Về Main, đổi sang Owner A. Main 6 → 5 → Class ID C để thấy yêu cầu của user 4.
4. Vẫn ở Classes chọn 6 → Class ID C → Student user ID 4. Expected Approve member 4 in class C: OK, classRole=MEMBER.
5. Chọn 7 → C để kiểm tra user 4 đã ACTIVE. Student đăng nhập lại → Main 6 → 2 phải thấy lớp mới.

Nếu dùng code OPEN103 trên seed mới, Student chưa có membership lớp 103 có thể vào ngay. Nếu báo CONFLICT / membership already exists, không tạo bản ghi thứ hai; kiểm tra trạng thái hiện tại thay vì join lặp.

### 8.3. Cấp và thu hồi Co-owner

Owner A → Main 6 → 8 → C → 4: expected classRole=CO_OWNER. User 4 ở lớp C được duyệt thành viên và quản lý học liệu, nhưng vẫn không được tạo/giao/chấm bài. Owner chọn 9 → C → 4 để thu hồi; expected MEMBER và membership vẫn ACTIVE. Quyền ở lớp khác của user đó không tự đổi.

## 9. Menu 7: tạo và giao Assignment

Login Teacher là Owner đúng lớp. Co-owner không có quyền menu này.

| Số trong Assignments | Nhập tiếp | Tác dụng |
|---|---|---|
| 1 Create draft | Class ID, Title, Description, Deadline, Max score | Tạo ASSIGNMENT DRAFT, trả Activity ID |
| 2 View assignment | Activity ID | Xem thông tin bài thuộc lớp mình sở hữu |
| 3 Edit draft | Activity ID rồi các trường | Chỉ sửa bài DRAFT |
| 4 Delete draft | Activity ID | Xóa ngay bài DRAFT, không có bước xác nhận thứ hai |
| 5 Assign and publish | Activity ID rồi Student user IDs | Giao và chuyển DRAFT sang PUBLISHED trong cùng thao tác |
| 0 Back | Không | Về Main |

### 9.1. Tạo bài mới

1. Main 7 → 1 → Class ID C, với C là lớp bạn vừa tạo và có Student ACTIVE.
2. Title: Bai tap dau tien.
3. Description: Tra loi cau hoi chuong 1 hoặc Enter.
4. Deadline: Enter để không có hạn, hoặc nhập đúng dạng 2030-01-20 23:59.
5. Max score: 10.
6. Expected Create assignment: OK, activityId=..., activityStatus=DRAFT. Ghi Activity ID là A.

Tạo DRAFT chưa giao cho Student. Khi sửa bằng mục 3, Enter giữ trường cũ; dấu - xóa Description/Deadline; title và max score vẫn phải hợp lệ. Với Delete draft, kiểm tra đúng ID trước Enter vì xóa ngay khi hợp lệ. Không sửa/xóa bài PUBLISHED hoặc CLOSED.

### 9.2. Giao cho Student và publish

1. Vẫn trong Assignments, chọn 5 → Activity ID A.
2. Đọc Eligible Students; đây là Student có account và membership ACTIVE trong lớp đó.
3. Tại Student user IDs nhập 0 để giao toàn bộ danh sách, hoặc nhập 4,5 để chọn riêng hai user nếu cả hai đang hợp lệ.
4. Không nhập 0,4 và không nhập Recipient ID ở đây. Số 0 chỉ có hiệu lực khi đứng một mình.
5. Expected Publish assignment A: OK, activityStatus=PUBLISHED, recipients=[...]. Student được giao mới thấy bài để nộp.

Không có Student hợp lệ thì chưa thể publish; cần duyệt membership trước. Chọn sai Student/trùng ID làm cả thao tác không được lưu; sửa danh sách và thử lại. Bản console không có nút chuyển bài sang CLOSED; CLOSED hiện có trong dữ liệu mẫu để minh họa.

## 10. Menu 8: Student nộp Assignment

Login member@test.local hoặc Student đã được giao bài.

| Số trong Assignment submissions | Nhập tiếp | Tác dụng |
|---|---|---|
| 1 List my assigned assignments | Không | Liệt kê Recipient ID, Activity ID, Class ID, tên, trạng thái, deadline |
| 2 Submit assignment | Recipient ID, Content, File URL | Tạo một lượt nộp mới và trả Submission ID |
| 0 Back | Không | Về Main |

1. Main 8 → 1. Tìm bài Bai tap dau tien / Activity ID A. Ghi Recipient ID của chính bạn là R.
2. Chọn 2 → Recipient ID R. Không nhập A hoặc C.
3. Content: nhập Bai lam cua toi.
4. File URL: Enter nếu không có URL. Hoặc nhập chuỗi ví dụ demo://bai-lam.txt; chương trình chỉ lưu chuỗi, không upload file thật.
5. Cần ít nhất Content hoặc URL. Expected Submit assignment: OK, Submission ID: ..., attempt: 1, status=SUBMITTED. Ghi Submission ID là S.
6. Nộp lại bằng 2 → R sẽ tạo attempt mới, không ghi đè lượt trước. Nếu muốn chấm lượt mới nhất, Owner cần lấy đúng Submission ID mới.

Bài PUBLISHED vẫn nhận nộp sau deadline và đánh dấu late=true; CLOSED từ chối. late là cờ thời gian, không có nghĩa thao tác thất bại. Chưa chấm thì score trống/ungraded; không phải điểm 0. Co-owner chỉ được nộp bài được giao cho chính mình.

## 11. Menu 9 và 10: chấm bài, xem điểm, xem trạng thái

### 11.1. Owner chấm Assignment bằng menu 9

| Số trong Assignment grading | ID cần nhập | Tác dụng |
|---|---|---|
| 1 List submissions for an assignment | Activity ID | Danh sách lượt đã nộp, Student, attempt, score, Submission ID |
| 2 View a submission | Submission ID | Xem nội dung và chi tiết một lượt nộp thuộc lớp mình |
| 3 Grade / regrade a submission | Submission ID → Score → Feedback | Chấm/chấm lại lượt này, lưu GRADED |
| 0 Back | Không | Về Main |

1. Login Owner A. Main 9 → 1 → Activity ID A. Tìm Submission ID S của Student 4.
2. Chọn 2 → S để đọc nội dung trước khi chấm.
3. Chọn 3 → S. Score: 9. Feedback: Tot, da hieu bai.
4. Expected Grade submission: OK, status=GRADED, score=9 và feedback vừa nhập.
5. Chấm lại dùng cùng mục 3 và cùng Submission ID. Feedback trống sẽ thay feedback trước bằng không có nhận xét; không phải giữ nguyên.

Điểm phải trong 0..Max score, tối đa hai chữ số thập phân; ví dụ 9.25. Điểm sai bị từ chối và giữ điểm cũ. Quiz tự chấm, không dùng menu 9. Teacher khác lớp, Co-owner và Admin không được chấm thay Owner.

### 11.2. Student xem kết quả bằng menu 10

| Số trong Results | Ai dùng / ID | Kết quả |
|---|---|---|
| 1 My attempts and grades | Student; không cần ID | Tất cả lượt của chính mình trong lớp đang hoạt động, điểm và feedback |
| 2 View my submission | Student → Submission ID | Chi tiết lượt của chính mình; không xem bài người khác |
| 3 Class submission status | Owner/Co-owner → Activity ID | Danh sách đã nộp/chưa nộp theo recipients, không trả nội dung/điểm người khác |
| 0 Back | Không | Về Main |

Login member@test.local → Main 10 → 1: tìm S, expected GRADED, score=9/10, feedback Tot, da hieu bai. Chọn 2 → S để xem chi tiết. Nếu đã nộp nhiều lần, kiểm tra đúng attempt/Submission ID, không chỉ nhìn một dòng bất kỳ.

Owner/Co-owner muốn xem ai chưa nộp: Main 10 → 3 → Activity ID A. Đọc Submitted Student IDs và Missing Student IDs. Student thường bị DENIED ở mục 3. Co-owner xem được trạng thái nhưng không được dùng mục 2 để đọc bài/điểm của Student khác. Muốn xem điểm lớp, Owner dùng menu 9 hoặc menu 13.

## 12. Menu 11: soạn Quiz và làm Quiz

### 12.1. Từng số trong menu Quiz

| Số | Nhập tiếp | Tác dụng / người dùng |
|---|---|---|
| 1 Create quiz draft | Class ID, Title, Description, Deadline, Max score | Owner tạo Quiz DRAFT, nhận Activity ID |
| 2 View quiz | Activity ID | Owner xem cấu trúc/đáp án; Student được giao xem nội dung không có cờ đáp án đúng |
| 3 Add question | Activity ID → Question text → Points | Owner thêm câu vào Quiz DRAFT, nhận Question ID |
| 4 Edit question | Question ID → text mới → points mới | Owner thay nội dung/điểm câu DRAFT; không dùng Enter để giữ trường cũ |
| 5 Delete question | Question ID | Owner xóa câu DRAFT, không có xác nhận thứ hai |
| 6 Add option | Question ID → Option text → đúng/sai | Owner thêm lựa chọn, nhận Option ID |
| 7 Edit option | Option ID → text mới → đúng/sai | Owner thay lựa chọn DRAFT |
| 8 Delete option | Option ID | Owner xóa lựa chọn DRAFT, không có xác nhận thứ hai |
| 9 Assign and publish | Activity ID → Student user IDs | Owner giao và publish Quiz hợp lệ; 0=toàn bộ eligible |
| 10 My assigned quizzes | Không | Student xem bài được giao và lấy Recipient ID |
| 11 Take / submit quiz | Recipient ID → từng Option ID → xác nhận | Student làm và nộp; tự chấm ngay |
| 0 Back | Không | Về Main |

Student/Co-owner không được soạn hay publish; Teacher chỉ thao tác với lớp mình sở hữu. DRAFT chưa cho Student xem/làm. Sau publish, câu hỏi và đáp án không sửa/xóa qua console.

### 12.2. Tạo một Quiz đơn giản từ đầu

1. Login Owner A, Main 11 → 1 → Class ID C.
2. Title: Quiz dau tien; Description: Enter; Deadline: Enter; Max score: 10. Ghi Activity ID mới là Q.
3. Chọn 3 → Activity ID Q → Question text: 2 + 2 bang bao nhieu? → Points: 10. Ghi Question ID là H.
4. Chọn 6 → Question ID H → Option text: 4 → ở Is this option correct? chọn 1 Yes. Ghi Option ID là O1.
5. Chọn 6 → H → Option text: 5 → chọn 2 No. Ghi Option ID là O2.
6. Chọn 2 → Activity ID Q để kiểm tra câu, points và các Option ID. Owner thấy correct=true/false.
7. Chọn 9 → Q → xem eligible → nhập 0. Expected Publish quiz: OK, PUBLISHED.

Trước publish, Quiz phải có ít nhất một câu, mỗi câu đúng một lựa chọn đúng, tổng điểm câu bằng Max score. Với ví dụ trên tổng là 10. QUIZ_ONE_CORRECT_REQUIRED: kiểm tra lại lựa chọn đúng/sai. QUIZ_POINTS_MISMATCH: sửa points hoặc thiết kế Quiz để tổng khớp; chưa publish thì vẫn có thể sửa câu qua mục 4. Console hiện không có mục sửa thông tin chung của Quiz tương đương Edit Assignment; mục 4 chỉ sửa câu hỏi.

### 12.3. Student làm và nộp Quiz

1. Về Main, Logout rồi Login member@test.local.
2. Main 11 → 10. Tìm Activity ID Q và ghi Recipient ID thật của mình là RQ.
3. Chọn 11 → Recipient ID RQ. Console hiện từng Question ID, câu hỏi, points và các Option ID.
4. Với câu 2 + 2, nhập Option ID O1 được in bên cạnh lựa chọn 4; không gõ chữ A/B hay số thứ tự 1/2 nếu ID thực tế khác.
5. Có thể Enter hoặc 0 để bỏ câu hiện tại, câu đó 0 điểm. q hủy cả lượt đang làm, không tạo submission.
6. Sau câu cuối, đọc Answered .../...; chọn 1 Submit attempt để nộp, hoặc 0 Cancel để hủy.
7. Expected chọn đáp án đúng: Submit quiz: OK, status=GRADED, score=10/10, có Submission ID và attempt. Xem lại ở Main 10 → 1.

Chọn Option ID không thuộc câu hiện tại sẽ bị hỏi lại, chưa lưu lượt. Nộp lại tạo attempt mới; các lượt cũ được giữ. Bỏ hết câu vẫn có thể nộp, điểm 0. PUBLISHED nhận bài muộn với late=true; CLOSED từ chối. Chọn Recipient ID của người khác bị DENIED trước khi làm bài.

## 13. Menu 12: học liệu

| Số trong Class documents | Nhập tiếp | Tác dụng |
|---|---|---|
| 1 Create document | Title → URL demo | Owner/Co-owner có lớp quản lý tạo tài liệu riêng; chưa tự share |
| 2 Share document | Class ID → Document ID | Owner/Co-owner đúng lớp chia sẻ tài liệu tự tạo hoặc đã được đọc |
| 3 List class documents | Class ID | Owner hoặc Student ACTIVE trong lớp đọc danh sách title/URL |
| 4 Unshare document | Class ID → xem danh sách → Document ID | Gỡ liên kết khỏi lớp, không xóa document hoặc link ở lớp khác |
| 5 My created documents | Không | Xem tài liệu chính mình tạo, lấy lại Document ID |
| 0 Back | Không | Về Main |

1. Login Owner A hoặc Co-owner hợp lệ. Main 12 → 1 → Title: Tai lieu chuong 1 → URL: demo://chuong1.pdf. Ghi Document ID là D.
2. Chọn 2 → Class ID C → Document ID D. Expected Share document: OK.
3. Chọn 3 → C: phải thấy title và fileUrl vừa tạo. Student ACTIVE lớp C cũng dùng 12 → 3 → C để đọc.
4. Muốn gỡ: Owner/Co-owner chọn 4 → C → xem danh sách → D; expected Unshare document: OK. Kiểm tra lại 3 → C không còn link đó; 5 My created vẫn giữ document do mình tạo.

URL là chuỗi mô phỏng; console không tải lên/tải xuống hay tự mở trình duyệt. Tạo tài liệu không đồng nghĩa đã chia sẻ. Share cùng lớp/document lần nữa có thể CONFLICT; không tạo link trùng. Không thể đoán ID để lấy tài liệu riêng chưa được phép đọc của người khác.

## 14. Menu 13: tra cứu 20 báo cáo

Login Owner Teacher hoặc Student ACTIVE. Chọn báo cáo rồi nhập đúng loại ID được hỏi. Owner/Co-owner trong bảng là quyền của chính lớp đó; quyền lớp khác không có hiệu lực. Các báo cáo chỉ đọc, không thay đổi dữ liệu.

| Số | Báo cáo | Ai dùng / cần nhập |
|---|---|---|
| 1 | My active classes: các lớp ACTIVE của mình | Teacher/Student; không ID |
| 2 | Active class members: thành viên ACTIVE | Owner/Co-owner → Class ID |
| 3 | Pending requests: yêu cầu chờ duyệt | Owner/Co-owner → Class ID |
| 4 | Class activities: danh sách bài trong lớp | Owner/Co-owner → Class ID; Co-owner không thấy DRAFT |
| 5 | Activity recipients: Student được giao bài | Owner/Co-owner → Activity ID đã publish/closed |
| 6 | Missing submissions: được giao nhưng chưa nộp | Owner/Co-owner → Activity ID |
| 7 | Late submissions: các lượt nộp muộn | Owner/Co-owner → Class ID |
| 8 | Submission counts: thống kê theo recipients | Owner/Co-owner → Activity ID |
| 9 | Average grade: trung bình điểm đã chấm mới nhất | Chỉ Owner → Activity ID |
| 10 | Latest graded attempts: lượt đã chấm mới nhất mỗi người | Chỉ Owner → Activity ID |
| 11 | Grade distribution: phân bố điểm theo % tối đa | Chỉ Owner → Activity ID |
| 12 | Class grade summary: tổng hợp điểm từng bài của lớp | Chỉ Owner → Class ID |
| 13 | My submitted attempts: lịch sử lượt mình đã nộp | Student; không ID |
| 14 | My latest graded results: điểm đã chấm mới nhất của mình | Student; không ID |
| 15 | My assigned activities: Assignment/Quiz được giao cho mình | Student; không ID |
| 16 | Class documents: học liệu của lớp | Owner/Student ACTIVE lớp → Class ID |
| 17 | My created documents: tài liệu do mình tạo | Owner/Co-owner còn quản lý lớp ACTIVE; không ID |
| 18 | Creators with 2+ documents: tác giả chia sẻ ít nhất 2 tài liệu | Owner/Co-owner → Class ID |
| 19 | Activities with no recipients: bài chưa có người nhận | Owner/Co-owner → Class ID; DRAFT chỉ Owner |
| 20 | Daily submission counts: lượt nộp theo ngày Việt Nam | Owner/Co-owner → Class ID |
| 0 | Back | Về Main |

Ví dụ: Owner A → Main 13 → 9 → Activity ID A. Với bài mới chỉ có Student 4 được chấm 9, expected Average: 9, graded Students: 1. Chọn 10 → A để xem điểm đầu vào của trung bình. Chọn 6 → A để xem người còn thiếu bài; chọn 7 → C để xem nộp muộn của lớp.

Trung bình lấy lượt GRADED mới nhất của mỗi recipient, không lấy điểm cao nhất và không tính trung bình mọi attempts. Chưa có bài chấm thì no graded submissions, không phải 0. Missing chỉ xét người đã được giao bài. No matching rows nghĩa là không có dòng phù hợp; có thể là kết quả hợp lệ. Co-owner dùng 9–12 sẽ DENIED; họ chỉ được xem thống kê trạng thái phù hợp.

## 15. Menu 14: demo quyền PostgreSQL tùy chọn

Các chức năng lớp/Assignment/Quiz/học liệu không cần phần này. Menu 14 dành cho Admin ứng dụng và database tên kết thúc _test. Cần thêm login DB Student, view và quyền từ sql/05_permissions.sql. Không đổi JDBC ứng dụng sang postgres để dùng menu này.

### 15.1. Cài DCL sau khi đã chạy được nghiệp vụ

1. Giữ database learnclass_demo_test của hướng dẫn. Nếu database hiện tại không kết thúc _test, không chạy DCL trên đó.
2. Thoát console bằng 0 ở Main. Mở PowerShell ở gốc gói. Đảm bảo psql nhận được bằng lệnh psql --version.
3. Nhập khối sau. Read-Host hỏi mật khẩu mới dành riêng login DB Student; đây không phải mật khẩu ứng dụng 123456. psql tiếp tục hỏi mật khẩu quản trị postgres.

```powershell
$lcDclSecret=Read-Host 'New DB Student password (20+ characters)' -AsSecureString
$env:LEARNCLASS_DCL_DB_PASSWORD=[System.Net.NetworkCredential]::new('', $lcDclSecret).Password
psql -X -h localhost -p 5432 -U postgres -d learnclass_demo_test -v ON_ERROR_STOP=1 -f sql/05_permissions.sql
```

4. Script phải kết thúc thành công. File 05 tự include 04 và dcl/object_grants.sql bằng account owner; không cần dán các file này vào Query Tool. Nếu role demo cùng tên thuộc database khác, script từ chối; giữ nguyên role cũ và hỏi người phụ trách.
5. Mở config/application.properties, điền test.db.url/user/password trùng thông tin db.*. Điền dcl.db.url cùng URL, dcl.db.user=db_student_login, dcl.db.password=mật khẩu DB Student vừa đặt.
6. Trong terminal mới, mở .\run.ps1 -TestDatabase để đọc test.db.*; Login admin@test.local → Main 14.

### 15.2. Từng số và chuỗi thử quyền

| Số trong DCL | Tác dụng | Expected sau cài đúng |
|---|---|---|
| 1 | Xem role DB ứng dụng và cột view | superuser=false, createRole=false; view không có password_hash |
| 2 | Login DB Student thật đọc v_public_users | OK, SQLState=00000 trước REVOKE |
| 3 | Thử đọc answer keys từ quiz_options | DENIED, 42501, stage=QUERY |
| 4 | Thử đọc users.password_hash | DENIED, 42501, stage=QUERY |
| 5 | Thử UPDATE users với WHERE false | DENIED, 42501; probe không đổi hàng dữ liệu |
| 6 | REVOKE quyền SELECT view của DB Student | REVOKE: OK; lần đọc kế tiếp bị chặn |
| 7 | GRANT lại SELECT view | GRANT: OK; lần đọc kế tiếp thành công |
| 0 | Back | Về Main |

Chuỗi thực hành trong DCL: 1 → 2 → 3 → 4 → 5 → 6 → 2 → 7 → 2 → 0. Mỗi số nhập ở DCL choice: rồi Enter; đợi kết quả trước số tiếp theo. Sau 6 rồi 2 phải DENIED 42501; sau 7 rồi 2 phải OK. Luôn kết thúc bằng GRANT 7 để quyền đọc view được khôi phục. ERROR do kết nối/cài thiếu không phải một test từ chối quyền thành công.

## 16. Bài thực hành từ đầu đến cuối

Làm sau Phần 1–5. Chỉ tạo dữ liệu thực hành mới; không cần reset seed. C, K, A, R, S là chỗ ghi ID/code thật được console trả về, không phải chữ để nhập nguyên văn. Khi đổi account: 0 về Main, 3 Logout, 1 Login.

| Bước | Account / màn hình | Thao tác cụ thể | Kết quả cần ghi |
|---|---|---|---|
| 1 | Owner A, Main | 6 → 1; tên Lop demo ban hoc; policy 2; mô tả Enter | Create OK; ghi Class ID C, Join code K |
| 2 | Student 4, Main | 6 → 4 → code K | membership=PENDING |
| 3 | Owner A, Main | 6 → 5 → C, xem user 4; sau đó trong Classes chọn 6 → C → 4 | Approve OK; user 4 ACTIVE |
| 4 | Owner A, Main | 7 → 1 → C; title Bai tap dau tien; mô tả Enter; deadline Enter; max score 10 | DRAFT; ghi Activity ID A |
| 5 | Owner A, Assignments | 5 → A → xem eligible → nhập 0 | Publish OK; có recipient Student 4 |
| 6 | Student 4, Main | 8 → 1; tìm Activity ID A | Ghi Recipient ID R |
| 7 | Student 4, Submissions | 2 → R; Content Bai lam cua toi; URL Enter | SUBMITTED; ghi Submission ID S |
| 8 | Owner A, Main | 9 → 1 → A để kiểm tra; trong Grading chọn 3 → S → 9 → Tot | GRADED, score=9 |
| 9 | Student 4, Main | 10 → 1; trong Results chọn 2 → S | Điểm 9/10, feedback Tot |
| 10 | Owner A, Main | 13 → 9 → A | Average 9, graded Students 1 |

Muốn đối chiếu trong pgAdmin, Query Tool dùng app connection đúng database; thay 12345 trong khối sau bằng Submission ID S thật. Câu SELECT không sửa dữ liệu.

```sql
SELECT s.submission_id, r.student_id, r.activity_id,
       s.attempt_number, s.status, s.score, s.feedback
FROM submissions s
JOIN activity_recipients r ON r.recipient_id = s.recipient_id
WHERE s.submission_id = 12345;
```

Expected: student_id=4, activity_id=A, status=GRADED, score=9, feedback=Tot. Giữ các lớp/bài/lượt nộp vừa tạo để trình bày. Muốn thử tiếp Quiz hoặc học liệu, dùng lớp C ở Phần 12/13; không cần tạo database mới.

## 17. Lỗi thường gặp và cách xử lý

| Thông báo / tình huống | Nguyên nhân thường gặp | Làm tiếp thế nào |
|---|---|---|
| java/javac is not recognized | JDK chưa trên PATH | Cấu hình JDK/JAVA_HOME, mở terminal mới, kiểm tra lại -version |
| Không tìm thấy run.ps1 | Đang ở thư mục ngoài hoặc đang chạy ZIP chưa giải nén | Get-Location/Get-ChildItem; mở đúng LearnClass-demo đã giải nén |
| Missing bin/learnclass/Main.class | Thiếu bản build | Ở PowerShell chạy .\build.ps1, rồi .\run.ps1 |
| Configuration/input: Set ... | Chưa có properties hoặc thiếu URL/user/password | Kiểm tra file thật config/application.properties, key db.*; đừng đổi đuôi thành .txt |
| Kết nối vào DB khác dù đã sửa properties | Terminal đang có LEARNCLASS_* trong môi trường | Env ưu tiên hơn properties; mở terminal mới không nạp môi trường dự án khác |
| 08001 / 08006 hoặc connection refused | PostgreSQL tắt, sai host/port/database | Đối chiếu thông tin pgAdmin với db.url; bật đúng server |
| 28P01 | Sai password DB | Điền password learnclass_demo_app đã đặt; không dùng 123456 thay password DB |
| Java refuses superuser | db.user là postgres hoặc account có rolsuper | Dùng app account không superuser; kiểm tra Phần 2.4 |
| 42P01 / relation does not exist | Chưa tạo bảng hoặc nhầm database/schema | Kiểm tra current_database, 11 bảng và thứ tự 01 rồi 02; view DCL cần 05 |
| relation already exists khi chạy 01 | Schema đã có bảng | Không chạy lại 01. Kiểm tra dữ liệu đang có; dùng database mới nếu cài một bản độc lập |
| Seed requires an empty schema | Đã có dữ liệu | Không nạp lại 02; kiểm tra users/classes để tiếp tục bản hiện tại |
| current transaction is aborted | Câu trước trong transaction bị lỗi | Dừng, đọc lỗi đầu tiên; ROLLBACK ở đúng tab lỗi để kết thúc transaction, sửa nguyên nhân trước khi chạy lại |
| Lỗi dấu backslash trong Query Tool | Đã dán script riêng của psql như 00/05 | Dùng giao diện ở Phần 2 hoặc chạy psql đúng hướng dẫn; Query Tool chỉ chạy SQL phù hợp |
| Login DENIED | Sai email/password ứng dụng hoặc account BLOCKED | Dùng đúng account seed; Admin kiểm tra status, chọn Unblock nếu phù hợp |
| DENIED ở một menu | Sai vai trò hoặc sai phạm vi lớp | Main 2 xem session, chọn account đúng; Co-owner không được chấm/giao bài |
| NOT_FOUND / Invalid ID | Nhầm loại ID hoặc ID không tồn tại | Lấy ID từ danh sách tương ứng; phân biệt Class/Activity/Recipient/Submission |
| No assigned assignments / quizzes | Chưa ACTIVE, chưa được giao hoặc sai account | Owner kiểm tra thành viên và publish; Student dùng đúng Recipient ID của mình |
| CONFLICT khi join/share | Membership hoặc link đã tồn tại | Xem trạng thái/danh sách hiện tại; không lặp insert để tạo bản sao |
| NOT_DRAFT | Đang sửa/xóa/giao bài đã publish/closed | Tạo bài nháp mới để thực hành; giữ bài đã giao |
| QUIZ_ONE_CORRECT_REQUIRED | Một câu không có hoặc có nhiều đáp án đúng | Owner sửa lựa chọn trong Quiz DRAFT, mỗi câu đúng một correct=true |
| QUIZ_POINTS_MISMATCH | Tổng points khác Max score | Owner điều chỉnh points của câu DRAFT cho khớp tổng |
| Score out of range / INVALID_SCORE | Điểm sai định dạng hoặc vượt max | Dùng 0..Max score, dấu chấm, tối đa hai chữ số thập phân |
| DCL ERROR / DCL setup/input | Thiếu profile/login/view hoặc DB không có _test | Làm Phần 15; ERROR kết nối không phải DENIED đúng kỳ vọng |

Gặp lỗi kết nối không cần chạy lại CREATE TABLE/INSERT. Nếu cần nhờ hỗ trợ, gửi tên màn hình, chuỗi thao tác, ID đang dùng và thông báo lỗi; che password DB trước khi chụp terminal/properties.

## 18. Tra cứu nhanh và nguồn đối chiếu

| Muốn làm gì | Đi theo đường dẫn |
|---|---|
| Đăng nhập / biết đang dùng ai | Main 1 / Main 2 |
| Tạo lớp / xin vào lớp / duyệt | Main 6 → 1 / 4 / 6 |
| Tạo Assignment / giao bài | Main 7 → 1 / 5 |
| Xem bài được giao / nộp Assignment | Main 8 → 1 / 2 |
| Chấm Assignment | Main 9 → 3, dùng Submission ID |
| Xem điểm cá nhân / trạng thái nộp | Main 10 → 1 / 3 |
| Tạo Quiz / giao Quiz / làm Quiz | Main 11 → 1 / 9 / 11 |
| Tạo / share / đọc học liệu | Main 12 → 1 / 2 / 3 |
| Điểm trung bình một bài | Main 13 → 9, chỉ Owner |
| Demo REVOKE rồi GRANT | Main 14 → 6 → 2 → 7 → 2, sau cài DCL |
| Thoát / mở lại lần sau | 0 tại Main / .\run.ps1 trong PowerShell |

Nội dung nghiệp vụ đối chiếu trực tiếp src/learnclass/Main.java, ReportService.java, PermissionService.java, các service liên quan và sql/01_schema.sql, sql/02_seed.sql trong gói. Số menu trong tài liệu ứng với bản ngày 12/12/2026. Seed IDs chỉ là ví dụ của dữ liệu mới nạp; output thật trong console là căn cứ cho dữ liệu của bạn.

Tham khảo tên trường/thao tác pgAdmin theo tài liệu chính thức: [tạo Login/Group Role](https://www.pgadmin.org/docs/pgadmin4/latest/role_dialog.html), [tạo Database](https://www.pgadmin.org/docs/pgadmin4/latest/database_dialog.html), [đăng ký Server](https://www.pgadmin.org/docs/pgadmin4/latest/server_dialog.html), [Query Tool và Execute script](https://www.pgadmin.org/docs/pgadmin4/latest/query_tool.html). Tên/nơi đặt nút có thể khác nhẹ giữa phiên bản; luôn kiểm tra database và current_user bằng SQL trước khi tạo bảng.
