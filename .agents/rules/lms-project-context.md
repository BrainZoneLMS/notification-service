# Rule: Ngữ cảnh Nền tảng Đồ án LMS Microservices (LMS Project Context Rule)

## 1. Thông tin Dự án & Mục tiêu
- **Dự án:** Hệ thống Quản lý Học tập Trực tuyến — LMS (Learning Management System).
- **Môn học:** Phát triển phần mềm hướng dịch vụ (SOA / Microservices).
- **Mục tiêu:** Xây dựng nền tảng học tập trực tuyến mở (tương tự Udemy/Coursera) trên Web (React/TypeScript) và Mobile (React Native), kiểm chứng kiến trúc Microservices phân tán với độ sẵn sàng cao, chịu tải lớn.

---

## 2. Ranh giới 6 Microservices & API Gateway
Hệ thống được tổ chức thành 6 microservices độc lập xoay quanh API Gateway trung tâm:
1. **`api-gateway`:** Spring Cloud Gateway, cổng vào duy nhất, định tuyến request, xác thực JWT tập trung, rate limiting (Redis).
2. **`auth-service`:** Quản lý tài khoản, đăng ký/đăng nhập (JWT & Refresh Token rotation), phân quyền RBAC (`STUDENT`, `INSTRUCTOR`, `ADMIN`), quản trị hồ sơ cá nhân.
3. **`course-service`:** Quản lý danh mục (Categories), khóa học (Courses/Sections/Lessons), tài liệu, điều phối quy trình duyệt/xuất bản (Shadow Draft), phân phối video VOD qua MinIO Pre-signed URLs.
4. **`community-service`:** Đánh giá & nhận xét khóa học (Reviews 1-5 sao), Hỏi đáp/Thảo luận bài học (Q&A/Comments lồng nhau), Bản tin thông báo (Announcements).
5. **`enrollment-service`:** Quản lý ghi danh (Enrollments), theo dõi và đồng bộ tiến độ học tập (Watched duration >= 90%), xác thực hoàn thành khóa học, cấp chứng chỉ (Certificate PDF).
6. **`assessment-service`:** Ngân hàng câu hỏi trắc nghiệm, cấu hình bài kiểm tra (Quiz), tính giờ đếm ngược, tự động chấm điểm tức thì, xáo trộn đề.
7. **`notification-service`:** Trung tâm thông báo In-app và tiêu thụ sự kiện RabbitMQ để gửi email tự động bất đồng bộ.

---

## 3. Ngăn xếp Công nghệ Chuẩn (Technology Stack Baseline)
Mọi giải pháp kỹ thuật, đoạn mã nguồn và cấu hình do AI đưa ra phải luôn tuân thủ stack sau:
- **Ngôn ngữ & Runtime:** **Java 21 LTS** (bản build & runtime chuẩn), tương thích sẵn sàng **Java 25 LTS**.
- **Backend Framework:** **Spring Boot 4.x** (Spring Framework 7.x).
- **Xử lý Đương thời:** Tận dụng **Virtual Threads (Project Loom)** (`spring.threads.virtual.enabled=true`).
- **Chuẩn Doanh nghiệp:** **Jakarta EE 11** (Servlet 6.1, Jakarta Persistence 3.2 / Hibernate 7.x, Bean Validation 3.1).
- **JSON Library:** **Jackson 3** mặc định.
- **Cơ sở dữ liệu:** **PostgreSQL 15+** áp dụng triệt để nguyên tắc **Database-per-service** (6 databases độc lập, tuyệt đối không cross-join).
- **Quản lý Migration:** **Flyway** (`db/migration/V1__...sql`, `V2__seed_data.sql`).
- **Caching & Phiên:** **Redis 7.x** (danh mục khóa học, blacklist token khi đăng xuất, rate limiting).
- **Lưu trữ Đối tượng & Video:** **MinIO** (S3-compatible, bảo vệ video học liệu bằng Pre-signed URLs có thời hạn).
- **Giao tiếp Đồng bộ:** RESTful APIs, Spring Cloud OpenFeign, OpenAPI 3.0 / Swagger UI.
- **Giao tiếp Bất đồng bộ:** **RabbitMQ 3.12+** (AMQP Topic Exchange, quy ước đặt tên event `lms.<domain>.<entity>.<action>`).
- **Frontend & Mobile:** React 18+ (TypeScript), Vite, Tailwind CSS / Shadcn UI / Ant Design; React Native cho Mobile.
- **Đóng gói & Hạ tầng:** Docker Engine & Docker Compose (khởi chạy toàn hệ sinh thái bằng 1 lệnh `docker compose up -d`).

---

## 4. Các Bất biến & Quy ước Nghiệp vụ Cốt lõi
- **Trạng thái Khóa học:** `DRAFT` (nháp chưa duyệt) $\rightarrow$ `PENDING_REVIEW` (chờ duyệt xuất bản) $\rightarrow$ `PUBLISHED` (đang phát hành) $\rightarrow$ `SUSPENDED` (tạm ẩn).
- **Cơ chế Cập nhật Đề cương (Shadow Draft):** Khóa học đã `PUBLISHED` khi được Giảng viên sửa đổi sẽ tạo bản nháp song song (`PENDING_UPDATE_REVIEW`). Học viên tiếp tục học bản live bình thường cho đến khi Admin phê duyệt bản cập nhật.
- **Điều kiện Hoàn thành Bài học & Khóa học:**
  - Bài học video: Thời lượng xem thực tế $\ge 90\%$ tổng thời lượng.
  - Khóa học: Hoàn thành 100% bài học bắt buộc + đạt điểm qua (Passing score) tất cả bài Quiz bắt buộc.
- **Chứng chỉ (Certificates):** Tự động phát hành mã UUID bất biến khi đủ điều kiện, không thể sửa đổi sau khi cấp.

---

## 5. Bản đồ Tài liệu Tham chiếu trong Workspace
Khi cần chi tiết hóa, AI chủ động tra cứu các tài liệu có sẵn:
- `requirements/01_Overview.md` (`SPEC-001`): Tổng quan mục tiêu, phạm vi và công nghệ.
- `requirements/02_SRS.md` (`REQ-001`): Đặc tả yêu cầu chức năng và ma trận Use Cases.
- `requirements/usecases/`: 39 Use Cases chi tiết (Actor, Preconditions, Main/Alternate flows).
- `design/DES-001.md` (`DES-001`): Thiết kế kiến trúc C4 Context/Container và ma trận giao tiếp.
- `design/adr/` (`ADR-001` đến `ADR-005`): Các quyết định kiến trúc cốt lõi đã chốt.
- `INDEX.md`: Bản đồ chỉ mục toàn bộ tài liệu dự án.