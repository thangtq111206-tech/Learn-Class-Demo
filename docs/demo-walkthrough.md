# Demo xuyên suốt và test tay T20

Dùng bản giải nén mới theo [quickstart.md](quickstart.md) hoặc giữ DB đang test. **Không reset dữ liệu của bạn**. Ghi ID/mã mới được console in ra, không đoán ID bằng seed.

## Tài khoản mẫu

Mật khẩu ứng dụng chung **123456**, khác password PostgreSQL do bạn tự đặt.

| Email | Vai trò seed |
|---|---|
| admin@test.local | ADMIN ACTIVE |
| owner.a@test.local | TEACHER, Owner lớp 101/103/104 |
| owner.b@test.local | TEACHER, Owner lớp 102 |
| member@test.local | STUDENT user 4, MEMBER ACTIVE lớp 101 |
| coowner@test.local | STUDENT user 5, CO_OWNER lớp 101, MEMBER lớp 102 |
| pending@test.local | STUDENT user 6, PENDING lớp 101 |
| blocked@test.local | STUDENT user 7, account BLOCKED |
| outsider@test.local | STUDENT user 8, chỉ lớp 102 |

DB bạn test có thể đã đổi user 4 thành Co-owner/thêm điểm/tài liệu. Luồng dưới tạo lớp mới nên không phụ thuộc thay đổi đó.

## Luồng chính

| Bước | Thao tác | Expected / ghi ID |
|---|---|---|
| 1 | Login Owner A → **6 → 1**, tên `Manual T20`, policy **2**, description tùy chọn | Create OK, code 6 ký tự; ghi Class ID **C**, code **K** |
| 2 | **0** về main, **3** logout; login member → **6 → 4 → K** | PENDING, waiting for approval |
| 3 | Logout, login Owner A → **6 → 5 → C**, rồi **6 → C → 4** | Thấy request user 4, approve OK/ACTIVE |
| 4 | Về main → **7 → 1 → C**, title `Manual T20 Assignment`, description, deadline Enter, max score 10 | DRAFT OK, ghi Activity ID **A** |
| 5 | Assignment **5 → A**, xem eligible rồi nhập **0** | Publish OK, recipients gồm user 4 |
| 6 | Logout, login member → main **8 → 1** | Thấy bài mới; ghi Recipient ID **R** |
| 7 | Submission **2 → R**, content `Bai nop T20`, URL Enter | SUBMITTED attempt 1; ghi Submission ID **S** |
| 8 | Logout, login Owner A → main **9 → 3 → S**, score **9**, feedback `Tot` | GRADED, score 9 |
| 9 | Logout, login member → main **10 → 1**, rồi **2 → S** | Xem bài của mình, score 9 và feedback Tot |
| 10 | Login Owner A → main **13 → 9 → A** | Average 9, graded Students 1 |

0 ở cuối mỗi menu là Back, main 0 là Exit. Giữ các lớp/bài mới để trình bày, không tự cleanup. Chụp terminal lúc publish, grade và xem kết quả để bổ sung ảnh nếu có. Các module khác xem [install.md](install.md).

## Ca bổ sung

| Ca | Thao tác | Expected |
|---|---|---|
| Input sai | abc ở main, sau đó số đúng | Invalid choice, không crash |
| ID sai | Owner vào 7 → 2 → abc | Invalid class/activity ID, tiếp tục menu |
| Co-owner chấm | Login coowner → main 9 | DENIED ngay, lý do cần active class Owner Teacher, không hỏi điểm/feedback |
| Sai Owner | Owner B → 9 → 3 → S | DENIED sau ID tối thiểu, không hỏi score; grade giữ 9 |
| Xem bài người khác | Co-owner 5 → 10 → 2 → S | DENIED, không lộ nội dung/điểm/feedback Student 4 |
| Báo cáo | Owner A → 13, dùng A/C mới | Missing/late/average/latest khớp dữ liệu thật |
| Quiz | Member → 11 → 10 lấy recipient → 11 làm quiz | Không thấy answer keys; nộp GRADED, xem điểm qua main 10 |
| DCL sau setup | Admin → 14 → 2, 3, 6 rồi 2, 7 rồi 2 | Đọc view OK; secret DENIED42501; REVOKE chặn, GRANT phục hồi |
| Build lại | Thoát, build.ps1 rồi run.ps1 | JDK build thành công, không cần Maven |

Test gói bằng run.ps1 **trong thư mục giải nén**, không dùng run-console.ps1 dự án gốc. Thử đường dẫn có khoảng trắng. T20 giữ WAITING_USER_TEST tới khi bạn xác nhận; chưa COMPLETE tự động.
