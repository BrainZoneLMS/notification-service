# LMS Notification Service (`notification-service`)

> **Trung tâm Thông báo Trong Ứng dụng (In-app Notification Center) & Động cơ Gửi Thư Giao dịch Tự động (Automated Transactional Email Engine)** trong hệ sinh thái Microservices LMS.

---

## 1. Giới thiệu Tổng quan (Overview)

`notification-service` là dịch vụ vệ tinh (Satellite Microservice) chuyên trách thuộc nền tảng LMS, vận hành tại **Port nội bộ `8086`**. Dịch vụ đóng vai trò là điểm hội tụ xử lý thông tin liên lạc xuyên suốt toàn bộ hệ thống thông qua hai kênh:
1. **In-app Notifications:** Hộp thư thông báo cá nhân cho Học viên, Giảng viên và Quản trị viên (`UC-COM-06`), hỗ trợ hiển thị badge count, đánh dấu đã đọc, đọc toàn bộ và cuộn lười (Lazy loading / Infinite scroll). Dữ liệu được lưu trữ bất biến (Immutable Audit Trail) phục vụ kiểm toán học tập.
2. **Transactional Emails:** Phát tán thư điện tử tự động (kích hoạt tài khoản, đặt lại mật khẩu, phê duyệt khóa học, xác nhận thanh toán/ghi danh, cấp chứng chỉ...) qua máy chủ SMTP.

### Nguyên tắc Kiến trúc Cốt lõi
* **Event-Driven Architecture & Event-Carried State Transfer (ECST):** Lắng nghe các sự kiện nghiệp vụ qua RabbitMQ (`lms.events`). Payload của sự kiện mang đầy đủ ngữ cảnh hiển thị, triệt tiêu 100% nhu cầu gọi ngược REST (OpenFeign) về các core domain services.
* **Pure Consumer / Leaf Service:** Không phát tán thêm bất kỳ Domain Event nào ra bên ngoài để tránh chu trình phụ thuộc vòng lặp.
* **Idempotent Consumer:** Đảm bảo tính bất biến khi tiếp nhận lại thông điệp (At-Least-Once Delivery) nhờ bảng chốt chặn `consumed_events` (hiện thực `Persistable<UUID>` theo chuẩn `ADR-001`).
* **Non-blocking Email Dispatcher:** Ứng dụng **Java 21 Virtual Threads (Project Loom)** để xử lý I/O gửi mail SMTP bất đồng bộ, cách ly hoàn toàn lỗi SMTP khỏi luồng lưu trữ In-app.
* **Optimistic Locking & Resilient Retries:** Áp dụng `@Version` trên `email_logs` kết hợp partial index `idx_email_logs_failed_created` và background worker `EmailRetryWorker` quét batch 50 email lỗi để phát tán lại an toàn, chống xung đột giữa nhiều instances.
* **High-performance Badge Count:** Tối ưu hóa truy vấn số lượng thông báo chưa đọc bằng **Redis Cache-Aside** (`notification:unread:{userId}`), duy trì độ trễ < 2ms.

---

## 2. Vị trí trong Hệ sinh thái LMS (Ecosystem Integration)

Dịch vụ được thiết kế tối giản, tập trung thuần túy vào nghiệp vụ thông báo nhờ kết hợp với hai repository nền tảng:

