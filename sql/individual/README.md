# 60 câu lệnh SQL cá nhân LearnClass

Ba file SQL dưới đây dành cho ba thành viên. Mỗi file có đúng 20 câu được đánh số, ghi loại, kỹ thuật, yêu cầu và lệnh/thao tác thực hiện.

| Thành viên | Chủ đề | File |
|---|---|---|
| Thành viên 1 | Người dùng, lớp và thành viên | [Thanh_vien_1.sql](Thanh_vien_1.sql) |
| Thành viên 2 | Assignment, giao bài, bài nộp và điểm | [Thanh_vien_2.sql](Thanh_vien_2.sql) |
| Thành viên 3 | Quiz, câu hỏi, đáp án và học liệu | [Thanh_vien_3.sql](Thanh_vien_3.sql) |

## Cơ cấu 20 câu của mỗi người

| Câu | Loại | Kỹ thuật |
|---|---|---|
| 01–07 | CB | SELECT, JOIN, GROUP BY, HAVING |
| 08 | CB | INSERT |
| 09 | CB | UPDATE |
| 10 | CB | DELETE |
| 11 | NC – A | Truy vấn lồng |
| 12 | NC – A | CTE (WITH) |
| 13 | NC – A | View |
| 14 | NC – A | Index |
| 15 | NC – B | Function |
| 16 | NC – B | Procedure |
| 17 | NC – B | Trigger |
| 18 | NC – B | Transaction |
| 19 | NC – B | Role/Permission |
| 20 | NC – B | Backup/Restore |

Mỗi thành viên có 7 câu SELECT và 3 câu ghi dữ liệu trong phần CB, đủ 10 kỹ thuật NC, đề bài và câu lệnh khác nhau giữa các thành viên. Các bước tạo đối tượng, gọi hàm, kiểm chứng kết quả và dọn dữ liệu thuộc cùng một câu NC.

## Thực hành trên pgAdmin

1. Chuẩn bị database `learnclass_demo_test` từ `01_schema.sql`, `02_seed.sql` và `07_seed_large.sql`. Giữ 8 tài khoản gốc và dữ liệu mẫu lớn. Từng người dùng bản database thực hành riêng để kết quả không bị ảnh hưởng bởi thao tác của thành viên khác.
2. Mở Query Tool của database bằng account sở hữu 11 bảng (ví dụ `learnclass_demo_app`), mở file SQL được phân công.
3. Bôi đen từng khối `-- CÂU nn` và chạy. Câu 01–07, 11–12 trả trực tiếp kết quả. Với câu có `BEGIN; ... ROLLBACK;`, có thể chạy đến câu SELECT/RETURNING/EXPLAIN, chụp kết quả, sau đó chạy `ROLLBACK;` trong cùng Query Tool. View, Index, Function, Procedure và Trigger tạo trong transaction và được hoàn tác sau thử nghiệm. Khi gặp lỗi, chạy `ROLLBACK;` trước khi làm câu tiếp theo.
4. Câu 18 có ba trạng thái cần minh chứng: sau COMMIT, trong transaction thay đổi, và sau ROLLBACK. Chạy từng đoạn để thấy kết quả, rồi thực hiện đầy đủ khối DELETE/COMMIT dọn bản ghi thử ở cuối câu. Câu INSERT thử có thể làm số ID tự sinh tăng, dù bản ghi thử đã được xóa hoặc rollback.
5. Câu 19 mở Query Tool khác, vẫn tại `learnclass_demo_test` nhưng kết nối bằng PostgreSQL admin có quyền tạo role (ví dụ `postgres`). Chụp quyền sau GRANT, kết quả truy vấn/thay đổi theo quyền và giá trị `false` sau REVOKE. Chạy `ROLLBACK` để kết thúc thử nghiệm.
6. Câu 20 thực hiện phần Terminal trong comment kèm từng file. Dùng PowerShell tại thư mục lưu bài riêng, xác nhận `Get-Command pg_dump,psql,createdb` tìm được công cụ PostgreSQL. Tạo database `kiemtra` trống của từng người. Lệnh dump bảng phụ thuộc phục vụ FK khi restore, sau đó dump/restore đúng bảng đích. Chạy câu SELECT kiểm chứng ở cả database nguồn và đích. Nếu `kiemtra` đang có dữ liệu từ lần tập trước, dùng một database kiểm tra mới và thay tên `kiemtra` trong tất cả các lệnh. Các lệnh Terminal có thể đổi host/port/user theo môi trường cài đặt.

