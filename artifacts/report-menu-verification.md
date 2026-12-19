# Kiểm thử toàn bộ menu 13

**Kết quả: PASS — 20/20 báo cáo.**

- Thời điểm: 2026-12-19T16:08:57+07:00
- Class ID: 105; Activity ID: 207.
- Đã đạt 38 kiểm tra chức năng có sẵn.
- Đối chiếu kết quả với dữ liệu bảng gốc, không chạy lại cùng câu SQL để làm đáp án.

| Mục | Báo cáo | Số dòng | Kết quả |
|---|---|---:|---|
| 1 | My active classes | 3 | PASS |
| 2 | Active class members (Owner/Co-owner) | 73 | PASS |
| 3 | Pending requests (Owner/Co-owner) | 4 | PASS |
| 4 | Class activities (Owner/Co-owner) | 10 | PASS |
| 5 | Activity recipients (Owner/Co-owner) | 73 | PASS |
| 6 | Missing submissions (Owner/Co-owner) | 12 | PASS |
| 7 | Late submissions (Owner/Co-owner) | 71 | PASS |
| 8 | Submission counts (Owner/Co-owner) | 1 | PASS |
| 9 | Average grade: latest GRADED per recipient (Owner) | 1 | PASS |
| 10 | Latest graded attempts (Owner) | 61 | PASS |
| 11 | Grade distribution (Owner) | 3 | PASS |
| 12 | Class grade summary (Owner) | 9 | PASS |
| 13 | My submitted attempts (Student) | 16 | PASS |
| 14 | My latest graded results (Student) | 14 | PASS |
| 15 | My assigned activities (Student) | 18 | PASS |
| 16 | Class documents (Owner/active Student member) | 4 | PASS |
| 17 | My created documents (Owner/Co-owner) | 4 | PASS |
| 18 | Creators with 2+ documents in class (Owner/Co-owner) | 1 | PASS |
| 19 | Activities with no recipients (Owner/Co-owner) | 1 | PASS |
| 20 | Daily submission counts, Vietnam time (Owner/Co-owner) | 21 | PASS |

## Các kiểm tra bổ sung

- PASS: All 20 report results match independent calculations from raw database rows.
- PASS: All 20 reports print the exact parameterized SQL, bound parameter values in order, then results.
- PASS: Invalid menu choices recover normally.
- PASS: Non-numeric, overflowing, zero and negative Class IDs are handled.
- PASS: Nonexistent Class/Activity IDs are handled; a valid report still works afterward.
- PASS: A Teacher cannot read another Teacher's class/grade reports.
- PASS: Student grade-report access is denied.
- PASS: Student-only reports reject a Teacher account.
- PASS: Co-owner can read class data, cannot see drafts/grades; an empty report still prints SQL.
- PASS: Ordinary Student can read class documents but cannot read management reports.
- PASS: Activity report rejects a draft activity.
- PASS: Disabled class is rejected even for its Owner.
- PASS: Current session menu retains its output.
- PASS: Anonymous report access is denied.
- PASS: Raw rows in all 8 report-related tables are unchanged after testing.

Mục 13–15 dùng tài khoản sinh viên; các mục chính còn lại dùng Teacher Owner.
Đã kiểm tra thêm Co-owner, thành viên thường, người chưa đăng nhập và Teacher khác lớp.
Không thay đổi dữ liệu nghiệp vụ hoặc cấu hình chương trình.