```
┌────────────────────────────────────────────────────────────────────────┐
│                        HỆ SINH THÁI LMS                                │
│                                                                        │
│   ┌───────────────────────────┐      ┌─────────────────────────────┐   │
│   │    lms-infrastucture      │      │         lms-common          │   │
│   │  (Docker Compose & Infra) │      │      (Shared Library)       │   │
│   │  - PostgreSQL 16          │      │  - Base DTO & EventEnvelope │   │
│   │  - RabbitMQ 3.13 (/lms)   │      │  - RFC 7807 ProblemDetails  │   │
│   │  - Redis 7                │      │  - Identity Context Filter  │   │
│   │  - Mailpit / SMTP Server  │      │  - Base Exceptions & Enums  │   │
│   └─────────────┬─────────────┘      └──────────────┬──────────────┘   │
│                 │ (Runtime Services)                │ (Maven Lib)      │
│                 ▼                                   ▼                  │
│       ┌────────────────────────────────────────────────────┐           │
│       │      notification-service (Cấu trúc MVC)           │           │
│       │      - In-app Notification APIs                    │           │
│       │      - Internal OTP Email API                      │           │
│       │      - RabbitMQ Event Listeners                    │           │
│       │      - Thymeleaf Template Engine                   │           │
│       │      - Async SMTP Mail Dispatcher                  │           │
│       └────────────────────────────────────────────────────┘           │
└────────────────────────────────────────────────────────────────────────┘
```

1. **`lms-infrastucture`:** Cung cấp toàn bộ môi trường chạy cục bộ và staging (PostgreSQL, Redis, RabbitMQ, Mailpit/SMTP, API Gateway). Service chỉ cần trỏ biến môi trường về các container này.
2. **`lms-common`:** Cung cấp thư viện phụ thuộc dùng chung (`EventEnvelope<T>`, lớp xử lý danh tính người dùng `X-User-Id`, chuẩn lỗi RFC 7807 `ProblemDetail`, các tiện ích Jackson serialize Date/Time...).

---

## 3. Cây Thư mục Dự án (MVC Project Structure)

Nhờ tách các thành phần hạ tầng và thư viện dùng chung sang hai repo chuyên biệt, mã nguồn `notification-service` được tổ chức tinh gọn theo **mô hình MVC chuẩn của Spring Boot**, loại bỏ các tầng trừu tượng dư thừa:

