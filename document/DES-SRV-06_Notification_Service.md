---
id: DES-SRV-06
type: design
title: Đặc tả Thiết kế Chi tiết Notification Service (Service Design Specification)
status: approved
version: 1.0
last_updated: 2026-11-13
relates_to: [DES-001, REQ-001, REF-003, ADR-001, ADR-002, ADR-003, ADR-004, ADR-005, ADR-007, ADR-008, ADR-009, UC-COM-06, UC-GUEST-03, UC-GUEST-04, UC-STU-01, UC-STU-05, UC-STU-06, UC-STU-07, UC-STU-10, UC-INS-07, UC-INS-08, UC-INS-09, UC-INS-11, UC-ADM-01, UC-ADM-02, UC-ADM-03]
---

# DES-SRV-06 — ĐẶC TẢ THIẾT KẾ CHI TIẾT NOTIFICATION SERVICE

> **Mục đích:** Tài liệu này đặc tả chi tiết kiến trúc tầng dịch vụ của **Notification Service** (`DES-SRV-06`), đóng vai trò là Trung tâm thông báo trong ứng dụng (In-app Notification Center) và Động cơ phát tán Email giao dịch tự động bất đồng bộ (Automated Transactional Email Engine) từ các sự kiện nghiệp vụ trong toàn bộ hệ sinh thái LMS. Dịch vụ đảm bảo tính cô lập lỗi (`NFR-REL-01`), triệt tiêu phụ thuộc vòng lặp đồng bộ nhờ nguyên tắc Event-Carried State Transfer (ECST), và thực thi cơ chế tiêu thụ thông điệp bất biến, chống trùng lặp (Idempotent Consumer) theo các quyết định kiến trúc từ [ADR-001](../adr/ADR-001.md) đến [ADR-009](../adr/ADR-009.md).

---

## Mục lục (Table of Contents) {#table-of-contents}

