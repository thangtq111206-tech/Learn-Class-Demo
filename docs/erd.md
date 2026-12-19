# Mô hình dữ liệu LearnClass

Nguồn kiểm chứng: `sql/01_schema.sql`. Mô hình giữ **11 bảng**, một view DCL không tính là bảng. Các sơ đồ dưới đây tách theo quan hệ để dễ đọc; tên bảng lặp lại chỉ cùng một bảng.

## Lớp và thành viên

```mermaid
erDiagram
    users ||--o{ classes : owns
    users ||--o{ class_members : joins
    classes ||--o{ class_members : contains
```

Owner là `classes.owner_id`. Co-owner là `class_members.class_role`, không phải system role của users. `class_members` có PK ghép `(class_id,user_id)`; Owner không cần một membership để sở hữu lớp. FK chỉ đảm bảo tồn tại user; service mới xác nhận Owner là Teacher ACTIVE.

## Giao bài và lượt nộp

```mermaid
erDiagram
    classes ||--o{ activities : contains
    activities ||--o{ activity_recipients : assigned
    users ||--o{ activity_recipients : receives
    activity_recipients ||--o{ submissions : attempts
```

Assignment và Quiz dùng chung activities, phân biệt bằng type. Recipient là một Student được giao một activity; UNIQUE `(activity_id,student_id)`. Submission tham chiếu recipient, không tham chiếu class trực tiếp; UNIQUE `(recipient_id,attempt_number)` giữ lịch sử từng lần nộp.

## Quiz

```mermaid
erDiagram
    activities ||--o{ quiz_questions : questions
    quiz_questions ||--o{ quiz_options : options
    submissions ||--o{ quiz_answers : records
    quiz_questions ||--o{ quiz_answers : answered
    quiz_options ||--o{ quiz_answers : chosen
```

FK ghép `(option_id,question_id)` của quiz_answers bảo đảm option thuộc đúng question; UNIQUE `(submission_id,question_id)` chỉ một lựa chọn mỗi câu trong một lượt. Service kiểm tra question thuộc chính Quiz của submission. Câu bỏ qua không có answer row, tính 0.

## Học liệu

```mermaid
erDiagram
    users ||--o{ documents : creates
    documents ||--o{ class_documents : shared
    classes ||--o{ class_documents : receives
```

PK `(class_id,document_id)` loại link trùng. Gỡ khỏi một lớp chỉ xóa class_documents, không xóa documents hoặc link lớp khác.

## Từ điển bảng và ràng buộc

| Bảng | Khóa chính | Khóa ngoại / UNIQUE chính | CHECK / ý nghĩa |
|---|---|---|---|
| users | user_id | email UNIQUE | ADMIN/TEACHER/STUDENT; ACTIVE/BLOCKED; tên không rỗng; password_hash có salt |
| classes | class_id | owner_id → users; join_code UNIQUE | OPEN/APPROVAL; ACTIVE/DISABLED; console sinh code 6 ký tự, DB vẫn chấp nhận seed cũ dài tối đa 32 |
| class_members | class_id, user_id | classes, users | MEMBER/CO_OWNER; PENDING/ACTIVE/REJECTED/BLOCKED/LEFT; requested_at/joined_at |
| activities | activity_id | class_id → classes | ASSIGNMENT/QUIZ; DRAFT/PUBLISHED/CLOSED; max_score > 0; deadline nullable |
| activity_recipients | recipient_id | activity_id → activities, student_id → users; UNIQUE activity/student | assigned_at ghi thời điểm giao |
| submissions | submission_id | recipient_id → activity_recipients; UNIQUE recipient/attempt | attempt > 0, score ≥ 0 hoặc NULL; IN_PROGRESS/SUBMITTED/GRADED |
| quiz_questions | question_id | activity_id → activities | text không rỗng; points ≥ 0 |
| quiz_options | option_id | question_id → quiz_questions; UNIQUE option/question | option_text không rỗng; is_correct Boolean |
| quiz_answers | answer_id | submission_id → submissions, question_id → quiz_questions, ghép option/question → quiz_options; UNIQUE submission/question | Bảo toàn lựa chọn theo câu |
| documents | document_id | created_by → users | title/file_url không rỗng, created_at |
| class_documents | class_id, document_id | classes, documents | shared_at, không link trùng |

Các ID đơn là BIGINT identity; điểm NUMERIC(10,2), thời gian TIMESTAMPTZ. FK chứa ON DELETE CASCADE được khai báo ở script gốc cho chuỗi class→activity→recipient→submission và các liên kết phù hợp; FK users không tự xóa người dùng. Java chỉ cho xóa activity DRAFT, không cung cấp thao tác xóa lớp/người dùng.

`v_public_users` chiếu 5 cột users, loại password_hash; quyền PostgreSQL xem [postgresql-permissions.md](postgresql-permissions.md). Các quy tắc chéo bảng (membership ACTIVE, quyền đúng lớp, score ≤ max_score, đúng một answer key/câu trước publish, tổng points) được service JDBC kiểm tra trong transaction, **không mô tả sai rằng CHECK đã đảm bảo chúng**.