```text
notification-service/
├── src/
│   ├── main/
│   │   ├── java/com/lms/notification/
│   │   │   ├── NotificationServiceApplication.java      # Entry Point Spring Boot
│   │   │   │
│   │   │   ├── config/                                  # Cấu hình kỹ thuật dịch vụ
│   │   │   │   ├── AsyncMailConfig.java                 # VirtualThreadTaskExecutor ("notif-mail-")
│   │   │   │   ├── RabbitMQConfig.java                  # Exchange lms.events, DLX, DLQ, Bindings
│   │   │   │   ├── RedisConfig.java                     # Lettuce Connection & RedisTemplate
│   │   │   │   ├── ThymeleafConfig.java                 # Dynamic Template Resolver (In-app & Email)
│   │   │   │   ├── OpenApiConfig.java                   # Swagger / OpenAPI 3.0 (multi-server configuration)
│   │   │   │   └── JacksonConfig.java                   # Tolerant Reader (FAIL_ON_UNKNOWN_PROPERTIES=false)
│   │   │   │
│   │   │   ├── controller/                              # [CONTROLLER] Tầng tiếp nhận HTTP REST API
│   │   │   │   ├── NotificationController.java          # /api/v1/notifications/** (Public Client API, Lazy loading)
│   │   │   │   ├── InternalEmailController.java         # /internal/notifications/email/otp (Internal OTP API)
│   │   │   │   ├── NotificationMetricsController.java   # /internal/notifications/metrics (Internal BFF)
│   │   │   │   └── advice/
│   │   │   │       └── GlobalExceptionHandler.java      # Bắt lỗi tập trung → RFC 7807 Problem Details (kèm 405)
│   │   │   │
│   │   │   ├── service/                                 # [SERVICE] Tầng xử lý nghiệp vụ
│   │   │   │   ├── NotificationService.java             # Quản lý hộp thư cá nhân, lazy load, đọc, đếm chưa đọc
│   │   │   │   ├── EmailDispatchService.java            # Gửi mail bất đồng bộ, logging & atomic claim retry
│   │   │   │   ├── TemplateRenderService.java           # Render mẫu Thymeleaf từ JSON payload
│   │   │   │   ├── NotificationMetricsService.java      # Tổng hợp số liệu throughput in-app & email
│   │   │   │   ├── impl/                                # Hiện thực cụ thể của các interfaces
│   │   │   │   │   ├── NotificationServiceImpl.java
│   │   │   │   │   ├── EmailDispatchServiceImpl.java
│   │   │   │   │   ├── TemplateRenderServiceImpl.java
│   │   │   │   │   └── NotificationMetricsServiceImpl.java
│   │   │   │   └── worker/                              # Background Scheduled Tasks
│   │   │   │       └── EmailRetryWorker.java            # Quét batch 50 email FAILED (@Version optimistic lock)
│   │   │   │
│   │   │   ├── repository/                              # [REPOSITORY] Tầng truy xuất dữ liệu Spring Data JPA
│   │   │   │   ├── NotificationRepository.java          # Truy vấn phân trang lazy loading thông báo in-app
│   │   │   │   ├── EmailLogRepository.java              # Ghi vết & lọc email lỗi để retry (@Version lock)
│   │   │   │   ├── NotificationTemplateRepository.java  # Quản lý mã template HTML / in-app
│   │   │   │   └── ConsumedEventRepository.java         # Chốt chặn Idempotent Consumer (Persistable<UUID>)
│   │   │   │
│   │   │   ├── model/                                   # [MODEL] Thực thể dữ liệu, DTOs & Enums
│   │   │   │   ├── entity/                              # JPA Entities
│   │   │   │   │   ├── Notification.java                # Bảng 'notifications' (In-app Center, @SQLRestriction)
│   │   │   │   │   ├── EmailLog.java                    # Bảng 'email_logs' (Nhật ký gửi mail, @Version)
│   │   │   │   │   ├── NotificationTemplate.java        # Bảng 'notification_templates' (Mẫu nội dung)
│   │   │   │   │   └── ConsumedEvent.java               # Bảng 'consumed_events' (Chống trùng lặp, Persistable)
│   │   │   │   ├── dto/
│   │   │   │   │   ├── request/
│   │   │   │   │   │   ├── NotificationFilterRequest.java # Tham số lọc (page, size, isRead, type, sort)
│   │   │   │   │   │   └── SendOtpEmailRequest.java       # Yêu cầu gửi OTP email nội bộ
│   │   │   │   │   └── response/
│   │   │   │   │       ├── NotificationResponse.java     # Chi tiết thông báo trả về Client
│   │   │   │   │       ├── UnreadCountResponse.java      # Số lượng thông báo chưa đọc
│   │   │   │   │       ├── MarkAllReadResponse.java      # Kết quả đọc tất cả
│   │   │   │   │       ├── SendEmailResponse.java        # Kết quả tiếp nhận gửi email
│   │   │   │   │       └── NotificationMetricsResponse.java # Thống kê throughput
│   │   │   │   ├── enums/
│   │   │   │   │   ├── NotificationType.java            # SYSTEM, COURSE, ENROLLMENT, ASSESSMENT, COMMUNITY
│   │   │   │   │   ├── EmailStatus.java                 # PENDING, SENT, FAILED
│   │   │   │   │   └── TemplateChannel.java             # IN_APP, EMAIL
│   │   │   │   └── exception/
│   │   │   │       ├── NotificationNotFoundException.java
│   │   │   │       ├── NotificationAccessDeniedException.java
│   │   │   │       ├── InvalidNotificationTypeException.java
│   │   │   │       ├── InvalidSortFieldException.java
│   │   │   │       ├── TemplateNotFoundException.java
│   │   │   │       ├── TemplateRenderException.java
│   │   │   │       └── EmailDispatchFailedException.java
│   │   │   │
│   │   │   ├── messaging/                               # Tầng lắng nghe sự kiện RabbitMQ (Consumers)
│   │   │   │   ├── AuthEventListener.java               # auth.user.registered, auth.password.reset_requested
│   │   │   │   ├── CourseEventListener.java             # course.moderation.*, course.content.updated
│   │   │   │   ├── EnrollmentEventListener.java         # enrollment.created, completed, certificate.issued
│   │   │   │   ├── AssessmentEventListener.java         # assessment.quiz.submitted
│   │   │   │   ├── CommunityEventListener.java          # community.qa.*, review.*, announcement.*
│   │   │   │   ├── EventPayloadHelper.java              # Helper trích xuất payload an toàn & defensive copy
│   │   │   │   ├── NotificationEventConsumer.java       # Điều phối chung consumer logic
│   │   │   │   └── IdempotencyHandler.java              # Kiểm tra & ghi vết event_id trước khi xử lý
│   │   │   │
│   │   │   └── mapper/                                  # MapStruct Mappers (Entity <-> DTO)
│   │   │       └── NotificationMapper.java
│   │   │
│   │   └── resources/
│   │       ├── application.yml                          # Cấu hình mặc định (đọc biến môi trường)
│   │       ├── application-dev.yml                      # Cấu hình môi trường Local Dev
│   │       ├── application-docker.yml                   # Cấu hình kết nối container trong Docker Network
│   │       ├── db/migration/                            # Flyway SQL Migrations
│   │       │   ├── V1__init_schema.sql                  # Tạo 4 bảng chính & kích hoạt pgcrypto
│   │       │   ├── V2__seed_templates.sql               # Seed danh mục 15 templates mẫu
│   │       │   ├── V3__indexes.sql                      # Chỉ mục tối ưu truy vấn & partial index
│   │       │   └── V4__add_email_log_version_and_purge_indexes.sql # Bổ sung version (@Version) & retry index
│   │       └── templates/email/                         # Thymeleaf HTML Templates cho Email giao dịch
│   │           ├── user-registered.html
│   │           ├── password-reset.html
│   │           ├── course-approved.html
│   │           ├── course-rejected.html
│   │           ├── course-suspended.html
│   │           ├── enrollment-confirm.html
│   │           ├── certificate-issued.html
│   │           └── announcement.html
│   │
│   └── test/
│       └── java/com/lms/notification/
│           ├── config/                                  # Unit tests cấu hình wiring
│           │   └── ConfigWiringTest.java
│           ├── controller/                              # MockMvc Unit Test cho Controllers
│           │   ├── NotificationControllerTest.java
│           │   └── InternalEmailControllerTest.java
│           ├── service/                                 # JUnit 5 & Mockito Test cho Business Logic
│           │   ├── NotificationServiceImplTest.java
│           │   ├── TemplateRenderServiceImplTest.java
│           │   └── EmailDispatchServiceImplTest.java
│           └── messaging/                               # Test Idempotency, Concurrency & RabbitMQ Flow
│               ├── AuthEventListenerTest.java
│               ├── EventPayloadImmutabilityTest.java
│               ├── IdempotencyHandlerTest.java
│               └── NotificationEventConsumerConcurrencyTest.java
│
├── Dockerfile                                           # Multi-stage build (Temurin Java 21)
├── .env.example                                         # File mẫu các biến môi trường
├── pom.xml                                              # Quản lý dependencies Maven
└── README.md
```

