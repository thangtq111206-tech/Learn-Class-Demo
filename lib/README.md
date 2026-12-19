# pgJDBC cho LearnClass console và kiểm tra JDBC

`postgresql-42.7.8.jar` là pgJDBC lấy từ Maven cache đã có trên máy, đối chiếu checksum SHA-1 của artifact cache trước khi sao chép. Các license đi kèm được giữ nguyên trong thư mục `licenses` và trong JAR.

JAR này phục vụ `scripts/check-db.ps1` để người nhận chạy chẩn đoán Java/JDBC bằng JDK, không cần Maven. Acceptance gate vẫn dùng dependency cùng phiên bản được khai báo trong pom.xml.

Không có password hoặc cấu hình database trong JAR. Source driver và tài liệu: [pgJDBC](https://jdbc.postgresql.org/).