Tài khoản PostgreSQL dùng mật khẩu khi cài DB. Mật khẩu `123456` dành cho user trong chương trình Java LearnClass.

## Kết quả đối chiếu trên seed sạch

Đã chạy tất cả 60 câu trên PostgreSQL 18.6 với cơ sở dữ liệu thử riêng, có đúng 1.220 users. Cả ba file đều hoàn thành thành công. Ba bảng backup/restore được đối chiếu cả số dòng, nội dung từng hàng và giá trị tổng hợp. Toàn bộ hàng nghiệp vụ 11 bảng trước và sau khi chạy ba file khớp nhau.

| Kiểm tra | Thành viên 1 | Thành viên 2 | Thành viên 3 |
|---|---|---|---|
| Câu 08–10 | 1 dòng INSERT, UPDATE, DELETE | 1 dòng INSERT, UPDATE, DELETE | 1 dòng INSERT, UPDATE, DELETE; tài liệu gốc còn |
| Câu 13 | View trả 20 Co-owner | View trả 34 lớp | View trả 49 tài liệu |
| Câu 14 | Index thành viên tồn tại | Index bài nộp tồn tại | Index học liệu tồn tại |
| Câu 15 | 2 sinh viên ACTIVE lớp 101 | 1 lượt nộp muộn bài 203 | 5 lượt Quiz có điểm tính lại khớp dữ liệu lưu |
| Câu 16 | PENDING → ACTIVE | score 8 → 9 | Tiêu đề được đổi và bỏ khoảng trắng |
| Câu 17 | Email được lowercase/trim | Điểm 11 bị chặn, điểm 9 giữ nguyên | Câu hỏi thuộc Assignment bị từ chối |
| Câu 18 | ACTIVE → BLOCKED → ACTIVE | PUBLISHED → CLOSED → PUBLISHED | Link tồn tại → bị xóa → tồn tại |
| Câu 19 | Quyền SELECT bị thu hồi | Không đọc được score, quyền đọc status bị thu hồi | Không sửa được file_url, quyền sửa title bị thu hồi |
| Câu 20 | `class_members`: 2.406 dòng | `activities`: 306 dòng | `documents`: 49 dòng |

Các kết quả có thể thay đổi đúng theo dữ liệu nếu bạn thao tác thêm trong console. Số dòng kiểm chứng trên được lấy ngay sau khi dựng seed gốc và seed lớn.

## Hồ sơ cá nhân cần tự hoàn thiện

- Điền họ tên và MSSV ở đầu file của mình.
- Mỗi người trực tiếp chạy 20 câu, chụp câu lệnh và kết quả trong pgAdmin/Terminal, quay video màn hình. Với câu nhiều bước, lưu ảnh chứng minh tạo đối tượng và kết quả gọi/kiểm tra.
- Lưu ảnh/video mang số câu để ghép vào báo cáo nhóm ở task sau. 60 log kiểm thử chỉ là bằng chứng kỹ thuật của bộ câu, không thay cho ảnh và video do từng thành viên thực hiện.
- Tự luyện biến đổi câu trước buổi đánh giá, đặc biệt Backup/Restore. Bảng `users` của schema này không có FK đi ra nên có thể dùng để luyện thẻ sao lưu một bảng không có FK khác với ba bảng đã làm.