---

## 4. Công nghệ & Thư viện Sử dụng (Tech Stack)

| Thành phần | Công nghệ / Thư viện | Vai trò |
| :--- | :--- | :--- |
| **Platform & Core** | Java 21 (LTS), Spring Boot 4.x / 3.x | Nền tảng ứng dụng hiện đại, hỗ trợ Virtual Threads |
| **Concurrency** | Project Loom Virtual Threads (`ADR-007`) | Xử lý I/O gửi mail SMTP không đồng bộ, tải cao |
| **Database & ORM** | PostgreSQL 16, Spring Data JPA, Hibernate 6+ | Quản lý dữ liệu quan hệ, hỗ trợ trường `data` JSONB |
| **Schema Migration** | Flyway Migration | Quản lý phiên bản CSDL tự động (`V1`, `V2`, `V3`, `V4`) |
| **Message Broker** | RabbitMQ 3.13+ (Spring AMQP) | Tiêu thụ Domain Events qua Topic Exchange `lms.events` |
| **Caching Layer** | Redis 7 (Spring Data Redis, Lettuce) | Cache số lượng thông báo chưa đọc (`unreadCount`) |
| **Template Engine** | Thymeleaf 3.x | Biên dịch động nội dung In-app và HTML Email |
| **Mail Dispatcher** | Spring Boot Starter Mail (`JavaMailSender`) | Gửi email giao dịch qua SMTP TLS/SSL (587/465) |
| **DTO Mapping** | MapStruct | Ánh xạ đối tượng Entity ↔ DTO hiệu năng cao tại compile-time |
| **Error Handling** | RFC 7807 (`ProblemDetail`) | Chuẩn hóa phản hồi lỗi API toàn diện (`ADR-009`) |
| **Observability** | Spring Boot Actuator, Micrometer Prometheus | Giám sát `health`, `metrics`, latency và consumer lag |