* 1. [Tổng quan & Ranh giới Dịch vụ (Service Overview & Boundary)](#section-1-overview)
  * 1.1. [Mục đích Dịch vụ (Purpose)](#overview-purpose)
  * 1.2. [Ranh giới Trách nhiệm (Responsibilities & Boundary)](#overview-boundary)
  * 1.3. [Công nghệ & Ánh xạ Cổng Dịch vụ (Tech Stack & Port Mapping)](#overview-techstack)
* 2. [Bản đồ Use Cases & Luồng Nghiệp vụ (Use Cases Mapping)](#section-2-usecases)
  * 2.1. [Nhóm Use Cases Chủ trì Trực tiếp (Primary Owner — 1 UC)](#usecases-primary)
  * 2.2. [Nhóm Kịch bản Gửi Email Tự động & Tiêu thụ Sự kiện (Collaborator — 12+ UCs)](#usecases-collaborator)
  * 2.3. [Luồng Tuần tự Nghiệp vụ Trọng yếu (Sequence Diagrams)](#sequence-diagrams)
  * 2.4. [Data Flow & Table Interaction](#data-flow)
* 3. [Thiết kế Cơ sở Dữ liệu Cấp Dịch vụ (Database Design)](#section-3-database)
  * 3.1. [Sơ đồ Thực thể Quan hệ (Mermaid ERD)](#database-erd)
  * 3.2. [Đặc tả Chi tiết Các Bảng Dữ liệu (Schema Tables)](#database-tables)
  * 3.3. [Chiến lược Chỉ mục Tối ưu (Indexing Strategy)](#database-indexes)
* 4. [Quy tắc Nghiệp vụ & Bất biến Miền (Business Invariants)](#section-4-invariants)
  * 4.1. [Danh mục Quy tắc Nghiệp vụ Trọng yếu](#business-rules)
  * 4.2. [Xử lý Tình huống Biên (Edge Cases)](#edge-cases)
* 5. [Hợp đồng RESTful API Chính (API Contracts)](#section-5-api)
  * 5.1. [Danh mục Public REST APIs (`/api/v1/**`)](#api-public-list)
  * 5.2. [Danh mục Internal APIs (`/internal/**`)](#api-internal-list)
  * 5.3. [Đặc tả Chi tiết Từng Endpoint Cốt lõi](#api-endpoint-details)
* 6. [Giao tiếp Liên Dịch vụ & Xử lý Bất đồng bộ (Inter-service Communication)](#section-6-communication)
  * 6.1. [Sự kiện Xuất bản qua RabbitMQ (Published Events)](#events-published)
  * 6.2. [Sự kiện Lắng nghe từ RabbitMQ (Subscribed Events & Event Matrix)](#events-subscribed)
  * 6.3. [Đối chiếu Topology, Queues, Bindings & Dead-Letter Handling](#rabbitmq-topology)
  * 6.4. [Xử lý Khử trùng lặp Idempotency qua `consumed_events`](#idempotency-deduplication)
  * 6.5. [Lời gọi Đồng bộ OpenFeign Ra Ngoài (Outbound REST Calls)](#openfeign-outbound)
  * 6.6. [Tích hợp Dịch vụ Email Ngoại vi (SMTP Integration)](#smtp-integration)
* 7. [Bảo mật, Bộ nhớ đệm & Khả năng Phục hồi (NFR & Resilience)](#section-7-nfr)
  * 7.1. [Bảo mật & Phân quyền Truy cập (Security & RBAC)](#security-rbac)
  * 7.2. [Chiến lược Bộ đệm Redis cho Số lượng Thông báo Chưa đọc](#redis-caching)
  * 7.3. [Khả năng Chịu lỗi & Từ điển Mã lỗi RFC 7807 (Problem Details)](#resilience-errors)
  * 7.4. [Cấu hình Luồng Ảo Java 21 & Xử lý Tác vụ Mail Bất đồng bộ (Virtual Threads per ADR-007)](#virtual-threads-mail)
  * 7.5. [Cấu hình Kỹ thuật Nền tảng (Platform Technical Configurations)](#platform-configs)

---

## 1. Tổng quan & Ranh giới Dịch vụ (Service Overview & Boundary) {#section-1-overview}

### 1.1. Mục đích Dịch vụ (Purpose) {#overview-purpose}
**Notification Service** là dịch vụ vệ tinh chuyên trách (Dedicated Satellite Service) đóng vai trò trung tâm liên lạc thông tin xuyên suốt nền tảng LMS. Dịch vụ chịu trách nhiệm tiếp nhận, chuyển hóa và phát tán thông điệp đến người dùng qua hai kênh chủ lực: **Thông báo trong ứng dụng (In-app Notifications)** và **Thư điện tử giao dịch (Transactional Emails)**.

Bằng cách hoạt động hoàn toàn hướng sự kiện (Event-driven Architecture), Notification Service giải phóng các Core Microservices (Auth, Course, Enrollment, Assessment, Community) khỏi gánh nặng xử lý I/O chậm chạp của giao thức SMTP và việc lưu vết trạng thái đọc/chưa đọc thông báo. Dịch vụ này hiện thực hóa nguyên tắc phân tách mối quan tâm (Separation of Concerns), đảm bảo người dùng nhận được thông báo kịp thời về tiến trình học tập, tương tác thảo luận và các thông tin quản trị quan trọng mà không làm suy giảm hiệu năng luồng xử lý chính.

### 1.2. Ranh giới Trách nhiệm (Responsibilities & Boundary) {#overview-boundary}

#### Thuộc trách nhiệm của dịch vụ (In-Scope Domain — Single Source of Truth):
* **Trung tâm Thông báo Trong Ứng dụng (In-app Notification Center):** Lưu trữ bất biến, phân trang tải lười / cuộn vô tận (Lazy loading / Infinite scroll), lọc theo danh mục (`type`), trạng thái (`isRead`), sắp xếp an toàn theo danh sách trường cho phép (`createdAt`, `updatedAt`, `isRead`, `readAt`, `type`), đánh dấu đã đọc (`read`) và đánh dấu đã đọc toàn bộ (`read-all`) thông báo cá nhân cho mọi đối tượng người dùng (`STUDENT`, `INSTRUCTOR`, `ADMIN`) theo Use Case [`UC-COM-06`](../../requirements/usecases/UC-COM-06.md). Hệ thống áp dụng chính sách lưu trữ bất biến (Immutable Storage Policy) để bảo toàn dữ liệu kiểm toán, không cung cấp tính năng xóa cho người dùng cuối; cờ `is_deleted` được duy trì trong CSDL để tương thích ngược schema.
* **Cung cấp API Gửi Email OTP Trực tiếp Nội bộ (Direct Internal OTP Email API):** Cung cấp endpoint REST nội bộ `POST /internal/notifications/email/otp` cho phép Auth Service hoặc các dịch vụ nội bộ yêu cầu phát tán email chứa mã OTP xác thực/đặt lại mật khẩu qua hạ tầng SMTP bất đồng bộ.
* **Quản lý Bộ đếm Chưa đọc (Unread Count Tracker):** Tính toán và lưu bộ đệm số lượng thông báo chưa đọc phục vụ hiển thị biểu tượng chuông (Badge Notification Icon) trên Web SPA và Mobile App với độ trễ cực thấp (< 2ms qua Redis).
* **Tiêu thụ Sự kiện Bất đồng bộ Toàn diện (Universal Domain Event Consumer):** Đăng ký hàng đợi và tiêu thụ 15 Domain Events phát sinh từ cả 5 microservices chức năng của hệ thống thông qua Topic Exchange `lms.events` theo đúng [ADR-001](../adr/ADR-001.md).
* **Khử Trùng lặp Thông điệp (Idempotent Consumer):** Thực thi cơ chế ghi nhận và kiểm tra khóa định danh thông điệp duy nhất (`eventId`) vào bảng `consumed_events` nhằm ngăn ngừa việc tạo thông báo trùng hoặc gửi email lặp lại khi có sự cố re-delivery trên Message Broker.
* **Biên dịch Mẫu Thông báo Động (Template Engine & Rendering):** Quản lý danh mục mẫu thông báo đa kênh (`notification_templates`), tự động nạp các tham số ngữ cảnh (Context Variables) từ payload ECST của sự kiện để dựng nội dung HTML Email (qua Thymeleaf) và văn bản thông báo In-app.
* **Gửi Thư điện tử Giao dịch & Quản lý Nhật ký (Transactional Email Dispatcher & Audit Log):** Đóng gói và gửi email qua máy chủ SMTP (hoặc Mail Gateway ngoại vi), quản lý trạng thái phát hành (`PENDING`, `SENT`, `FAILED`), lưu vết lịch sử giao dịch (`email_logs`), khóa lạc quan (`version`) chống xung đột và thực hiện cơ chế gửi lại (Retry Policy) khi gặp sự cố mạng tạm thời.

#### Không thuộc trách nhiệm của dịch vụ (Out-of-Scope / Hand-off):
* **Không xác thực chữ ký JWT hay duy trì phiên đăng nhập:** Trách nhiệm thẩm định tính hợp lệ của Access Token và giải mã Claims thuộc về **API Gateway** ([ADR-005](../adr/ADR-005.md), [DES-001](../DES-001.md) §5.1). Notification Service là Resource Server nội bộ, chỉ tiếp nhận danh tính và vai trò người dùng đã được Gateway kiểm tra và chuyển tiếp qua các HTTP Headers chuẩn hóa (`X-User-Id`, `X-User-Roles`).
* **Không lưu trữ hồ sơ hay danh bạ người dùng:** Thông tin tài khoản, mật khẩu, họ tên, email gốc thuộc quyền quản lý độc quyền của **Auth & Identity Service** (`DES-SRV-01`). Notification Service chỉ sử dụng email và họ tên được cung cấp sẵn bên trong payload sự kiện (theo nguyên tắc ECST) hoặc `recipient_email` tại thời điểm gửi.
* **Không phát hành Domain Events nghiệp vụ ra bên ngoài (Leaf Service):** Notification Service nằm ở tầng cuối cùng của chuỗi xử lý nghiệp vụ hướng sự kiện (Choreography Leaf Consumer). Dịch vụ không xuất bản thêm Domain Event nào lên RabbitMQ để tránh tạo chu trình phụ thuộc vòng lặp.
* **Không lưu trữ tệp nhị phân đính kèm (Video, PDF chứng chỉ):** Toàn bộ tệp phương tiện và chứng chỉ được lưu trữ trên **MinIO Object Storage** ([ADR-007](../adr/ADR-007.md)). Notification Service chỉ nhúng siêu liên kết tải về (Download Link / Pre-signed URL) do các service nguồn cung cấp vào nội dung thông báo.
* **Không gọi đồng bộ ngược lại các Domain Services (No REST Query Storm):** Tuân thủ tuyệt đối nguyên tắc Event-Carried State Transfer (ECST) của [ADR-001](../adr/ADR-001.md). Dịch vụ không bao giờ gọi OpenFeign ngược lại Auth, Course, Enrollment, Assessment hay Community để truy vấn thêm dữ liệu hiển thị.

### 1.3. Công nghệ & Ánh xạ Cổng Dịch vụ (Tech Stack & Port Mapping) {#overview-techstack}

* **Ngôn ngữ & Nền tảng:** Java 21 (LTS) kết hợp Project Loom Virtual Threads (`ADR-007`).
* **Framework:** Spring Boot 4.x / Spring Cloud 2025.x (Spring WebMVC, Spring Data JPA, Spring Validation).
* **Động cơ Dựng giao diện Email:** Thymeleaf Template Engine 3.x (hỗ trợ Internationalization i18n và HTML layout).
* **Thư viện Mail Client:** Spring Boot Starter Mail (`JavaMailSender`) kết nối giao thức SMTP TLS/SSL (Cổng 587/465).
* **Cơ sở dữ liệu:** PostgreSQL 16 (`notification_db`, container `postgres_notif`), kết nối qua HikariCP Connection Pool (Port nội bộ `5432`).
* **Bộ nhớ đệm & Đếm nhanh:** Redis Standalone/Cluster v7.x (Port nội bộ `6379`), sử dụng Spring Data Redis với Lettuce client.
* **Message Broker:** RabbitMQ 3.13+ (Virtual host `/lms`, Topic Exchange `lms.events`, Consumer Queue `notification.events.queue`, Dead-Letter Exchange `lms.events.dlx`, Port nội bộ `5672`).
* **Cổng Container Nội bộ:** `8086` (Ánh xạ qua Docker network `lms-app-net`, không mở port trực tiếp ra host máy chủ - theo `DES-001` §5.2 và `ADR-008`).
* **Phân vùng Mạng Docker:** Tham gia đồng thời 2 mạng nội bộ:
  * `lms-app-net`: Tiếp nhận định tuyến từ API Gateway, kết nối RabbitMQ Broker, kết nối Redis Cache.
  * `lms-data-net`: Mạng cách ly Zero-Trust kết nối trực tiếp JDBC tới CSDL PostgreSQL `postgres_notif` (:5432).
* **Giám sát & Đo lường:** Spring Boot Actuator (`GET /actuator/health`, `GET /actuator/prometheus` theo `ADR-004`).

---

## 2. Bản đồ Use Cases & Luồng Nghiệp vụ (Use Cases Mapping) {#section-2-usecases}

Theo bảng phân bổ trách nhiệm kiến trúc tại [DES-001 §8.3 (Service Inventory Traceability Matrix)](../DES-001.md#L1673) và tài liệu yêu cầu [02_SRS.md](../../requirements/02_SRS.md), **Notification Service** chịu trách nhiệm chính (**Primary Owner**) đối với Use Case [`UC-COM-06`](../../requirements/usecases/UC-COM-06.md), đồng thời đóng vai trò là "Trung tâm Phối hợp & Tiêu thụ Dữ liệu Bất đồng bộ" (**Collaborator / Event Consumer**) cho **12+ Use Cases** trong toàn hệ thống:

### 2.1. Nhóm Use Cases Chủ trì Trực tiếp (Primary Owner — 1 UC) {#usecases-primary}

| Mã Use Case | Tên Use Case | Vai trò Thực hiện | Độ Phức tạp | Trọng tâm Xử lý Kỹ thuật |
| :--- | :--- | :--- | :---: | :--- |
| **`UC-COM-06`** | **Quản lý thông báo trong ứng dụng** | Student, Instructor, Admin | Trung bình | • Cung cấp giao diện hộp thư thông báo (In-app Notification Center) cho mọi tài khoản đã đăng nhập.<br>• Phân trang danh sách thông báo theo cơ chế cuộn lười / phân trang vô tận (Lazy loading / Infinite scroll: `GET /api/v1/notifications?page={page}&size={size}`), hỗ trợ lọc theo trạng thái đọc (`isRead`) và danh mục (`type`), sắp xếp an toàn theo danh sách trường cho phép (`createdAt`, `updatedAt`, `isRead`, `readAt`, `type`).<br>• Cung cấp API cập nhật trạng thái đọc tức thời cho từng thông báo (`PATCH /api/v1/notifications/{id}/read`) và toàn bộ thông báo (`PATCH /api/v1/notifications/read-all`).<br>• Thực thi chính sách lưu trữ bất biến (Immutable storage policy), không cung cấp API xóa cho người dùng để đảm bảo toàn vẹn dữ liệu kiểm toán; yêu cầu gọi HTTP DELETE bị từ chối với HTTP 405 Method Not Allowed.<br>• Tự động đồng bộ và xóa cache số lượng chưa đọc (`notification:unread:{userId}`) trên Redis. |

### 2.2. Nhóm Kịch bản Gửi Email Tự động & Tiêu thụ Sự kiện (Collaborator / Event Consumer — 12+ UCs) {#usecases-collaborator}

Notification Service tiêu thụ trọn vẹn 15 Domain Events phát hành từ 5 domain microservices nhằm thực hiện các kịch bản gửi email và tạo thông báo in-app tự động:

| Mã Use Case | Tên Use Case Nguồn | Microservice Phát hành | Sự kiện Tiêu thụ (Event Name) | Kênh Xử lý | Kịch bản Thông báo & Email Tự động Thực hiện |
| :--- | :--- | :--- | :--- | :---: | :--- |
| **`UC-GUEST-03`** | Đăng ký tài khoản | Auth & Identity | `USER_REGISTERED` | Email | Gửi email chào mừng và xác thực tài khoản kèm liên kết kích hoạt/mã OTP xác nhận (`verifyToken`). |
| **`UC-GUEST-04`** | Yêu cầu khôi phục mật khẩu | Auth & Identity | `PASSWORD_RESET_REQUESTED` | Email | Gửi email hướng dẫn đặt lại mật khẩu kèm token bí mật có thời hạn 15 phút (`expiresAt`). |
| **`UC-INS-07`** | Nộp duyệt khóa học mới | Course & Content | `COURSE_SUBMITTED` | In-app | Tạo thông báo cho toàn bộ Quản trị viên (Admin) về khóa học mới chờ duyệt; gửi thông báo xác nhận đã nộp cho Giảng viên. |
| **`UC-ADM-01`** | Kiểm duyệt khóa học mới | Course & Content | `COURSE_APPROVED`<br>`COURSE_REJECTED` | In-app + Email | **Approve:** Gửi email chúc mừng và thông báo in-app khóa học đã được xuất bản chính thức.<br>**Reject:** Gửi email và thông báo in-app thông tin từ chối kèm lý do thẩm định chi tiết. |
| **`UC-ADM-03`** | Tạm ẩn / Gỡ bỏ khóa học | Course & Content | `COURSE_SUSPENDED` | In-app + Email | Gửi thông báo khẩn cấp và email cảnh báo cho Giảng viên về việc khóa học bị tạm ẩn do vi phạm chính sách hoặc bản quyền. |
| **`UC-ADM-02`<br>`UC-INS-11`** | Duyệt cập nhật khóa học (Shadow Draft) | Course & Content | `COURSE_UPDATED` | In-app | • Thông báo cho Giảng viên: Bản cập nhật khóa học đã được phê duyệt và phát hành.<br>• Thông báo hàng loạt cho toàn bộ Học viên đang ghi danh: Khóa học vừa có bài học/nội dung mới được bổ sung. |
| **`UC-STU-01`** | Ghi danh khóa học | Enrollment & Progress | `ENROLLMENT_CREATED` | In-app + Email | Tạo thông báo in-app chào mừng và gửi email biên nhận xác nhận ghi danh thành công kèm liên kết vào học ngay. |
| **`UC-STU-07`** | Làm bài kiểm tra (Quiz) | Assessment | `QUIZ_SUBMITTED` | In-app | Tạo thông báo in-app tổng kết kết quả chấm thi trắc nghiệm (Điểm số, Trạng thái Đạt/Không đạt, Điểm cao nhất hiện tại). |
| **`UC-STU-10`** | Nhận Chứng chỉ tốt nghiệp | Enrollment & Progress | `COURSE_COMPLETED`<br>`CERTIFICATE_ISSUED` | In-app + Email | • `COURSE_COMPLETED`: Thông báo in-app chúc mừng học viên hoàn thành 100% lộ trình.<br>• `CERTIFICATE_ISSUED`: Gửi email chúc mừng tốt nghiệp trang trọng kèm mã tra cứu UUID bất biến và đường dẫn tải Giấy chứng nhận PDF. |
| **`UC-STU-05`** | Hỏi đáp Q&A dưới bài học | Community & Engagement | `QA_QUESTION_POSTED`<br>`QA_ANSWER_POSTED` | In-app | • `QA_QUESTION_POSTED`: Thông báo cho Giảng viên phụ trách có câu hỏi mới cần giải đáp.<br>• `QA_ANSWER_POSTED`: Thông báo cho người đặt câu hỏi về phản hồi mới từ Giảng viên/bạn học. |
| **`UC-STU-06`** | Đánh giá & Nhận xét khóa học | Community & Engagement | `COURSE_REVIEWED` | In-app | Thông báo cho Giảng viên về đánh giá mới (số sao và nội dung nhận xét) để kịp thời ghi nhận ý kiến học viên. |
| **`UC-INS-09`** | Đăng bản tin thông báo khóa học | Community & Engagement | `ANNOUNCEMENT_POSTED` | In-app + Email | Tạo thông báo in-app ưu tiên cao và gửi email bản tin của Giảng viên tới toàn bộ học viên đã ghi danh khóa học. |

### 2.3. Luồng Tuần tự Nghiệp vụ Trọng yếu (Sequence Diagrams) {#sequence-diagrams}

#### 2.3.1 Luồng Tiêu thụ Sự kiện Bất đồng bộ, Khử trùng lặp Idempotency & Đa kênh (In-app / Email) {#seq-consumer-dispatch}

Sơ đồ thể hiện chu trình nhận Domain Event từ RabbitMQ, kiểm tra chống xử lý trùng lặp qua bảng `consumed_events`, dựng template động và phân phối thông báo/email:

```mermaid
sequenceDiagram
    autonumber
    actor PUB as Publisher Service (Auth/Course/Enroll/Assess/Comm)
    participant MQ as RabbitMQ Topic Exchange (lms.events)
    participant Q as Queue (notification.events.queue)
    participant LIS as RabbitMQ Listener (EventConsumer)
    participant DB as PostgreSQL (notification_db)
    participant REDIS as Redis Cache
    participant TPL as TemplateEngine (Thymeleaf)
    participant SMTP as External SMTP Server (TLS)
    participant DLX as Dead-Letter Exchange (lms.events.dlx)

    PUB->>MQ: Publish Domain Event (JSON Envelope 7 trường chuẩn)
    MQ->>Q: Route message theo binding key (e.g. enrollment.certificate.issued)
    Q->>LIS: Deliver message payload

    Note over LIS,DB: Bước 1: Kiểm tra tính bất biến & Khử trùng lặp (Idempotency Check)
    LIS->>DB: SELECT 1 FROM consumed_events WHERE consumed_event_id = :eventId
    alt Bản ghi eventId đã tồn tại trong DB (Trùng lặp sự kiện)
      DB-->>LIS: Record Exists
      LIS->>Q: Basic ACK (Bỏ qua xử lý lặp lại, xác nhận thông điệp an toàn)
    else Sự kiện mới chưa từng xử lý
      DB-->>LIS: Record Not Found
        
      Note over LIS,TPL: Bước 2: Nạp Template & Dựng nội dung (ECST Snapshot Rendering)
      LIS->>DB: SELECT * FROM notification_templates WHERE code = :templateCode
      DB-->>LIS: Template Entity (Subject & Body Template)
      LIS->>TPL: Render content(body_template, payload_variables)
      TPL-->>LIS: Rendered In-app Text & Rendered HTML Email

      Note over LIS,DB: Bước 3: Lưu trữ In-app Notification & Ghi nhận Consumed Event
      critical Lưu CSDL trong cùng 1 Transaction (@Transactional)
        LIS->>DB: INSERT INTO notifications (user_id, type, title, message, data, is_read=false)
        LIS->>DB: INSERT INTO consumed_events (consumed_event_id, event_type, producer, correlation_id)
        LIS->>DB: INSERT INTO email_logs (recipient_email, subject, body_html, status='PENDING')
      end
        
      Note over LIS,REDIS: Bước 4: Xóa Cache Số lượng Chưa đọc
      LIS->>REDIS: DEL notification:unread:{userId}
        
      Note over LIS,SMTP: Bước 5: Phát tán Email Giao dịch Bất đồng bộ (Virtual Thread)
      opt Nếu cấu hình template có gửi Email
        LIS-)SMTP: Send MimeMessage (HTML, UTF-8) via JavaMailSender
        alt Gửi Email Thành công
          SMTP-->>LIS: 250 OK (Message Accepted)
          LIS->>DB: UPDATE email_logs SET status = 'SENT', sent_at = CURRENT_TIMESTAMP
        else Gửi Email Thất bại (Lỗi mạng / SMTP Timeout)
          SMTP-->>LIS: SMTPException / SocketTimeout
          LIS->>DB: UPDATE email_logs SET status = 'FAILED', retry_count = retry_count + 1, error_message = :err
        end
      end

      LIS->>Q: Basic ACK (Xác nhận xử lý thành công)
    end

    Note over LIS,DLX: Bước 6: Xử lý Thất bại Cực đoan sau 3 lần Retry
    opt Consumer ném Unhandled Exception (e.g. CSDL PostgreSQL sập)
        LIS-->>Q: Basic NACK (requeue = false sau 3 lần Exponential Backoff)
        Q->>DLX: Chuyển hướng sang Dead-Letter Exchange
        DLX->>DLX: Lưu vào hàng đợi lms.events.dlq chờ đội ngũ vận hành Re-drive
    end
```

#### 2.3.2 Luồng Quản lý Hộp thư In-app Notification Center của Người dùng (UC-COM-06) {#seq-inapp-management}

Sơ đồ thể hiện chu trình tương tác của Người dùng (Student / Instructor / Admin) từ Client qua API Gateway để xem danh sách thông báo và đánh dấu đã đọc:

```mermaid
sequenceDiagram
    autonumber
    actor U as Người dùng (Client Web/Mobile)
    participant GW as API Gateway (:8080)
    participant REDIS as Redis Cache (:6379)
    participant NOTIF as Notification Service (:8086)
    participant DB as PostgreSQL (notification_db)

    Note over U,GW: Giai đoạn 1: Lấy số lượng thông báo chưa đọc (Badge Icon)
    U->>GW: GET /api/v1/notifications/unread-count (Authorization: Bearer JWT)
    GW->>GW: Verify JWT Stateless, Extract userId, Inject Header X-User-Id
    GW->>NOTIF: Forward GET /api/v1/notifications/unread-count (X-User-Id)
    NOTIF->>REDIS: GET notification:unread:{userId}
    alt Cache Hit (< 1ms)
        REDIS-->>NOTIF: unreadCount = 5
    else Cache Miss
        NOTIF->>DB: SELECT COUNT(*) FROM notifications WHERE user_id = :userId AND is_read = false AND is_deleted = false
        DB-->>NOTIF: unreadCount = 5
        NOTIF->>REDIS: SETEX notification:unread:{userId} 3600 5
    end
    NOTIF-->>GW: 200 OK {"unreadCount": 5}
    GW-->>U: 200 OK {"unreadCount": 5}

    Note over U,GW: Giai đoạn 2: Xem danh sách thông báo cá nhân
    U->>GW: GET /api/v1/notifications?page=0&size=20&sort=createdAt,desc
    GW->>NOTIF: Forward request + X-User-Id
    NOTIF->>DB: SELECT * FROM notifications WHERE user_id = :userId AND is_deleted = false ORDER BY created_at DESC LIMIT 20
    DB-->>NOTIF: List<Notification> (20 items) + TotalCount
    NOTIF-->>GW: 200 OK (Danh sách phân trang kèm metadata)
    GW-->>U: 200 OK (Hiển thị Notification Center Dropdown/List)

    Note over U,GW: Giai đoạn 3: Đánh dấu một thông báo là đã đọc
    U->>GW: PATCH /api/v1/notifications/{id}/read
    GW->>NOTIF: Forward request + X-User-Id
    NOTIF->>DB: SELECT * FROM notifications WHERE notification_id = :id AND is_deleted = false
    alt Không tìm thấy hoặc không thuộc quyền sở hữu (user_id != X-User-Id)
        DB-->>NOTIF: null / Access Denied
        NOTIF-->>GW: 404 Not Found / 403 Forbidden (RFC 7807)
        GW-->>U: 404 / 403 Problem Details
    else Tìm thấy và hợp lệ
        NOTIF->>DB: UPDATE notifications SET is_read = true, read_at = CURRENT_TIMESTAMP WHERE notification_id = :id
        NOTIF->>REDIS: DEL notification:unread:{userId} (Xóa cache để fetch lại số đếm mới)
        NOTIF-->>GW: 200 OK (Cập nhật thành công)
        GW-->>U: 200 OK (Badge giảm xuống 4, icon đổi trạng thái đã đọc)
    end
```

---

### 2.4. Data Flow & Table Interaction {#data-flow}

Phần này làm rõ thứ tự xử lý sau khi một service bên ngoài publish event. RabbitMQ chỉ vận chuyển message; `Notification Service` mới quyết định đọc/ghi bảng nào, tạo output nào và thời điểm ACK message.

#### 2.4.0. Notification Data Flow tổng quát

```mermaid
flowchart TD
  npPublisher["Publisher Service"] -->|"event"| npRabbit["RabbitMQ"]
  npRabbit -->|"deliver"| npConsumer["Notification Consumer"]
  npConsumer -->|"check consumed_event_id"| npConsumed[("CONSUMED_EVENTS")]
  npConsumed -->|"new event"| npTemplate[("NOTIFICATION_TEMPLATES")]
  npTemplate -->|"template data"| npRender["Render content"]
  npRender --> npTx["Atomic transaction"]
  npTx -->|"in-app"| npNotifications[("NOTIFICATIONS")]
  npTx -->|"email"| npEmail[("EMAIL_LOGS")]
  npNotifications -->|"invalidate count"| npRedis["Redis"]
  npEmail -->|"send"| npSmtp["SMTP"]
  npSmtp -->|"status"| npEmail
  npTx -->|"commit then ACK"| npAck["RabbitMQ ACK"]
```

Sơ đồ thể hiện thứ tự tổng quát: kiểm tra `CONSUMED_EVENTS` trước, lấy template, render nội dung, ghi `NOTIFICATIONS` và `EMAIL_LOGS` trong cùng transaction, sau đó mới cập nhật Redis, gửi SMTP và ACK message.

<details>
<summary>Chi tiết phân rã bảng Notification</summary>

#### 2.4.1. Luồng đầy đủ: Publisher Service → RabbitMQ → Notification Service

```mermaid
flowchart LR
    nfPublisher["Publisher Service"] -->|"PUBLISH event envelope"| nfExchange["RabbitMQ Exchange lms.events"]
    nfExchange -->|"route by binding key"| nfQueue["notification.events.queue"]
    nfQueue -->|"deliver message"| nfConsumer["EventConsumer"]
    nfConsumer -->|"SELECT consumed_event_id"| nfConsumedRead[("consumed_events")]
    nfConsumedRead -->|"new event"| nfTemplate[("notification_templates SELECT")]
    nfTemplate -->|"template and payload"| nfRender["Template render"]
    nfRender -->|"BEGIN transaction"| nfNotification[("notifications INSERT")]
    nfNotification -->|"same transaction"| nfEmail[("email_logs INSERT PENDING")]
    nfEmail -->|"same transaction"| nfConsumedWrite[("consumed_events INSERT")]
    nfConsumedWrite -->|"COMMIT"| nfRedis[("Redis DEL unread key")]
    nfRedis -->|"email channel"| nfSmtp["SMTP send"]
    nfSmtp -->|"result"| nfEmailUpdate[("email_logs UPDATE SENT or FAILED")]
    nfEmailUpdate -->|"processing complete"| nfAck["RabbitMQ ACK"]
```

| Thứ tự | Thành phần/bảng | Operation | Khóa/liên kết | Output hoặc điều kiện chuyển bước |
| :---: | :--- | :--- | :--- | :--- |
| 1 | Publisher Service | `PUBLISH` | `eventId`, `eventType`, `correlationId` | Message được đưa vào `lms.events`. |
| 2 | RabbitMQ | `ROUTE/DELIVER` | Binding key, ví dụ `auth.#` | Message đến `notification.events.queue`. |
| 3 | `consumed_events` | `SELECT` | `consumed_event_id = envelope.eventId` | Có bản ghi: bỏ qua side effect và ACK. |
| 4 | `notification_templates` | `SELECT` | `code = templateCode` | Lấy subject/body/channel để render. |
| 5 | Template Engine | `RENDER` | Variables từ `payload` | Sinh title, message và body HTML. |
| 6 | `notifications` | `INSERT` | `user_id` lấy từ payload | Tạo thông báo in-app ở trạng thái chưa đọc. |
| 7 | `email_logs` | `INSERT` | `event_id`, `template_code`, recipient | Tạo hàng đợi email `PENDING` nếu event có kênh Email. |
| 8 | `consumed_events` | `INSERT` | `consumed_event_id` là PK | Đánh dấu event đã xử lý trong cùng transaction. |
| 9 | Redis | `DEL` | `notification:unread:{userId}` | Buộc lần đọc tiếp theo tính lại unread count. |
| 10 | SMTP | `SEND` | Dữ liệu snapshot từ `email_logs` | Thành công hoặc lỗi tạm thời. |
| 11 | `email_logs` | `UPDATE` | `email_logs.email_log_id` | Chuyển `PENDING` → `SENT` hoặc `FAILED`. |
| 12 | RabbitMQ | `ACK` | Message delivery tag | Xóa message khỏi queue sau xử lý thành công. |

#### 2.4.2. Nhánh Event bị trùng

```mermaid
flowchart TD
    ndRedelivery["RabbitMQ redelivery"] -->|"SELECT consumed_event_id"| ndConsumed[("consumed_events")]
    ndConsumed -->|"record exists"| ndSkip["Skip side effects"]
    ndSkip -->|"no template read"| ndAck["basicAck"]
    ndAck -->|"idempotent result"| ndOutput["No duplicate notification or email"]
```

`consumed_events.consumed_event_id` là khóa idempotency. Đây là bảng được đọc đầu tiên trước mọi side effect.

#### 2.4.3. Nhánh Event mới có In-app và Email

```mermaid
flowchart TD
    neEvent["New event"] -->|"SELECT by template code"| neTemplate[("notification_templates")]
    neTemplate -->|"rendered content"| neNotification[("notifications INSERT")]
    neNotification -->|"email channel"| neEmail[("email_logs INSERT PENDING")]
    neEmail -->|"consumed event id"| neConsumed[("consumed_events INSERT")]
    neConsumed -->|"atomic COMMIT"| neCache[("Redis DEL unread key")]
    neCache -->|"send email"| neSmtp["SMTP"]
    neSmtp -->|"delivery result"| neUpdate[("email_logs UPDATE SENT or FAILED")]
    neUpdate -->|"message handled"| neAck["RabbitMQ ACK"]
```

Các bản ghi `notifications`, `email_logs` và `consumed_events` phải commit nguyên tử. Nếu transaction rollback, consumer không ACK để RabbitMQ retry hoặc chuyển DLQ sau giới hạn retry.

#### 2.4.4. Luồng người dùng đọc Notification Center

| API | Thứ tự xử lý | Bảng/Storage | Output |
| :--- | :--- | :--- | :--- |
| `GET /unread-count` | Redis `GET` → cache miss thì DB `COUNT` → Redis `SETEX` | Redis, `notifications` | `unreadCount`. |
| `GET /notifications` | Kiểm tra `X-User-Id` → validate trường sort (allowlist) → query theo `user_id` và `is_deleted=false` | `notifications` | Danh sách phân trang Lazy Loading (`PageResponse` kèm `last: true/false`). |
| `PATCH /{id}/read` | SELECT theo `notification_id` → kiểm tra ownership → UPDATE trạng thái → DEL cache | `notifications`, Redis | Notification đã đọc. |
| `PATCH /read-all` | UPDATE theo `user_id` và thời điểm request → DEL/SET cache | `notifications`, Redis | `updatedCount`. |
| `DELETE /{id}` (Deprecated) | Loại bỏ API xóa người dùng theo chính sách Immutable Storage; trả về HTTP 405 Method Not Allowed | — | RFC 7807 Problem Details (405). |

#### 2.4.5. Quy tắc liên kết dữ liệu

| Cột | Liên kết | Loại |
| :--- | :--- | :--- |
| `notifications.user_id` | `auth_db.users.user_id` | Logical reference liên service, không FK vật lý. |
| `email_logs.recipient_user_id` | `auth_db.users.user_id` | Logical reference, có thể null. |
| `email_logs.template_code` | `notification_templates.code` | Logical lookup để giữ snapshot email đã render. |
| `email_logs.event_id` | `consumed_events.consumed_event_id` | Logical correlation, có thể null với email thủ công. |
| `consumed_events.consumed_event_id` | RabbitMQ envelope `eventId` | Idempotency key, là PK nội bộ. |

</details>

---

## 3. Thiết kế Cơ sở Dữ liệu Cấp Dịch vụ (Database Design) {#section-3-database}

Cơ sở dữ liệu độc lập của dịch vụ là **`notification_db`** (PostgreSQL 16), tuân thủ triệt để nguyên tắc *Database-per-service*. Tuyệt đối không tạo Foreign Key vật lý sang các CSDL khác (`auth_db`, `course_db`, `enrollment_db`).

### 3.1. Sơ đồ Thực thể Quan hệ (Mermaid ERD) {#database-erd}

```mermaid
erDiagram
    NOTIFICATION_TEMPLATES ||--o{ EMAIL_LOGS : "instantiates"
    CONSUMED_EVENTS ||--o| EMAIL_LOGS : "triggers"
    CONSUMED_EVENTS ||--o{ NOTIFICATIONS : "generates"

    NOTIFICATIONS {
        uuid notification_id PK
        uuid user_id "Indexed, logic reference to auth_db.users.user_id"
        varchar type "SYSTEM, COURSE, ENROLLMENT, ASSESSMENT, COMMUNITY (CHECK)"
        varchar title "Tiêu đề thông báo ngắn gọn"
        text message "Nội dung thông báo hiển thị"
        jsonb data "Siêu dữ liệu deep-link (courseId, lessonId, url)"
        boolean is_read "Trạng thái đọc (CHECK, Indexed)"
        timestamptz read_at "Thời điểm đánh dấu đã đọc"
        boolean is_deleted "Cờ xóa mềm (Indexed Partial)"
        timestamptz deleted_at "Thời điểm xóa"
        timestamptz created_at "Indexed"
        timestamptz updated_at
    }

    EMAIL_LOGS {
        uuid email_log_id PK
        varchar recipient_email "Indexed, địa chỉ email nhận"
        uuid recipient_user_id "Indexed, logic reference to auth_db.users.user_id"
        varchar template_code "Indexed, mã template áp dụng"
        varchar subject "Tiêu đề email đã render"
        text body_html "Toàn văn HTML email gửi đi"
        varchar status "PENDING, SENT, FAILED (CHECK, Indexed)"
        integer retry_count "Số lần thử lại (CHECK >= 0)"
        integer version "Optimistic locking (@Version per Flyway V4)"
        text error_message "Chi tiết lỗi SMTP nếu thất bại"
        uuid event_id "Indexed, khóa ngoại logic tới consumed_events.consumed_event_id"
        timestamptz sent_at "Thời điểm gửi thành công"
        timestamptz created_at "Thời điểm xếp hàng gửi"
    }

    NOTIFICATION_TEMPLATES {
        uuid notification_template_id PK
        varchar code UK "Mã định danh template nghiệp vụ"
        varchar name "Tên mô tả template"
        varchar channel "IN_APP, EMAIL (CHECK)"
        varchar subject_template "Mẫu tiêu đề (hỗ trợ Thymeleaf variable)"
        text body_template "Mẫu nội dung (Thymeleaf syntax)"
        text description "Mô tả mục đích sử dụng"
        boolean is_active "Trạng thái kích hoạt"
        timestamptz created_at
        timestamptz updated_at
    }

    CONSUMED_EVENTS {
        uuid consumed_event_id PK "UUID Idempotency Key từ RabbitMQ Envelope"
        varchar event_type "Tên Domain Event (ADR-001)"
        varchar producer "Microservice phát hành nguồn"
        varchar correlation_id "Mã truy vết phân tán W3C"
        timestamptz consumed_at "Thời điểm xử lý và lưu trữ thành công"
    }
```

### 3.2. Đặc tả Chi tiết Các Bảng Dữ liệu (Schema Tables) {#database-tables}

#### 3.2.1. Bảng `notifications`
* **Mô tả:** Lưu trữ toàn bộ thông báo hiển thị trong ứng dụng (In-app Notification Center) của người dùng cá nhân. Bảng này hỗ trợ phân trang danh sách, đánh dấu trạng thái đọc và xóa mềm.

| Tên Cột | Kiểu Dữ liệu PostgreSQL | Nullable | Khóa | Giá trị Mặc định | Ý nghĩa & Ràng buộc nghiệp vụ |
| :--- | :--- | :---: | :---: | :--- | :--- |
| `notification_id` | `UUID` | No | PK | `gen_random_uuid()` | Khóa chính định danh duy nhất của thông báo |
| `user_id` | `UUID` | No | — | — | Mã định danh người dùng nhận thông báo (Logic FK sang `auth_db.users.user_id`) |
| `type` | `VARCHAR(50)` | No | — | — | Nhóm danh mục thông báo: `SYSTEM`, `COURSE`, `ENROLLMENT`, `ASSESSMENT`, `COMMUNITY` |
| `title` | `VARCHAR(255)` | No | — | — | Tiêu đề thông báo hiển thị trên danh sách In-app |
| `message` | `TEXT` | No | — | — | Nội dung chi tiết thông báo (hỗ trợ văn bản thuần hoặc Markdown ngắn) |
| `data` | `JSONB` | Yes | — | `'{}'::jsonb` | Siêu dữ liệu liên kết điều hướng (e.g. `{"courseId": "...", "url": "/courses/123/learn"}`) |
| `is_read` | `BOOLEAN` | No | — | `false` | Trạng thái đọc: `false` (Chưa đọc), `true` (Đã đọc) |
| `read_at` | `TIMESTAMPTZ` | Yes | — | `NULL` | Mốc thời gian người dùng thực hiện đánh dấu đã đọc |
| `is_deleted` | `BOOLEAN` | No | — | `false` | Cờ xóa mềm theo `UC-COM-06`: `true` nếu người dùng đã bấm xóa khỏi hộp thư |
| `deleted_at` | `TIMESTAMPTZ` | Yes | — | `NULL` | Mốc thời gian bản ghi bị xóa mềm |
| `created_at` | `TIMESTAMPTZ` | No | — | `CURRENT_TIMESTAMP` | Thời điểm thông báo được sinh ra |
| `updated_at` | `TIMESTAMPTZ` | No | — | `CURRENT_TIMESTAMP` | Thời điểm cập nhật trạng thái gần nhất |

#### 3.2.2. Bảng `email_logs`
* **Mô tả:** Lưu vết toàn bộ lịch sử gửi thư điện tử giao dịch tự động của hệ thống, phục vụ điều tra lỗi (Troubleshooting), phân tích tỷ lệ thành công và kiểm toán vận hành.

| Tên Cột | Kiểu Dữ liệu PostgreSQL | Nullable | Khóa | Giá trị Mặc định | Ý nghĩa & Ràng buộc nghiệp vụ |
| :--- | :--- | :---: | :---: | :--- | :--- |
| `email_log_id` | `UUID` | No | PK | `gen_random_uuid()` | Khóa chính định danh duy nhất của lượt gửi email |
| `recipient_email` | `VARCHAR(255)` | No | — | — | Địa chỉ email người nhận (bắt buộc đúng định dạng RFC 5322) |
| `recipient_user_id` | `UUID` | Yes | — | `NULL` | Mã định danh người dùng nhận (Logic FK sang `auth_db.users.user_id`) |
| `template_code` | `VARCHAR(100)` | No | — | — | Mã mẫu email được áp dụng (tham chiếu logic sang `notification_templates.code`) |
| `subject` | `VARCHAR(255)` | No | — | — | Tiêu đề email hoàn chỉnh sau khi dựng qua template |
| `body_html` | `TEXT` | No | — | — | Toàn văn nội dung HTML của email gửi qua giao thức SMTP |
| `status` | `VARCHAR(20)` | No | — | `'PENDING'` | Trạng thái phát hành: `PENDING` (Chờ gửi), `SENT` (Đã gửi), `FAILED` (Thất bại) |
| `retry_count` | `INTEGER` | No | — | `0` | Số lần thử gửi lại khi gặp sự cố mạng (Ràng buộc `CHECK (retry_count >= 0)`) |
| `version` | `INTEGER` | No | — | `0` | Khóa phiên bản phục vụ Optimistic Locking (`@Version` bổ sung tại Flyway V4) ngăn chặn ghi đè trạng thái retry đồng thời giữa các worker |
| `error_message` | `TEXT` | Yes | — | `NULL` | Thông tin chi tiết thông điệp lỗi hoặc stacktrace nếu gửi thất bại |
| `event_id` | `UUID` | Yes | — | `NULL` | Khóa định danh sự kiện Domain Event kích hoạt lượt gửi email này (Logic FK sang `consumed_events.consumed_event_id`) |
| `sent_at` | `TIMESTAMPTZ` | Yes | — | `NULL` | Thời điểm máy chủ SMTP xác nhận gửi email thành công |
| `created_at` | `TIMESTAMPTZ` | No | — | `CURRENT_TIMESTAMP` | Thời điểm tạo bản ghi hàng đợi gửi mail |

#### 3.2.3. Bảng `notification_templates`
* **Mô tả:** Lưu trữ danh mục mẫu thông báo và email cấu hình sẵn. Các mẫu này chứa các biểu thức thay thế biến động dạng Thymeleaf (`[[${variable}]]`).

| Tên Cột | Kiểu Dữ liệu PostgreSQL | Nullable | Khóa | Giá trị Mặc định | Ý nghĩa & Ràng buộc nghiệp vụ |
| :--- | :--- | :---: | :---: | :--- | :--- |
| `notification_template_id` | `UUID` | No | PK | `gen_random_uuid()` | Khóa chính định danh duy nhất của template |
| `code` | `VARCHAR(100)` | No | UK | — | Mã định danh nghiệp vụ chuẩn duy nhất (e.g. `USER_REGISTERED_EMAIL`) |
| `name` | `VARCHAR(255)` | No | — | — | Tên diễn giải thân thiện của template |
| `channel` | `VARCHAR(20)` | No | — | — | Kênh truyền tải áp dụng: `IN_APP` hoặc `EMAIL` |
| `subject_template` | `VARCHAR(255)` | Yes | — | `NULL` | Biểu thức tiêu đề (bắt buộc đối với kênh `EMAIL`) |
| `body_template` | `TEXT` | No | — | — | Toàn văn mã HTML / văn bản chứa cú pháp biến động Thymeleaf |
| `description` | `TEXT` | Yes | — | `NULL` | Ghi chú ngữ cảnh sử dụng và danh sách các biến đầu vào yêu cầu |
| `is_active` | `BOOLEAN` | No | — | `true` | Cờ trạng thái: `true` (Cho phép sử dụng), `false` (Tạm ngưng) |
| `created_at` | `TIMESTAMPTZ` | No | — | `CURRENT_TIMESTAMP` | Thời điểm khởi tạo template |
| `updated_at` | `TIMESTAMPTZ` | No | — | `CURRENT_TIMESTAMP` | Thời điểm cập nhật nội dung template gần nhất |

#### 3.2.4. Bảng `consumed_events` (Hạ tầng Idempotency Bắt buộc theo ADR-001)
* **Mô tả:** Lưu trữ danh mục các sự kiện Domain Events đã tiêu thụ thành công. Bảng này đóng vai trò chốt chặn Idempotent Consumer, ngăn ngừa xử lý trùng lặp.

| Tên Cột | Kiểu Dữ liệu PostgreSQL | Nullable | Khóa | Giá trị Mặc định | Ý nghĩa & Ràng buộc nghiệp vụ |
| :--- | :--- | :---: | :---: | :--- | :--- |
| `consumed_event_id` | `UUID` | No | PK | — | Khóa định danh bất biến của Domain Event trích xuất từ RabbitMQ Message Envelope |
| `event_type` | `VARCHAR(100)` | No | — | — | Tên loại sự kiện (e.g. `CERTIFICATE_ISSUED`, `COURSE_APPROVED`) |
| `producer` | `VARCHAR(50)` | No | — | — | Tên Microservice nguồn phát hành (e.g. `enrollment-service`, `auth-service`) |
| `correlation_id` | `VARCHAR(100)` | Yes | — | `NULL` | Mã truy vết phân tán phục vụ Distributed Tracing |
| `consumed_at` | `TIMESTAMPTZ` | No | — | `CURRENT_TIMESTAMP` | Mốc thời gian hệ thống hoàn tất xử lý sự kiện |

### 3.3. Chiến lược Chỉ mục Tối ưu (Indexing Strategy) {#database-indexes}

Để đảm bảo hiệu năng cao cho các câu truy vấn In-app Notification (yêu cầu phản hồi < 20ms) và kiểm tra trùng lặp sự kiện tức thì:

* **Bảng `notifications`:**
  * `idx_notifications_user_unread`: Composite Index trên `(user_id, is_read)` với điều kiện lọc `WHERE is_deleted = false` $\rightarrow$ Tối ưu hóa truy vấn danh sách thông báo chưa đọc và đếm số lượng Badge Icon.
  * `idx_notifications_user_created`: Composite Index trên `(user_id, created_at DESC)` với điều kiện `WHERE is_deleted = false` $\rightarrow$ Tối ưu hóa truy vấn phân trang Lazy loading / Infinite scroll danh sách thông báo chính.
  * `idx_notifications_created_at`: B-Tree Index trên `created_at` $\rightarrow$ Phục vụ kiểm toán dữ liệu và sắp xếp theo mốc thời gian.
  * *Lưu ý về cấu trúc:* Cột `is_deleted` và `deleted_at` được bảo tồn nguyên vẹn kết hợp Hibernate `@SQLRestriction("is_deleted = false")` nhằm đảm bảo an toàn tương thích ngược schema và cách ly dữ liệu.
* **Bảng `email_logs`:**
  * `idx_email_logs_status_retry`: Composite Index trên `(status, retry_count)` $\rightarrow$ Phục vụ tác vụ nền quét và thử gửi lại các email thất bại (`status = 'FAILED' AND retry_count < 3`).
  * `idx_email_logs_failed_created`: Partial Index trên `created_at` với điều kiện `WHERE status = 'FAILED'` (bổ sung trong Flyway `V4__add_email_log_version_and_purge_indexes.sql`) $\rightarrow$ Tối ưu hóa việc quét batch 50 email lỗi theo thứ tự cũ nhất trước (`ORDER BY created_at ASC`) cho `EmailRetryWorker`.
  * `idx_email_logs_recipient_created`: Composite Index trên `(recipient_email, created_at DESC)` $\rightarrow$ Phục vụ tra cứu lịch sử nhận thư của học viên.
  * `idx_email_logs_event_id`: B-Tree Index trên `event_id` $\rightarrow$ Đối chiếu nhanh giữa sự kiện kích hoạt và kết quả gửi mail tương ứng.
* **Bảng `consumed_events`:**
  * Khóa chính `consumed_event_id` (Primary Key B-Tree Index) $\rightarrow$ Đảm bảo truy vấn `SELECT 1 FROM consumed_events WHERE consumed_event_id = :id` đạt độ phức tạp $O(1)$.

---

## 4. Quy tắc Nghiệp vụ & Bất biến Miền (Business Invariants) {#section-4-invariants}

### 4.1. Danh mục Quy tắc Nghiệp vụ Trọng yếu {#business-rules}

* **`BR-NOTIF-01` [Tính Bất biến & Độc quyền Sở hữu Dữ liệu Thông báo]:**
  * Mỗi bản ghi thông báo thuộc quyền sở hữu duy nhất của tài khoản có `user_id` tương ứng.
  * Người dùng chỉ được phép đọc, đánh dấu đã đọc (`read`) hoặc đánh dấu đã đọc toàn bộ (`read-all`) các thông báo thuộc về chính mình. Mọi hành vi truy cập hoặc thao tác thông báo của người khác thông qua sửa đổi tham số URI đều bị từ chối với mã lỗi `403 Forbidden` (`ACCESS_DENIED_NOTIFICATION`).
  * Nội dung thông báo (`title`, `message`, `data`, `type`) là bất biến sau khi tạo lập. Chỉ có các trường trạng thái đọc (`is_read`, `read_at`) được phép cập nhật.
* **`BR-NOTIF-02` [Đảm bảo Tính Idempotency Tuyệt đối của Consumer]:**
  * Consumer bắt buộc phải kiểm tra sự tồn tại của `eventId` trong bảng `consumed_events` trước khi kích hoạt bất kỳ xử lý nào.
  * Việc ghi nhận bản ghi `notifications`, bản ghi `consumed_events` và khởi tạo `email_logs` phải được thực thi trong **cùng một CSDL Transaction nguyên tử (`@Transactional`)**.
  * Nếu thông điệp bị giao nhận lại (Re-delivery) từ RabbitMQ do mất kết nối mạng, Consumer phát hiện `eventId` đã tồn tại sẽ thực hiện ACK ngay lập tức và hủy bỏ xử lý mà không làm tăng số lượng thông báo hay gửi trùng email.
* **`BR-NOTIF-03` [Tự chủ Dữ liệu Hiển thị — Strict Event-Carried State Transfer]:**
  * Toàn bộ dữ liệu hiển thị (tên người học, tiêu đề khóa học, tên bài giảng, điểm thi, lý do từ chối, đường link tải chứng chỉ) phải được lấy trực tiếp từ thuộc tính `payload` của Domain Event theo [ADR-001](../adr/ADR-001.md).
  * Nghiêm cấm hoàn toàn hành vi gọi REST API đồng bộ ngược lại Publisher để bổ sung thông tin hiển thị (Triệt tiêu nguy cơ REST Query Storm và vòng lặp phụ thuộc).
* **`BR-NOTIF-04` [Cô lập Lỗi Giữa Kênh In-App và Kênh Email]:**
  * Sự cố gián đoạn kết nối tới máy chủ SMTP ngoại vi (Timeout, xác thực thất bại, hết hạn ngạch ngày) tuyệt đối không được phép làm hủy bỏ (Rollback) bản ghi thông báo In-app tương ứng trong CSDL.
  * Kênh In-app là ưu tiên hàng đầu phục vụ trải nghiệm người dùng tức thì. Kênh Email là xử lý bất đồng bộ thứ cấp; nếu gửi email thất bại, hệ thống ghi nhận `status = 'FAILED'` vào `email_logs` để cơ chế Background Worker xử lý gửi lại độc lập mà không ảnh hưởng đến thông báo trong ứng dụng.
* **`BR-NOTIF-05` [Chính sách Thử lại & Chuyển hướng Dead-Letter (DLQ Policy)]:**
  * Với các lỗi không thể phục hồi tại Consumer (ví dụ: Payload JSON lỗi định dạng nghiêm trọng, CSDL PostgreSQL gián đoạn), Spring RabbitMQ Listener cấu hình thử lại tối đa 3 lần với Exponential Backoff ($1\text{s} \rightarrow 2\text{s} \rightarrow 4\text{s}$).
  * Sau 3 lần thử thất bại, thông điệp được chuyển hướng sang Dead-Letter Exchange (`lms.events.dlx`) và lưu vào hàng đợi `lms.events.dlq` để phục vụ giám sát và Re-drive thủ công sau khi sửa lỗi.
* **`BR-NOTIF-06` [Chính sách Lưu trữ Bất biến & Không xóa Người dùng (Immutable Storage Policy)]:**
  * Do đặc thù thông báo trong hệ sinh thái LMS, một người dùng (Học viên/Giảng viên) chỉ tích lũy trung bình ~300 thông báo trong suốt nhiều năm học tập. Với dung lượng lưu trữ trung bình khoảng 500 bytes mỗi thông báo, tổng footprint chỉ xấp xỉ ~150 KB mỗi người dùng — hoàn toàn không gây áp lực lưu trữ lên PostgreSQL.
  * Dịch vụ áp dụng nguyên tắc lưu trữ bất biến (Immutable Audit Trail): **loại bỏ hoàn toàn API `DELETE` cho người dùng cuối và không duy trì background worker tự động purge dữ liệu**. Toàn bộ lịch sử thông báo được lưu trữ vĩnh viễn để bảo toàn dấu vết kiểm toán học tập.
  * Mọi yêu cầu gọi phương thức HTTP `DELETE` vào `/api/v1/notifications/{id}` đều bị từ chối với mã lỗi chuẩn `405 Method Not Allowed` (`INVALID_REQUEST`).
  * Trải nghiệm người dùng được tối ưu hóa toàn diện bằng cơ chế phân trang tải lười / cuộn vô tận (Lazy Loading / Infinite Scroll) trên endpoint `GET /api/v1/notifications`.
  * Cột `is_deleted` và `deleted_at` được giữ lại trong schema CSDL kết hợp Hibernate `@SQLRestriction("is_deleted = false")` để tương thích ngược với cấu trúc bảng đã sinh và phục vụ các tác vụ quản trị CSDL can thiệp thủ công (nếu phát sinh yêu cầu pháp lý đặc biệt như quyền được quên - Right to be Forgotten).

### 4.2. Xử lý Tình huống Biên (Edge Cases) {#edge-cases}

* **Tình huống 1: RabbitMQ Re-delivery Thông điệp nhiều lần:**
  * *Hiện tượng:* Consumer xử lý xong nhưng kết nối mạng bị rớt trước khi kịp gửi ACK về Broker $\rightarrow$ Broker phân phối lại thông điệp đó cho instance khác.
  * *Xử lý:* Instance thứ hai tiếp nhận thông điệp, đọc `eventId`, truy vấn `consumed_events`. Do instance thứ nhất đã commit thành công vào DB, instance thứ hai lập tức trả về `basicAck` và bỏ qua việc tạo thông báo lặp lại.
* **Tình huống 2: Người dùng nhấn "Đọc tất cả" đồng thời với thời điểm có thông báo mới ghi vào:**
  * *Hiện tượng:* Race condition giữa request API `PATCH /read-all` và event listener đang INSERT thông báo mới.
  * *Xử lý:* Lệnh SQL `UPDATE notifications SET is_read = true, read_at = CURRENT_TIMESTAMP WHERE user_id = :userId AND is_read = false AND created_at <= :requestTime` chỉ đánh dấu những thông báo sinh ra trước thời điểm người dùng bấm nút. Sau khi update, xóa cache Redis `notification:unread:{userId}` để lệnh lấy số đếm tiếp theo sẽ tính toán chính xác các thông báo mới đến.
* **Tình huống 3: Máy chủ SMTP từ chối gửi do vượt ngưỡng giới hạn tần suất (Rate Limit / Quota Exceeded):**
  * *Hiện tượng:* Gmail / Mailgun trả về mã phản hồi `451 / 421 Too Many Connections` hoặc tạm ngưng phiên gửi.
  * *Xử lý:* Bắt `MailSendException`, ghi nhận trạng thái bản ghi `email_logs.status = 'FAILED'`, tăng `retry_count`, lưu chi tiết lỗi vào `error_message`. Tác vụ nền Scheduled Task `EmailRetryWorker` chạy mỗi 5 phút quét một mẻ tối đa 50 email `FAILED` có `retry_count < 3` theo thứ tự `created_at ASC` (nhờ partial index `idx_email_logs_failed_created`). Việc nhận và gửi lại được bảo vệ bởi khóa phiên bản `@Version` (Optimistic Locking) trên `EmailLog`, ngăn ngừa hoàn toàn tình trạng hai instance worker cùng retry một email song song.
* **Tình huống 4: Template không tồn tại hoặc lỗi cú pháp biên dịch Thymeleaf:**
  * *Hiện tượng:* Publisher phát sự kiện mới nhưng template tương ứng chưa được định nghĩa trong `notification_templates`.
  * *Xử lý:* Ghi log cảnh báo mức `ERROR` có kèm `correlationId`. Sử dụng template dự phòng mặc định (`DEFAULT_FALLBACK_INAPP`) để hiển thị thông báo thô cho người dùng thay vì làm crash Consumer. Ghi nhận lỗi vào bảng kiểm toán.

---

## 5. Hợp đồng RESTful API Chính (API Contracts) {#section-5-api}

Toàn bộ các endpoint công khai đều yêu cầu tiền tố `/api/v1/notifications` theo chuẩn [ADR-005](../adr/ADR-005.md) và trả về định dạng lỗi RFC 7807 `application/problem+json` theo [ADR-009](../adr/ADR-009.md).

### 5.1. Danh mục Public REST APIs (`/api/v1/**`) {#api-public-list}

| Method | Đường dẫn URI | Phân quyền (RBAC) | Tóm tắt Chức năng Nghiệp vụ |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/notifications` | Student, Instructor, Admin | Lấy danh sách thông báo in-app cá nhân phân trang Lazy loading / Infinite scroll, có lọc theo `isRead`, `type`, sort allowlist. |
| `GET` | `/api/v1/notifications/unread-count` | Student, Instructor, Admin | Lấy số lượng thông báo chưa đọc của tài khoản hiện tại (phục vụ Badge icon, có đệm Redis). |
| `PATCH` | `/api/v1/notifications/{id}/read` | Student, Instructor, Admin | Đánh dấu một thông báo cụ thể là đã đọc (`is_read = true`). |
| `PATCH` | `/api/v1/notifications/read-all` | Student, Instructor, Admin | Đánh dấu toàn bộ thông báo chưa đọc của tài khoản hiện tại thành đã đọc. |

> [!NOTE]
> **Loại bỏ endpoint DELETE:** Endpoint `DELETE /api/v1/notifications/{id}` đã bị loại bỏ hoàn toàn theo chính sách lưu trữ bất biến (`BR-NOTIF-06`). Yêu cầu HTTP DELETE gửi tới URI này sẽ nhận về HTTP 405 Method Not Allowed (`INVALID_REQUEST`).

### 5.2. Danh mục Internal APIs (`/internal/**`) {#api-internal-list}

Các endpoint nội bộ chỉ phục vụ API Gateway và các dịch vụ nội bộ qua mạng Docker `lms-app-net`, bị Gateway chặn triệt để từ Internet:

| Method | Đường dẫn URI | Caller Service | Mục đích Gọi | Cấu hình Fallback / Timeout |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/internal/notifications/email/otp` | Auth Service / Internal | Tiếp nhận mã OTP từ Auth Service và phát tán qua SMTP bất đồng bộ. | Timeout: 3s; Async Virtual Thread. |
| `GET` | `/internal/notifications/metrics` | Gateway / Admin BFF | Cung cấp số liệu tổng lượng thông báo và tỷ lệ email gửi thành công cho Dashboard Admin (`UC-ADM-07`). | Timeout: 2s; Fallback: Trả về số liệu cache gần nhất. |

### 5.3. Đặc tả Chi tiết Từng Endpoint Cốt lõi {#api-endpoint-details}

#### 5.3.1. `GET /api/v1/notifications` — Lấy danh sách thông báo cá nhân (Lazy loading / Infinite scroll)
* **Mô tả:** Trả về danh sách các thông báo trong ứng dụng thuộc sở hữu của người dùng hiện tại, tối ưu hóa cho cơ chế tải lười / cuộn vô tận (Lazy loading / Infinite scroll) trên Web SPA và Mobile App.
* **Headers yêu cầu:**
  * `Authorization: Bearer <JWT_ACCESS_TOKEN>`
  * `X-User-Id: <UUID>` (do API Gateway xác thực và forward)
  * `X-User-Roles: ROLE_STUDENT` (hoặc `ROLE_INSTRUCTOR`, `ROLE_ADMIN`)
* **Tham số Truy vấn (Query Parameters):**
  * `page`: Số thứ tự trang (Zero-based, mặc định: `0`).
  * `size`: Số bản ghi mỗi trang (mặc định: `20`, tối đa: `100`).
  * `isRead`: (Tùy chọn) Lọc theo trạng thái đọc: `true` (Đã đọc), `false` (Chưa đọc). Bỏ trống nếu muốn lấy toàn bộ.
  * `type`: (Tùy chọn) Lọc theo phân loại: `SYSTEM`, `COURSE`, `ENROLLMENT`, `ASSESSMENT`, `COMMUNITY`.
  * `sort`: Tiêu chí sắp xếp. **Chỉ chấp nhận các trường trong Allowlist: `createdAt`, `updatedAt`, `isRead`, `readAt`, `type`** (mặc định: `createdAt,desc`). Trường không hợp lệ sẽ trả về lỗi `INVALID_SORT_FIELD` (HTTP 400).
* **Ví dụ Request:**
  `GET /api/v1/notifications?page=0&size=10&isRead=false&sort=createdAt,desc`
* **Response Thành công (HTTP 200 OK):**
```json
{
  "success": true,
  "data": [
    {
      "id": "7c9e6679-7425-40de-944b-e07fc1f90ae7",
      "type": "ENROLLMENT",
      "title": "Ghi danh khóa học thành công",
      "message": "Bạn đã ghi danh thành công vào khóa học 'Lập trình Microservices với Spring Boot'. Chúc bạn học tập tốt!",
      "data": {
        "courseId": "c56a4180-65aa-42ec-a945-5fd21dec0538",
        "url": "/learning/courses/c56a4180-65aa-42ec-a945-5fd21dec0538"
      },
      "isRead": false,
      "readAt": null,
      "createdAt": "2026-09-16T10:15:30Z"
    },
    {
      "id": "3a1b2c3d-4e5f-6a7b-8c9d-0e1f2a3b4c5d",
      "type": "ASSESSMENT",
      "title": "Kết quả bài kiểm tra Quiz",
      "message": "Bạn đã hoàn thành bài kiểm tra 'Kiến thức cốt lõi Docker & Kubernetes' với số điểm 90/100 (Đạt).",
      "data": {
        "courseId": "c56a4180-65aa-42ec-a945-5fd21dec0538",
        "quizId": "f1e2d3c4-b5a6-9788-1122-334455667788",
        "attemptId": "e2d3c4b5-a6f7-8899-aabb-ccddeeff0011"
      },
      "isRead": false,
      "readAt": null,
      "createdAt": "2026-09-16T09:30:00Z"
    }
  ],
  "pagination": {
    "page": 0,
    "size": 10,
    "totalElements": 24,
    "totalPages": 3,
    "last": false
  }
}
```

#### 5.3.2. `GET /api/v1/notifications/unread-count` — Lấy số lượng thông báo chưa đọc
* **Mô tả:** Trả về số lượng thông báo chưa đọc của người dùng hiện tại để hiển thị số lượng trên biểu tượng chuông thông báo (Badge Icon). Kết quả được lưu bộ đệm trên Redis với TTL 1 giờ.
* **Headers yêu cầu:**
  * `X-User-Id: <UUID>`
* **Response Thành công (HTTP 200 OK):**
```json
{
  "success": true,
  "data": {
    "unreadCount": 5
  }
}
```

#### 5.3.3. `PATCH /api/v1/notifications/{id}/read` — Đánh dấu một thông báo là đã đọc
* **Mô tả:** Cập nhật trạng thái `is_read = true` và mốc thời gian `read_at` cho một thông báo xác định. Endpoint kiểm tra chặt chẽ quyền sở hữu tài nguyên.
* **Path Variable:** `id` (UUID của thông báo).
* **Headers yêu cầu:**
  * `X-User-Id: <UUID>`
* **Response Thành công (HTTP 200 OK):**
```json
{
  "success": true,
  "data": {
    "id": "7c9e6679-7425-40de-944b-e07fc1f90ae7",
    "isRead": true,
    "readAt": "2026-09-16T10:20:05Z",
    "updatedAt": "2026-09-16T10:20:05Z"
  }
}
```
* **Response Lỗi — Không tìm thấy thông báo (HTTP 404 Not Found per RFC 7807):**
```json
{
  "type": "https://api.lms.com/errors/notification-not-found",
  "title": "Notification Not Found",
  "status": 404,
  "detail": "Notification with ID '7c9e6679-7425-40de-944b-e07fc1f90ae7' was not found or has been deleted.",
  "instance": "/api/v1/notifications/7c9e6679-7425-40de-944b-e07fc1f90ae7/read"
}
```
* **Response Lỗi — Truy cập trái phép thông báo người khác (HTTP 403 Forbidden per RFC 7807):**
```json
{
  "type": "https://api.lms.com/errors/notification-access-denied",
  "title": "Access Denied",
  "status": 403,
  "detail": "You do not have permission to modify this notification as it does not belong to your account.",
  "instance": "/api/v1/notifications/7c9e6679-7425-40de-944b-e07fc1f90ae7/read"
}
```

#### 5.3.4. `PATCH /api/v1/notifications/read-all` — Đánh dấu toàn bộ thông báo là đã đọc
* **Mô tả:** Đánh dấu tất cả thông báo chưa đọc của tài khoản hiện tại thành đã đọc chỉ bằng một lệnh cập nhật CSDL hàng loạt duy nhất. Sau khi hoàn thành, tự động vô hiệu hóa khóa Redis bộ đếm chưa đọc.
* **Headers yêu cầu:**
  * `X-User-Id: <UUID>`
* **Response Thành công (HTTP 200 OK):**
```json
{
  "success": true,
  "data": {
    "updatedCount": 5,
    "markedAt": "2026-09-16T10:22:15Z"
  }
}
```

#### 5.3.5. `POST /internal/notifications/email/otp` — Gửi email OTP xác thực trực tiếp
* **Mô tả:** Endpoint nội bộ tiếp nhận yêu cầu gửi mã OTP từ `Auth Service` hoặc các dịch vụ nội bộ (phục vụ đăng ký tài khoản mới hoặc yêu cầu đặt lại mật khẩu). Tác vụ gửi thư được bàn giao cho luồng ảo Virtual Thread (`mailTaskExecutor`) xử lý bất đồng bộ, ghi nhật ký vào `email_logs` với trạng thái ban đầu `PENDING`.
* **Headers yêu cầu:**
  * `Content-Type: application/json`
* **Request Body (`SendOtpEmailRequest`):**
```json
{
  "email": "student.hoangphi@example.com",
  "otp": "859421",
  "type": "REGISTRATION",
  "expiresInMinutes": 10
}
```
* **Response Thành công (HTTP 200 OK):**
```json
{
  "success": true,
  "message": "Tiếp nhận yêu cầu gửi OTP thành công",
  "data": {
    "emailLogId": "a1b2c3d4-e5f6-7a8b-9c0d-1e2f3a4b5c6d",
    "recipientEmail": "student.hoangphi@example.com",
    "status": "PENDING",
    "sentAt": null
  }
}
```
* **Phản hồi khi gọi HTTP DELETE tới Resource Thông báo (HTTP 405 Method Not Allowed per RFC 7807):**
  * Do endpoint `DELETE /api/v1/notifications/{id}` đã bị gỡ bỏ hoàn toàn theo chính sách lưu trữ bất biến (`BR-NOTIF-06`), `GlobalExceptionHandler` tiếp nhận `HttpRequestMethodNotSupportedException` và chuẩn hóa phản hồi:
```json
{
  "type": "https://api.lms.com/errors/invalid-request",
  "title": "Method Not Allowed",
  "status": 405,
  "detail": "Request method 'DELETE' is not supported. In-app notifications are stored immutably for audit trails.",
  "instance": "/api/v1/notifications/7c9e6679-7425-40de-944b-e07fc1f90ae7"
}
```

---

## 6. Giao tiếp Liên Dịch vụ & Xử lý Bất đồng bộ (Inter-service Communication) {#section-6-communication}

### 6.1. Sự kiện Xuất bản qua RabbitMQ (Published Events) {#events-published}
* **Trạng thái:** **None (Pure Consumer Architecture)**.
* Notification Service là điểm cuối (Leaf Service) của chu trình Choreography hướng sự kiện trong hệ thống LMS. Để duy trì tính đơn giản và triệt tiêu nguy cơ tạo chu trình lặp thông điệp (Message Loops), dịch vụ này **không xuất bản bất kỳ Domain Event nào** lên Message Broker.

### 6.2. Sự kiện Lắng nghe từ RabbitMQ (Subscribed Events & Event Matrix) {#events-subscribed}

Theo danh mục chuẩn hóa 15 Domain Events của hệ thống tại [ADR-001 §2.4](../adr/ADR-001.md) và [DES-001 §3.2.2](../DES-001.md), Notification Service đăng ký lắng nghe và tiêu thụ toàn bộ các sự kiện từ cả 5 microservices nguồn:

#### Bảng Ma trận Sự kiện Tiêu thụ Toàn diện (Universal Domain Event Matrix)

| STT | Tên Sự Kiện Domain | Publisher Service | Routing Key Chuẩn | Các Thuộc tính Payload Chính (ECST Snapshot) | Mã Template Áp dụng | Kênh Xử lý | Đối tượng Người nhận Mục tiêu |
| :---: | :--- | :--- | :--- | :--- | :--- | :---: | :--- |
| 1 | `USER_REGISTERED` | Auth & Identity | `auth.user.registered` | `userId`, `email`, `fullName`, `verifyToken` | `USER_REGISTERED_EMAIL` | Email | Người dùng vừa đăng ký tài khoản |
| 2 | `PASSWORD_RESET_REQUESTED` | Auth & Identity | `auth.password.reset_requested` | `userId`, `email`, `resetToken`, `expiresAt` | `PASSWORD_RESET_EMAIL` | Email | Người dùng yêu cầu quên mật khẩu |
| 3 | `COURSE_SUBMITTED` | Course & Content | `course.moderation.submitted` | `courseId`, `courseTitle`, `instructorId`, `instructorName` | `COURSE_SUBMITTED_ADMIN_INAPP`<br>`COURSE_SUBMITTED_INSTRUCTOR_INAPP` | In-app | Toàn bộ Quản trị viên (Admin) & Giảng viên sở hữu |
| 4 | `COURSE_APPROVED` | Course & Content | `course.moderation.approved` | `courseId`, `courseTitle`, `instructorId`, `instructorEmail` | `COURSE_APPROVED_INAPP`<br>`COURSE_APPROVED_EMAIL` | In-app + Email | Giảng viên sở hữu khóa học |
| 5 | `COURSE_REJECTED` | Course & Content | `course.moderation.rejected` | `courseId`, `courseTitle`, `instructorId`, `reason` | `COURSE_REJECTED_INAPP`<br>`COURSE_REJECTED_EMAIL` | In-app + Email | Giảng viên sở hữu khóa học |
| 6 | `COURSE_SUSPENDED` | Course & Content | `course.moderation.suspended` | `courseId`, `courseTitle`, `instructorId`, `reason` | `COURSE_SUSPENDED_INAPP`<br>`COURSE_SUSPENDED_EMAIL` | In-app + Email | Giảng viên sở hữu khóa học |
| 7 | `COURSE_UPDATED` | Course & Content | `course.content.updated` | `courseId`, `courseTitle`, `instructorId`, `changeSummary`, `newTotalLessons`, `addedLessonIds`, `removedLessonIds` | `COURSE_UPDATED_INSTRUCTOR_INAPP`<br>`COURSE_UPDATED_STUDENTS_INAPP` | In-app | Giảng viên sở hữu & Toàn bộ học viên đã ghi danh |
| 8 | `ENROLLMENT_CREATED` | Enrollment & Progress | `enrollment.course.created` | `enrollmentId`, `courseId`, `courseTitle`, `studentId`, `studentEmail`, `studentName`, `enrolledAt` | `ENROLLMENT_CONFIRM_INAPP`<br>`ENROLLMENT_CONFIRM_EMAIL` | In-app + Email | Học viên vừa ghi danh khóa học |
| 9 | `QUIZ_SUBMITTED` | Assessment | `assessment.quiz.submitted` | `attemptId`, `quizId`, `courseId`, `studentId`, `studentEmail`, `score`, `passed`, `bestScore` | `QUIZ_RESULT_INAPP` | In-app | Học viên nộp bài kiểm tra |
| 10 | `COURSE_COMPLETED` | Enrollment & Progress | `enrollment.course.completed` | `enrollmentId`, `courseId`, `courseTitle`, `studentId`, `studentEmail`, `completedAt` | `COURSE_COMPLETED_INAPP` | In-app | Học viên hoàn thành 100% bài học |
| 11 | `CERTIFICATE_ISSUED` | Enrollment & Progress | `enrollment.certificate.issued` | `certificateId`, `certificateUuid`, `courseId`, `courseTitle`, `studentId`, `studentName`, `studentEmail`, `issuedAt`, `downloadUrl` | `CERTIFICATE_ISSUED_INAPP`<br>`CERTIFICATE_ISSUED_EMAIL` | In-app + Email | Học viên được cấp chứng chỉ |
| 12 | `QA_QUESTION_POSTED` | Community & Engagement | `community.qa.question_posted` | `threadId`, `courseId`, `courseTitle`, `lessonId`, `studentId`, `studentName`, `instructorId`, `title`, `contentSnippet` | `QA_NEW_QUESTION_INSTRUCTOR_INAPP` | In-app | Giảng viên phụ trách khóa học |
| 13 | `QA_ANSWER_POSTED` | Community & Engagement | `community.qa.answer_posted` | `threadId`, `courseId`, `courseTitle`, `lessonId`, `questionAuthorId`, `responderId`, `responderName`, `isInstructor`, `answerSnippet` | `QA_NEW_ANSWER_STUDENT_INAPP` | In-app | Học viên đặt câu hỏi ban đầu |
| 14 | `COURSE_REVIEWED` | Community & Engagement | `community.review.posted` | `reviewId`, `courseId`, `courseTitle`, `studentId`, `instructorId`, `rating`, `commentSnippet` | `COURSE_REVIEWED_INSTRUCTOR_INAPP` | In-app | Giảng viên nhận đánh giá khóa học |
| 15 | `ANNOUNCEMENT_POSTED` | Community & Engagement | `community.announcement.posted` | `announcementId`, `courseId`, `courseTitle`, `instructorId`, `instructorName`, `title`, `contentSnippet` | `ANNOUNCEMENT_STUDENTS_INAPP`<br>`ANNOUNCEMENT_STUDENTS_EMAIL` | In-app + Email | Toàn bộ học viên đã ghi danh khóa học |

#### 6.2.1. Cấu trúc Message Envelope Chuẩn 7 Trường (Minh họa JSON các Sự kiện Tiêu biểu)

Theo [ADR-001 §2.2](../adr/ADR-001.md), toàn bộ thông điệp nhận được đều tuân thủ cấu trúc JSON Envelope chuẩn:

##### Ví dụ 1: Sự kiện `USER_REGISTERED` từ Auth Service
```json
{
  "eventId": "a1b2c3d4-e5f6-7a8b-9c0d-1e2f3a4b5c6d",
  "eventType": "USER_REGISTERED",
  "occurredAt": "2026-09-16T08:00:00Z",
  "producer": "auth-service",
  "version": "1.0",
  "correlationId": "c9d8e7f6-a5b4-3c2d-1e0f-9a8b7c6d5e4f",
  "payload": {
    "userId": "987e6543-e21b-43d2-b654-426614174111",
    "email": "student.hoangphi@example.com",
    "fullName": "Tô Hoàng Phi",
    "verifyToken": "secret-verify-token-xyz-123"
  }
}
```

##### Ví dụ 2: Sự kiện `CERTIFICATE_ISSUED` từ Enrollment Service
```json
{
  "eventId": "e9a8b7c6-d5e4-3f2a-1b0c-9d8e7f6a5b4c",
  "eventType": "CERTIFICATE_ISSUED",
  "occurredAt": "2026-09-16T11:45:00Z",
  "producer": "enrollment-service",
  "version": "1.0",
  "correlationId": "f8e7d6c5-b4a3-2109-8765-4321fedcba98",
  "payload": {
    "certificateId": "44332211-5566-7788-99aa-bbccddeeff00",
    "certificateUuid": "LMS-CERT-2026-9A8B7C",
    "courseId": "c56a4180-65aa-42ec-a945-5fd21dec0538",
    "courseTitle": "Kiến trúc Microservices Toàn diện với Spring Boot",
    "studentId": "987e6543-e21b-43d2-b654-426614174111",
    "studentName": "Tô Hoàng Phi",
    "studentEmail": "student.hoangphi@example.com",
    "issuedAt": "2026-09-16T11:44:50Z",
    "downloadUrl": "https://api.lms.com/api/v1/certificates/LMS-CERT-2026-9A8B7C/download"
  }
}
```

##### Ví dụ 3: Sự kiện `COURSE_APPROVED` từ Course Service
```json
{
  "eventId": "12345678-1234-1234-1234-1234567890ab",
  "eventType": "COURSE_APPROVED",
  "occurredAt": "2026-09-16T14:20:00Z",
  "producer": "course-service",
  "version": "1.0",
  "correlationId": "a1a2a3a4-b1b2-c1c2-d1d2-e1e2e3e4e5e6",
  "payload": {
    "courseId": "c56a4180-65aa-42ec-a945-5fd21dec0538",
    "courseTitle": "Kiến trúc Microservices Toàn diện với Spring Boot",
    "instructorId": "11223344-5566-7788-9900-aabbccddeeff",
    "instructorEmail": "instructor.boubakar@example.com"
  }
}
```

##### Ví dụ 4: Sự kiện `QA_QUESTION_POSTED` từ Community Service
```json
{
  "eventId": "bbccddeeff00-1122-3344-5566-778899aabbcc",
  "eventType": "QA_QUESTION_POSTED",
  "occurredAt": "2026-09-16T15:10:00Z",
  "producer": "community-service",
  "version": "1.0",
  "correlationId": "99887766-5544-3322-1100-ffeeddccbbaa",
  "payload": {
    "threadId": "33445566-7788-99aa-bbcc-ddeeff001122",
    "courseId": "c56a4180-65aa-42ec-a945-5fd21dec0538",
    "courseTitle": "Kiến trúc Microservices Toàn diện với Spring Boot",
    "lessonId": "77889900-aabb-ccdd-eeff-001122334455",
    "studentId": "987e6543-e21b-43d2-b654-426614174111",
    "studentName": "Tô Hoàng Phi",
    "instructorId": "11223344-5566-7788-9900-aabbccddeeff",
    "title": "Lỗi kết nối RabbitMQ Dead-Letter Exchange trên môi trường Docker",
    "contentSnippet": "Thầy cho em hỏi khi cấu hình DLX thì cờ x-dead-letter-exchange có cần trùng kiểu exchange không ạ?"
  }
}
```

### 6.3. Đối chiếu Topology, Queues, Bindings & Dead-Letter Handling {#rabbitmq-topology}

Tuân thủ nghiêm ngặt mô hình RabbitMQ Topology được định nghĩa tại [ADR-001 §2.5](../adr/ADR-001.md):

* **Topic Exchange Chính:**
  * Tên: `lms.events`
  * Loại: `topic`
  * Cấu hình bền vững: `durable = true`, `auto_delete = false`
* **Queue Riêng của Notification Service:**
  * Tên: `notification.events.queue`
  * Cấu hình bền vững: `durable = true`, `exclusive = false`, `auto_delete = false`
  * Tham số nâng cao (Queue Arguments):
    * `x-dead-letter-exchange`: `lms.events.dlx` (Chuyển tiếp sang DLX khi gặp lỗi không thể xử lý)
    * `x-dead-letter-routing-key`: `lms.events.dlq` (Định tuyến vào hàng đợi chết)
* **Chính sách Acknowledge & Retry:**
  * `acknowledge-mode: auto`: Spring AMQP quản lý xác nhận tin nhắn tự động khi luồng consumer hoàn tất thành công.
  * Retry Policy: Spring Retry cấu hình tối đa 3 lần thử (`max-attempts = 3`) với Exponential Backoff (`initial-interval: 1000ms`, `multiplier: 2.0`, `max-interval: 4000ms`).
  * `default-requeue-rejected: false`: Khi vượt quá số lần retry tối đa hoặc gặp lỗi định dạng nghiêm trọng, message không bao giờ requeue lại queue chính mà được tự động đẩy sang DLX `lms.events.dlx`.
* **Danh mục Binding Keys Gắn kết (`notification.events.queue` $\leftrightarrow$ `lms.events`):**
  * `auth.#`: Bắt toàn bộ sự kiện xác thực định danh (`auth.user.registered`, `auth.password.reset_requested`).
  * `course.moderation.#`: Bắt các sự kiện kiểm duyệt khóa học (`submitted`, `approved`, `rejected`, `suspended`).
  * `course.content.updated`: Bắt sự kiện cập nhật đề cương/bài học mới của khóa học.
  * `enrollment.#`: Bắt toàn bộ sự kiện ghi danh, hoàn thành và cấp chứng chỉ (`enrollment.course.created`, `enrollment.course.completed`, `enrollment.certificate.issued`).
  * `assessment.quiz.submitted`: Bắt sự kiện nộp bài kiểm tra trắc nghiệm.
  * `community.#`: Bắt toàn bộ sự kiện thảo luận hỏi đáp, đánh giá sao và bản tin khóa học (`community.qa.*`, `community.review.*`, `community.announcement.*`).
* **Hạ tầng Xử lý Ngoại lệ Dead-Letter Exchange (DLX & DLQ):**
  * Exchange: `lms.events.dlx` (Loại `direct`, `durable = true`).
  * Queue: `lms.events.dlq` (Hàng đợi lưu trữ thông điệp lỗi, `durable = true`).
  * Binding: `lms.events.dlq` liên kết với `lms.events.dlx` bằng routing key `lms.events.dlq`.
  * Chính sách Re-drive: Hỗ trợ nạp lại thông điệp lỗi thông qua RabbitMQ Shovel Plugin hoặc API quản trị nội bộ sau khi giải quyết lỗi nghiệp vụ/CSDL.

### 6.4. Xử lý Khử trùng lặp Idempotency qua `consumed_events` {#idempotency-deduplication}

Nhằm đáp ứng yêu cầu At-Least-Once Delivery của RabbitMQ mà không gây ra tác dụng phụ (Side-effects), Notification Service áp dụng mẫu thiết kế **Idempotent Consumer Pattern**:

1. Khi listener nhận thông điệp, đọc trường `eventId` từ JSON Envelope.
2. Thực hiện truy vấn nhanh:
   ```sql
   SELECT 1 FROM consumed_events WHERE consumed_event_id = :eventId;
   ```
3. Nếu bản ghi đã tồn tại:
   * Ghi log mức `DEBUG`: `Event {eventId} already consumed. Skipping processing.`
   * Bỏ qua xử lý, container tự động gửi ACK để loại thông điệp khỏi queue.
4. Nếu bản ghi chưa tồn tại:
   * Bản sao phòng thủ dữ liệu (Defensive Copy): Tạo `new HashMap<>(envelope.payload())` nhằm tránh rủi ro biến đổi dữ liệu song song giữa các luồng.
   * Mở `@Transactional` kết nối CSDL PostgreSQL `notification_db`.
   * Khởi tạo thông báo in-app trong `notifications` và bản ghi gửi mail trong `email_logs`.
   * Thực thể `ConsumedEvent` hiện thực interface `Persistable<UUID>` của Spring Data JPA với cờ `isNew = true` (vì ID do RabbitMQ `eventId` cung cấp trước). Nhờ đó, Hibernate gọi trực tiếp `entityManager.persist()` thay vì chạy câu lệnh `SELECT` kiểm tra dư thừa.
   * Commit transaction. Nếu gặp xung đột khóa chính (`Unique Violation Error` mã SQL `23505` do hai tiến trình cùng nhận một thông điệp song song), transaction sẽ tự động rollback và Consumer bỏ qua thông điệp an toàn.

### 6.5. Lời gọi Đồng bộ OpenFeign Ra Ngoài (Outbound REST Calls) {#openfeign-outbound}
* **Trạng thái:** **None (Hoàn toàn Độc lập Không phụ thuộc Đồng bộ)**.
* Nhờ áp dụng triệt để nguyên tắc **Event-Carried State Transfer (ECST)**, mọi dữ liệu ngữ cảnh cần thiết để dựng nội dung thông báo và email đều nằm trọn vẹn trong `payload` của sự kiện. Notification Service **không thực hiện bất kỳ lời gọi OpenFeign nào ra bên ngoài**, triệt tiêu 100% nguy cơ lỗi tầng (Cascading Failures) và bảo vệ chỉ số độ sẵn sàng cao `NFR-REL-01`.

### 6.6. Tích hợp Dịch vụ Email Ngoại vi (SMTP Integration) {#smtp-integration}

* **Thư viện Điều phối:** Spring Boot Starter Mail (`JavaMailSenderImpl`).
* **Giao thức Bảo mật:** SMTP qua TLS/STARTTLS (Cổng 587) hoặc SSL (Cổng 465).
* **Định dạng Nội dung:** HTML đa thành phần (MIME Multipart/Alternative) hỗ trợ mã hóa ký tự tiếng Việt đầy đủ (`UTF-8`).
* **Động cơ Dựng Email:** Thymeleaf Template Engine 3.x nạp tệp `.html` từ thư mục `resources/templates/email/` tương ứng với `template_code`.
* **Cơ chế Phân luồng:** Lời gọi gửi mail qua mạng ngoại vi được bọc trong tác vụ bất đồng bộ `@Async("mailTaskExecutor")` vận hành trên Virtual Threads Java 21, đảm bảo không bao giờ chặn (block) luồng tiêu thụ RabbitMQ Listener.

---

## 7. Bảo mật, Bộ nhớ đệm & Khả năng Phục hồi (NFR & Resilience) {#section-7-nfr}

### 7.1. Bảo mật & Phân quyền Truy cập (Security & RBAC) {#security-rbac}

* **Xác thực Danh tính (Identity Verification):**
  * Notification Service là Resource Server nội bộ được bảo vệ bởi API Gateway ([ADR-005](../adr/ADR-005.md)). Mọi request từ bên ngoài đi qua Gateway đều được kiểm tra tính hợp lệ của Access Token và tự động inject hai HTTP Headers:
    * `X-User-Id`: Chứa UUID của tài khoản người dùng đang đăng nhập.
    * `X-User-Roles`: Chứa danh sách vai trò (`ROLE_STUDENT`, `ROLE_INSTRUCTOR`, `ROLE_ADMIN`).
* **Kiểm tra Quyền Sở hữu Dữ liệu Nghiêm ngặt (Strict Resource Ownership Check):**
  * Mọi phương thức trong `NotificationController` bắt buộc phải đối chiếu `X-User-Id` với trường `user_id` của bản ghi trong CSDL:
    ```java
    @PatchMapping("/{id}/read")
    public ResponseEntity<ApiResponse<NotificationDto>> markAsRead(
            @PathVariable UUID id,
            @RequestHeader("X-User-Id") UUID currentUserId) {
        Notification notification = notificationRepository.findByIdAndIsDeletedFalse(id)
            .orElseThrow(() -> new EntityNotFoundException("NOTIFICATION_NOT_FOUND", id));
        
        if (!notification.getUserId().equals(currentUserId)) {
            throw new AccessDeniedException("NOTIFICATION_ACCESS_DENIED");
        }
        // Tiến hành cập nhật trạng thái
    }
    ```
  * Truy vấn danh sách `GET /api/v1/notifications` luôn tự động bổ sung điều kiện `WHERE user_id = :currentUserId AND is_deleted = false`, ngăn chặn hoàn toàn việc rò rỉ dữ liệu thông báo giữa các người dùng.

### 7.2. Chiến lược Bộ đệm Redis cho Số lượng Thông báo Chưa đọc {#redis-caching}

Số lượng thông báo chưa đọc (Unread Count) là thông tin được gọi liên tục bởi Web SPA và Mobile App mỗi khi người dùng chuyển trang hoặc mở ứng dụng. Để giải phóng CSDL PostgreSQL khỏi các lệnh `COUNT(*)` đắt đỏ:

* **Cấu trúc Khóa Redis (Key Pattern):**
  `notification:unread:{userId}` (Ví dụ: `notification:unread:987e6543-e21b-43d2-b654-426614174111`).
* **Loại dữ liệu (Data Type):** Redis String (Số nguyên đếm số lượng).
* **Thời gian sống (TTL):** 3600 giây (1 giờ).
* **Chiến lược Bộ đệm (Cache Strategy):**
  * *Khi đọc (Cache-Aside):* Kiểm tra Redis trước. Nếu có (Cache Hit) $\rightarrow$ Trả về ngay (< 1ms). Nếu không có (Cache Miss) $\rightarrow$ Đếm từ PostgreSQL, ghi vào Redis với TTL 1 giờ.
  * *Khi có biến động (Cache Invalidation):*
    1. Khi Consumer tạo mới một thông báo In-app $\rightarrow$ Thực hiện xóa khóa `REDIS.DEL notification:unread:{userId}`.
    2. Khi người dùng bấm đọc một thông báo (`PATCH /{id}/read`) $\rightarrow$ Xóa khóa `REDIS.DEL`.
    3. Khi người dùng bấm đọc tất cả (`PATCH /read-all`) $\rightarrow$ Đặt trực tiếp giá trị `REDIS.SET notification:unread:{userId} 0`.

### 7.3. Khả năng Chịu lỗi & Từ điển Mã lỗi RFC 7807 (Problem Details) {#resilience-errors}

Tất cả các ngoại lệ nghiệp vụ và lỗi hệ thống đều được chuẩn hóa theo chuẩn RFC 7807 `application/problem+json` theo quyết định [ADR-009](../adr/ADR-009.md).

#### Từ điển Mã lỗi Chuẩn (Error Code Dictionary)

| Mã Lỗi Java / Enum | HTTP Status | URI Type (`https://api.lms.com/errors/...`) | Mô tả Nguyên nhân & Ngữ cảnh Xảy ra |
| :--- | :---: | :--- | :--- |
| `NOTIFICATION_NOT_FOUND` | 404 | `https://api.lms.com/errors/notification-not-found` | Không tìm thấy thông báo theo ID yêu cầu hoặc bản ghi đã bị đánh dấu ẩn. |
| `NOTIFICATION_ACCESS_DENIED` | 403 | `https://api.lms.com/errors/notification-access-denied` | Người dùng cố gắng đọc hoặc chỉnh sửa thông báo thuộc quyền sở hữu của tài khoản khác. |
| `INVALID_NOTIFICATION_TYPE` | 400 | `https://api.lms.com/errors/invalid-notification-type` | Tham số lọc danh mục `type` không hợp lệ (ngoài các giá trị Enums cho phép). |
| `INVALID_SORT_FIELD` | 400 | `https://api.lms.com/errors/invalid-sort-field` | Tham số sắp xếp `sort` chứa trường nằm ngoài danh sách cho phép (Allowlist: `createdAt`, `updatedAt`, `isRead`, `readAt`, `type`). |
| `INVALID_REQUEST` / `METHOD_NOT_ALLOWED` | 405 | `https://api.lms.com/errors/invalid-request` | Phương thức HTTP không được hỗ trợ (ví dụ: client gửi lệnh `DELETE /api/v1/notifications/{id}`). |
| `TEMPLATE_NOT_FOUND` | 404 | `https://api.lms.com/errors/template-not-found` | Mã template cấu hình trong sự kiện không tồn tại trong bảng `notification_templates`. |
| `TEMPLATE_RENDER_ERROR` | 500 | `https://api.lms.com/errors/template-render-error` | Lỗi cú pháp hoặc thiếu biến dữ liệu trong quá trình dựng HTML email qua Thymeleaf. |
| `EMAIL_DISPATCH_FAILED` | 502 | `https://api.lms.com/errors/email-dispatch-failed` | Máy chủ SMTP ngoại vi từ chối kết nối hoặc gặp lỗi xác thực đường truyền. |
| `INTERNAL_SERVER_ERROR` | 500 | `https://api.lms.com/errors/internal-server-error` | Lỗi máy chủ nội bộ không xác định được xử lý bởi GlobalExceptionHandler. |

### 7.4. Cấu hình Luồng Ảo Java 21 & Xử lý Tác vụ Mail Bất đồng bộ (Virtual Threads per ADR-007) {#virtual-threads-mail}

* **Khai thác Project Loom Virtual Threads:**
  * Việc gửi email qua giao thức mạng SMTP có thời gian chờ (I/O Blocking latency) dao động từ 500ms đến 3000ms mỗi email. Nếu sử dụng Thread Pool truyền thống của hệ điều hành (Platform Threads), hệ thống sẽ nhanh chóng bị cạn kiệt luồng (Thread Exhaustion) khi có đợt gửi mail hàng loạt (ví dụ: Giảng viên đăng bản tin thông báo gửi cho 5.000 học viên).
  * Áp dụng [ADR-007](../adr/ADR-007.md), dịch vụ kích hoạt luồng ảo toàn diện trong Spring Boot:
    ```properties
    spring.threads.virtual.enabled=true
    ```
  * Cấu hình Task Executor chuyên dụng cho việc phát tán email:
    ```java
    @Configuration
    @EnableAsync
    public class AsyncMailConfig {
        @Bean(name = "mailTaskExecutor")
        public Executor mailTaskExecutor() {
            SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor("notif-mail-");
            executor.setVirtualThreads(true);
            return executor;
        }
    }
    ```
  * Khi Consumer nhận được sự kiện gửi email, tác vụ gửi thư được đẩy vào `mailTaskExecutor`. Hàng ngàn luồng ảo có thể hoạt động đồng thời với chi phí bộ nhớ cực thấp (~ vài KB mỗi thread), triệt tiêu hoàn toàn tắc nghẽn tài nguyên và đảm bảo luồng chính xử lý In-app Notification duy trì tốc độ phản hồi tức thì.

### 7.5. Cấu hình Kỹ thuật Nền tảng (Platform Technical Configurations) {#platform-configs}

* **`JacksonConfig` (Tolerant Reader):** Cung cấp `ObjectMapper` tùy biến với `FAIL_ON_UNKNOWN_PROPERTIES = false`, cho phép dịch vụ tiếp nhận payload sự kiện mở rộng mà không bị lỗi tương thích ngược, đồng thời đăng ký `JavaTimeModule` để serialize thời gian chuẩn ISO-8601.
* **`ThymeleafConfig` (Dynamic Template Engine):** Thiết lập cơ chế kép với `ClassLoaderTemplateResolver` (nạp file mẫu HTML email trong resources với bộ đệm `cache: true` ở production, `false` ở local dev) và `StringTemplateResolver` (biên dịch trực tiếp template chuỗi lưu trữ trong CSDL).
* **`RedisConfig`:** Đăng ký `StringRedisTemplate` phục vụ bộ đếm chưa đọc dạng nguyên tử và `RedisTemplate<String, Object>` với Jackson Serializer cho các đối tượng phức tạp.
* **`OpenApiConfig`:** Tích hợp Swagger/OpenAPI 3.0 với tài liệu hóa đầy đủ các API, thiết lập cấu hình multi-server hỗ trợ gọi trực tiếp `:8086` hoặc thông qua API Gateway `:8080/api/v1/notifications`.