---

## 5. Hợp đồng RESTful API (API Contracts)

### 5.1. Public Client APIs (`/api/v1/notifications/**`)
> Yêu cầu danh tính người dùng được API Gateway thẩm định và đính kèm qua HTTP Header: `X-User-Id` (UUID).

| Phương thức | Endpoint | Mô tả | Tham số / Body | Phản hồi Thành công (200) |
| :---: | :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/notifications` | Lấy danh sách thông báo cá nhân (Lazy loading / Infinite scroll) | Query: `page`, `size`, `isRead`, `type`, `sort` (Allowlist: `createdAt`, `updatedAt`, `isRead`, `readAt`, `type`) | `{ "data": [NotificationResponse], "pagination": { ..., "last": false } }` |
| `GET` | `/api/v1/notifications/unread-count` | Lấy số lượng thông báo chưa đọc (Badge Icon) | Header `X-User-Id` (đọc qua Redis Cache) | `{ "data": { "unreadCount": 3 } }` |
| `PATCH` | `/api/v1/notifications/{id}/read` | Đánh dấu 1 thông báo là đã đọc | Path: `id` (UUID thông báo) | `{ "data": { "id": "...", "isRead": true, "readAt": "..." } }` |
| `PATCH` | `/api/v1/notifications/read-all` | Đánh dấu tất cả thông báo là đã đọc | Header `X-User-Id` | `{ "data": { "updatedCount": 5, "markedAt": "..." } }` |

> **Lưu ý về API DELETE:** Endpoint `DELETE /api/v1/notifications/{id}` đã bị gỡ bỏ theo chính sách lưu trữ bất biến (`BR-NOTIF-06`). Mọi yêu cầu HTTP DELETE tới resource này sẽ nhận về HTTP 405 Method Not Allowed (`INVALID_REQUEST`).

### 5.2. Internal APIs & Monitoring
| Phương thức | Endpoint | Mục đích | Giới hạn gọi |
| :---: | :--- | :--- | :--- |
| `POST` | `/internal/notifications/email/otp` | Tiếp nhận gửi email OTP từ Auth Service | Body: `SendOtpEmailRequest` (`email, otp, type, expiresInMinutes`) — Mạng nội bộ |
| `GET` | `/internal/notifications/metrics` | Lấy số liệu throughput In-app & Email cho Admin BFF | Chỉ cho phép mạng nội bộ |
| `GET` | `/actuator/health` | Kiểm tra tình trạng kết nối DB, Redis, RabbitMQ, Mail | Healthcheck container & Docker |
| `GET` | `/actuator/prometheus` | Xuất số liệu giám sát định dạng Prometheus | Hệ thống giám sát (Grafana/Prometheus) |

### 5.3. Chuẩn Báo Lỗi RFC 7807 (`application/problem+json`)
Tất cả các lỗi nghiệp vụ và hệ thống đều được bọc theo chuẩn RFC 7807:
```json
{
  "type": "https://api.lms.com/errors/notification-access-denied",
  "title": "Access Denied",
  "status": 403,
  "detail": "Bạn không có quyền thao tác trên thông báo này.",
  "instance": "/api/v1/notifications/7c9e6679-7425-40de-944b-e07fc1f90ae7/read",
  "code": "NOTIFICATION_ACCESS_DENIED",
  "timestamp": "2026-09-30T10:00:00Z",
  "correlationId": "c9d8e7f6-a5b4-3c2d-1e0f-9a8b7c6d5e4f"
}
```

---

## 6. Danh mục Sự kiện Tiêu thụ từ RabbitMQ (Event-Driven Matrix)

Notification Service đăng ký lắng nghe hàng đợi **`notification.events.queue`** gắn vào Topic Exchange **`lms.events`**, xử lý 15 sự kiện nghiệp vụ từ 5 dịch vụ nguồn:

| Dịch vụ Nguồn | Sự kiện (Event Type) | Routing Key | In-App | Email | Nội dung Xử lý |
| :--- | :--- | :--- | :---: | :---: | :--- |
| **Auth Service** | `USER_REGISTERED` | `auth.user.registered` | - | Có | Gửi email kích hoạt tài khoản / chào mừng thành viên mới |
| | `PASSWORD_RESET_REQUESTED` | `auth.password.reset_requested` | - | Có | Gửi link/mã OTP đặt lại mật khẩu bảo mật |
| **Course Service** | `COURSE_APPROVED` | `course.moderation.approved` | Có | Có | Báo giảng viên khóa học đã được phê duyệt xuất bản |
| | `COURSE_REJECTED` | `course.moderation.rejected` | Có | Có | Báo giảng viên khóa học bị từ chối kèm lý do phản hồi |
| | `COURSE_SUSPENDED` | `course.moderation.suspended` | Có | Có | Cảnh báo giảng viên khóa học bị tạm ngưng do vi phạm |
| | `COURSE_UPDATED` | `course.content.updated` | Có | - | Báo cho học viên đang theo học nội dung bài giảng mới |
| **Enrollment Service** | `ENROLLMENT_CREATED` | `enrollment.created` | Có | Có | Xác nhận thanh toán & ghi danh khóa học thành công |
| | `COURSE_COMPLETED` | `enrollment.completed` | Có | - | Chúc mừng học viên hoàn thành 100% tiến độ khóa học |
| | `CERTIFICATE_ISSUED` | `enrollment.certificate.issued` | Có | Có | Cấp chứng chỉ điện tử kèm đường dẫn tải PDF |
| **Assessment Service** | `QUIZ_SUBMITTED` | `assessment.quiz.submitted` | Có | - | Báo kết quả chấm điểm bài trắc nghiệm cho học viên |
| **Community Service** | `QUESTION_CREATED` | `community.qa.question_created` | Có | - | Báo giảng viên/học viên có câu hỏi mới trong bài học |
| | `ANSWER_POSTED` | `community.qa.answer_posted` | Có | - | Báo tác giả câu hỏi có câu trả lời thảo luận mới |
| | `ANSWER_ACCEPTED` | `community.qa.answer_accepted` | Có | - | Báo tác giả câu trả lời rằng bài viết đã được chấp thuận |
| | `REVIEW_POSTED` | `community.review.posted` | Có | - | Báo giảng viên khóa học nhận được đánh giá mới |
| | `ANNOUNCEMENT_POSTED`| `community.announcement.broadcasted` | Có | Có | Phát tán thông báo toàn khóa từ giảng viên tới học viên |

---

## 7. Thiết kế Cơ sở Dữ liệu (Database Schema)

Dịch vụ sử dụng CSDL riêng biệt `notification_db` (Database-per-service), gồm 4 bảng do **Flyway** quản lý:

```
┌─────────────────────────────────┐          ┌─────────────────────────────────┐
│          notifications          │          │           email_logs            │
├─────────────────────────────────┤          ├─────────────────────────────────┤
│ notification_id (PK, UUID)      │          │ email_log_id (PK, UUID)         │
│ user_id (UUID)                  │          │ recipient_email                 │
│ type (VARCHAR)                  │          │ recipient_user_id (UUID)        │
│ title (VARCHAR)                 │          │ template_code (VARCHAR)         │
│ message (TEXT)                  │          │ subject                         │
│ data (JSONB)                    │          │ body_html (TEXT)                │
│ is_read (BOOLEAN)               │          │ status (PENDING/SENT..)         │
│ read_at (TIMESTAMP)             │          │ retry_count (INT)               │
│ is_deleted (BOOLEAN)            │          │ version (INT, @Version)         │
│ deleted_at (TIMESTAMP)          │          │ error_message (TEXT)            │
│ created_at (TIMESTAMP)          │          │ event_id (UUID)                 │
│ updated_at (TIMESTAMP)          │          │ sent_at (TIMESTAMP)             │
│                                 │          │ created_at (TIMESTAMP)          │
└─────────────────────────────────┘          └─────────────────────────────────┘
             
┌─────────────────────────────────┐          ┌─────────────────────────────────┐
│     notification_templates      │          │         consumed_events         │
├─────────────────────────────────┤          ├─────────────────────────────────┤
│ notification_template_id (PK)   │          │ consumed_event_id (PK, UUID)    │
│ code (VARCHAR, UNIQUE)          │          │ event_type (VARCHAR)            │
│ name (VARCHAR)                  │          │ producer (VARCHAR)              │
│ channel (IN_APP/EMAIL)          │          │ correlation_id (VARCHAR)        │
│ subject_template (VARCHAR)      │          │ consumed_at (TIMESTAMP)         │
│ body_template (TEXT)            │          └─────────────────────────────────┘
│ created_at (TIMESTAMP)          │
└─────────────────────────────────┘
```

* **`V1__init_schema.sql`:** Khởi tạo bảng, ràng buộc khóa chính và extension `pgcrypto`.
* **`V2__seed_templates.sql`:** Nạp sẵn 15 mẫu giao diện Thymeleaf (In-app & Email).
* **`V3__indexes.sql`:** Tạo composite index `idx_notifications_user_unread` (`user_id`, `is_read`, `is_deleted`) và `idx_email_logs_status_retry` (`status`, `retry_count`).
* **`V4__add_email_log_version_and_purge_indexes.sql`:** Bổ sung cột `version` (`@Version` optimistic locking) cho `email_logs` và partial index `idx_email_logs_failed_created` (`created_at WHERE status = 'FAILED'`).

---

## 8. Hướng dẫn Khởi chạy Nhanh (Quick Start)

### 8.1. Điều kiện Tiên quyết (Prerequisites)
1. **Java SDK 21** trở lên (khuyến nghị Eclipse Temurin 21).
2. **Apache Maven 3.9+**.
3. **Docker & Docker Compose** (để chạy hạ tầng từ repo `lms-infrastucture`).

### 8.2. Các bước Thực hiện

#### Bước 1: Khởi động các dịch vụ Hạ tầng từ `lms-infrastucture`
Đảm bảo các container PostgreSQL, Redis, RabbitMQ và Mailpit (hoặc SMTP mock) đã sẵn sàng hoạt động trong mạng chung:
```bash
cd ../lms-infrastucture
docker compose up -d postgres_notif redis rabbitmq mailpit
```

#### Bước 2: Cài đặt Thư viện Dùng chung `lms-common`
Build và nạp thư viện `lms-common` vào local maven repository của máy:
```bash
cd ../lms-common
mvn clean install -DskipTests
```

#### Bước 3: Cấu hình Môi trường cho `notification-service`
Quay lại thư mục `notification-service`, sao chép cấu hình từ file mẫu `.env.example`:
```bash
cd ../notification-service
cp .env.example .env
```
Điều chỉnh thông số kết nối nếu cần (mặc định đã tương thích với `lms-infrastucture`):
```dotenv
SERVER_PORT=8086
SPRING_PROFILES_ACTIVE=dev

# PostgreSQL
NOTIF_DB_URL=jdbc:postgresql://localhost:5432/notification_db
NOTIF_DB_USERNAME=notif_user
NOTIF_DB_PASSWORD=changeme

# Redis
REDIS_HOST=localhost
REDIS_PORT=6379

# RabbitMQ
RABBITMQ_HOST=localhost
RABBITMQ_PORT=5672
RABBITMQ_VHOST=/lms
RABBITMQ_USERNAME=lms
RABBITMQ_PASSWORD=changeme

# SMTP Mail (Mailpit test port 1025 hoặc máy chủ thật)
MAIL_HOST=localhost
MAIL_PORT=1025
MAIL_USERNAME=
MAIL_PASSWORD=
MAIL_FROM_ADDRESS=noreply@lms.com
```

#### Bước 4: Khởi chạy Dịch vụ
* **Cách 1: Chạy trực tiếp qua Maven Spring Boot**
  ```bash
  mvn spring-boot:run
  ```
* **Cách 2: Đóng gói JAR và thực thi**
  ```bash
  mvn clean package -DskipTests
  java -jar target/notification-service-0.0.1-SNAPSHOT.jar
  ```
* **Cách 3: Chạy bằng Docker Image**
  ```bash
  docker build -t lms/notification-service:latest .
  docker run -p 8086:8086 --env-file .env lms/notification-service:latest
  ```

#### Bước 5: Xác minh Dịch vụ Hoạt động
Truy cập endpoint Actuator Health để kiểm tra trạng thái các kết nối:
```bash
curl -X GET http://localhost:8086/actuator/health
```
Kết quả kỳ vọng:
```json
{
  "status": "UP",
  "components": {
    "db": { "status": "UP" },
    "redis": { "status": "UP" },
    "rabbit": { "status": "UP" },
    "mail": { "status": "UP" }
  }
}
```

---

## 9. Kiểm thử (Testing)

Dự án thiết lập kiểm thử tự động đa tầng:
```bash
# Chạy toàn bộ Unit Tests (không yêu cầu Docker)
mvn test

# Chạy Integration Tests (tự động khởi chạy Testcontainers)
mvn verify -Pintegration-test
```
* **Unit Tests (`src/test/.../service/`):** Kiểm thử quy tắc nghiệp vụ sở hữu thông báo (`BR-NOTIF-01`), logic xóa mềm (`BR-NOTIF-06`), xử lý lỗi render Thymeleaf.
* **Idempotency Tests (`src/test/.../messaging/`):** Giả lập RabbitMQ giao trùng lặp `eventId`, xác nhận `consumed_events` chặn thành công không gây trùng dữ liệu.
* **Integration Tests:** Dùng Testcontainers khởi chạy PostgreSQL, Redis và GreenMail SMTP giả lập để kiểm tra toàn bộ luồng từ nhận sự kiện đến gửi email.

---

## 10. Đóng góp & Quy tắc Mã nguồn (Guidelines)
1. **MVC Clean Architecture:** Tuân thủ phân tách giữa Controller, Service, Repository, Model, Messaging và Config. Không đặt logic database bên ngoài tầng Repository.
2. **Không gọi synchronous REST ra ngoài:** Tuân thủ tuyệt đối nguyên tắc ECST. Mọi dữ liệu cần thiết phải được nạp đầy đủ trong payload sự kiện RabbitMQ.
3. **Database Migration:** Không sửa đổi các file Flyway đã commit. Mọi thay đổi schema phải được bổ sung thông qua file migration mới (`V{n+1}__*.sql`).
