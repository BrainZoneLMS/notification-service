---
id: CB-06
type: codebase-architecture
title: Codebase Architecture — Notification Service
status: approved
version: 1.0
last_updated: 2026-11-13
relates_to: [DES-SRV-06, REQ-001, ADR-001, ADR-002, ADR-003, ADR-004, ADR-005, ADR-007, ADR-008, ADR-009, UC-COM-06]
---

# CB-06 — CODEBASE ARCHITECTURE: NOTIFICATION SERVICE

> Tài liệu này mô tả kiến trúc mã nguồn thực thi (implementation-level) của **Notification Service** (`notification-service`, port `8086`), hiện thực hóa đặc tả nghiệp vụ tại `02_SRS.md` (§3.6 `FR-NOTIF-xx`, Use Case `UC-COM-06`) và đặc tả thiết kế tại `DES-SRV-06_Notification_Service.md`.
>
> **Tích hợp Hệ sinh thái LMS:** Dịch vụ kết nối chặt chẽ với repository hạ tầng **`lms-infrastucture`** (cung cấp PostgreSQL 16, Redis 7, RabbitMQ 3.13, Mailpit/SMTP Server qua Docker Compose) và kế thừa thư viện dùng chung **`lms-common`** (cung cấp `EventEnvelope<T>`, bộ lọc danh tính `X-User-Id`, chuẩn lỗi RFC 7807 `ProblemDetails`). Nhờ đó, cấu trúc mã nguồn được tinh gọn tối đa theo **mô hình MVC chuẩn của Spring Boot**, loại bỏ các lớp bọc trừu tượng dư thừa.

---

## 1. Folder Structure

```
notification-service/
├── src/
│   ├── main/
│   │   ├── java/com/lms/notification/
│   │   │   ├── NotificationServiceApplication.java      # Entry point Spring Boot
│   │   │   │
│   │   │   ├── config/                                  # Cấu hình Spring & hạ tầng dịch vụ
│   │   │   │   ├── AsyncMailConfig.java                 # VirtualThreadTaskExecutor ("notif-mail-") per ADR-007
│   │   │   │   ├── RabbitMQConfig.java                  # Topic exchange lms.events, DLX, DLQ, bindings
│   │   │   │   ├── RedisConfig.java                     # Lettuce connection factory & RedisTemplate
│   │   │   │   ├── ThymeleafConfig.java                 # Template resolver cho email và in-app templates
│   │   │   │   ├── OpenApiConfig.java                   # Swagger / OpenAPI 3.0 (multi-server configuration)
│   │   │   │   └── JacksonConfig.java                   # Tolerant Reader (FAIL_ON_UNKNOWN_PROPERTIES=false) & JavaTimeModule
│   │   │   │
│   │   │   ├── controller/                              # [CONTROLLER] Tầng tiếp nhận HTTP REST API
│   │   │   │   ├── NotificationController.java          # /api/v1/notifications/** (list lazy load, unread-count, read, read-all)
│   │   │   │   ├── InternalEmailController.java         # /internal/notifications/email/otp (tiếp nhận gửi OTP từ Auth Service)
│   │   │   │   ├── NotificationMetricsController.java   # /internal/notifications/metrics (cho Gateway/Admin BFF)
│   │   │   │   └── advice/
│   │   │   │       └── GlobalExceptionHandler.java      # @RestControllerAdvice → RFC 7807 Problem Details (kèm 405 Method Not Allowed)
│   │   │   │
│   │   │   ├── service/                                 # [SERVICE] Tầng xử lý nghiệp vụ
│   │   │   │   ├── NotificationService.java             # interface: quản lý in-app notifications (UC-COM-06, lazy loading)
│   │   │   │   ├── EmailDispatchService.java            # interface: gửi mail bất đồng bộ (Virtual Threads), logging & retry
│   │   │   │   ├── TemplateRenderService.java           # interface: biên dịch động mẫu Thymeleaf (In-app & HTML Email)
│   │   │   │   ├── NotificationMetricsService.java      # interface: tổng hợp số liệu throughput in-app & email
│   │   │   │   ├── impl/                                # Hiện thực chi tiết
│   │   │   │   │   ├── NotificationServiceImpl.java
│   │   │   │   │   ├── EmailDispatchServiceImpl.java
│   │   │   │   │   ├── TemplateRenderServiceImpl.java
│   │   │   │   │   └── NotificationMetricsServiceImpl.java
│   │   │   │   └── worker/                              # Background Scheduled Tasks
│   │   │   │       └── EmailRetryWorker.java            # Quét batch 50 email FAILED (Optimistic Locking @Version)
│   │   │   │
│   │   │   ├── repository/                              # [REPOSITORY] Tầng truy xuất dữ liệu Spring Data JPA
│   │   │   │   ├── NotificationRepository.java          # Truy vấn phân trang Lazy loading thông báo in-app
│   │   │   │   ├── EmailLogRepository.java              # Ghi vết & lọc email lỗi để retry (@Version optimistic lock)
│   │   │   │   ├── NotificationTemplateRepository.java  # Quản lý mã template HTML / in-app
│   │   │   │   └── ConsumedEventRepository.java         # Chốt chặn Idempotent Consumer (Persistable<UUID>, immutable)
│   │   │   │
│   │   │   ├── model/                                   # [MODEL] Thực thể JPA, DTOs & Enums
│   │   │   │   ├── entity/                              # JPA Entities (@Entity)
│   │   │   │   │   ├── Notification.java                # Thông báo trong ứng dụng (In-app Notification Center, @SQLRestriction)
│   │   │   │   │   ├── EmailLog.java                    # Nhật ký gửi email giao dịch tự động (khóa version @Version)
│   │   │   │   │   ├── NotificationTemplate.java        # Danh mục mẫu thông báo / email Thymeleaf
│   │   │   │   │   └── ConsumedEvent.java               # Bảng chốt chặn Idempotency (Persistable<UUID>)
│   │   │   │   ├── dto/
│   │   │   │   │   ├── request/                         # NotificationFilterRequest, SendOtpEmailRequest
│   │   │   │   │   └── response/                        # NotificationResponse, UnreadCountResponse, MarkAllReadResponse, SendEmailResponse...
│   │   │   │   ├── enums/
│   │   │   │   │   ├── NotificationType.java            # SYSTEM, COURSE, ENROLLMENT, ASSESSMENT, COMMUNITY
│   │   │   │   │   ├── EmailStatus.java                 # PENDING, SENT, FAILED
│   │   │   │   │   └── TemplateChannel.java             # IN_APP, EMAIL
│   │   │   │   └── exception/                           # Exception nghiệp vụ đặc thù
│   │   │   │       ├── NotificationNotFoundException.java
│   │   │   │       ├── NotificationAccessDeniedException.java
│   │   │   │       ├── InvalidNotificationTypeException.java
│   │   │   │       ├── InvalidSortFieldException.java
│   │   │   │       ├── TemplateNotFoundException.java
│   │   │   │       ├── TemplateRenderException.java
│   │   │   │       └── EmailDispatchFailedException.java
│   │   │   │
│   │   │   ├── messaging/                               # Tầng RabbitMQ Event Listeners (Event-Driven Consumers)
│   │   │   │   ├── AuthEventListener.java               # auth.# (USER_REGISTERED, PASSWORD_RESET_REQUESTED)
│   │   │   │   ├── CourseEventListener.java             # course.moderation.#, course.content.updated
│   │   │   │   ├── EnrollmentEventListener.java         # enrollment.# (CREATED, COMPLETED, CERTIFICATE_ISSUED)
│   │   │   │   ├── AssessmentEventListener.java         # assessment.quiz.submitted
│   │   │   │   ├── CommunityEventListener.java          # community.# (QA, REVIEW, ANNOUNCEMENT)
│   │   │   │   ├── EventPayloadHelper.java              # Helper trích xuất an toàn & defensive copy payload
│   │   │   │   ├── NotificationEventConsumer.java       # Điều phối chung luồng consumer
│   │   │   │   └── IdempotencyHandler.java              # Handler kiểm tra & lưu consumed_events (ADR-001)
│   │   │   │
│   │   │   └── mapper/                                  # MapStruct: Entity <-> DTO
│   │   │       └── NotificationMapper.java
│   │   │
│   │   └── resources/
│   │       ├── application.yml                          # Cấu hình mặc định, đọc biến từ .env
│   │       ├── application-dev.yml                      # Cấu hình môi trường dev
│   │       ├── application-docker.yml                   # Cấu hình môi trường Docker network
│   │       ├── application-prod.yml                     # Cấu hình môi trường production
│   │       ├── db/migration/                            # Flyway SQL migrations
│   │       │   ├── V1__init_schema.sql                  # Tạo 4 bảng chính & extension pgcrypto
│   │       │   ├── V2__seed_templates.sql               # Seed danh mục 15 templates mẫu
│   │       │   ├── V3__indexes.sql                      # Chỉ mục tối ưu truy vấn & partial index
│   │       │   └── V4__add_email_log_version_and_purge_indexes.sql # Bổ sung version (@Version) & idx_email_logs_failed_created
│   │       ├── templates/email/                         # Thymeleaf HTML Templates cho 15 sự kiện
│   │       │   ├── user-registered.html
│   │       │   ├── password-reset.html
│   │       │   ├── course-approved.html
│   │       │   ├── course-rejected.html
│   │       │   ├── course-suspended.html
│   │       │   ├── enrollment-confirm.html
│   │       │   ├── certificate-issued.html
│   │       │   └── announcement.html
│   │       └── logback-spring.xml                       # JSON structured logs + correlationId
│   │
│   └── test/
│       └── java/com/lms/notification/
│           ├── config/                                  # Unit tests cấu hình (Bean wiring)
│           │   └── ConfigWiringTest.java
│           ├── controller/                              # MockMvc Controller tests
│           │   ├── NotificationControllerTest.java
│           │   └── InternalEmailControllerTest.java
│           ├── service/                                 # JUnit 5 + Mockito Unit tests (không load Spring context)
│           │   ├── NotificationServiceImplTest.java
│           │   ├── TemplateRenderServiceImplTest.java
│           │   └── EmailDispatchServiceImplTest.java
│           └── messaging/                               # Test Consumer, Idempotency & Concurrency
│               ├── AuthEventListenerTest.java
│               ├── EventPayloadImmutabilityTest.java
│               ├── IdempotencyHandlerTest.java
│               └── NotificationEventConsumerConcurrencyTest.java
│
├── Dockerfile                                           # Multi-stage build (Temurin Java 21)
├── .env.example                                         # File mẫu biến môi trường
├── pom.xml                                              # Quản lý dependencies Maven
└── README.md
```

**Nhiệm vụ từng tầng theo mô hình MVC:**

| Tầng / Package | Vai trò | Quy tắc phụ thuộc |
| :--- | :--- | :--- |
| `controller` | Tiếp nhận HTTP REST request (`/api/v1/notifications/**`, `/internal/**`), validate tham số phân trang/lọc, trích xuất danh tính từ header Gateway (`X-User-Id`), bắt lỗi tập trung (`GlobalExceptionHandler`) | Chỉ gọi `service` |
| `service` | Điều phối use case quản lý hộp thư (`UC-COM-06`), xử lý render template Thymeleaf, phân phối email bất đồng bộ qua Virtual Threads và quản lý transactional boundary (`@Transactional`) | Gọi `repository`, `model`, `config` |
| `repository` | Truy xuất dữ liệu CSDL qua Spring Data JPA (`NotificationRepository`, `EmailLogRepository`, `NotificationTemplateRepository`, `ConsumedEventRepository`) | Thao tác trên `model.entity` |
| `model` | Chứa Entity JPA (`entity/`), Data Transfer Objects (`dto/request/`, `dto/response/`), Enums trạng thái (`enums/`) và Exception nghiệp vụ (`exception/`) | Độc lập, được sử dụng bởi các tầng khác |
| `messaging` | Lắng nghe 15 Domain Events từ RabbitMQ (`lms.events`), kiểm tra khử trùng lặp Idempotency (`IdempotencyHandler`), chuyển tiếp sang `service` | Gọi `service`, `repository`, `model` |
| `config` | Cấu hình kỹ thuật nền tảng: RabbitMQ exchange/queue/DLX, Redis cache, Java 21 Virtual Threads Mail, Thymeleaf template resolvers, Jackson tolerant reader, OpenApi | Độc lập, cấu hình cho toàn app |
| `mapper` | MapStruct ánh xạ Entity <-> DTO hiệu năng cao tại compile-time | Ánh xạ giữa `model.entity` và `model.dto` |

---

## 2. Request / Response Flow

### 2.1. Sơ đồ tổng quan từ UI/UX hoặc Service khác đến Database, Redis, RabbitMQ & SMTP

UI/UX không truy cập trực tiếp vào database. Mọi request quản lý thông báo in-app đều đi qua API Gateway đối với public API (`/api/v1/notifications/**`), hoặc đi qua mạng nội bộ tới Internal Controller đối với BFF/service khác (`/internal/notifications/metrics`, `/internal/notifications/email/otp`). 

Đồng thời, **Notification Service** là điểm cuối thuần túy (Pure Leaf Consumer) lắng nghe 15 Domain Events phát tán từ 5 service nguồn (Auth, Course, Enrollment, Assessment, Community) thông qua RabbitMQ Topic Exchange `lms.events`. Dịch vụ này **không phát hành Domain Event ra ngoài** và **không gọi OpenFeign đồng bộ ngược lại các Domain Services** (tuân thủ 100% nguyên tắc Event-Carried State Transfer - ECST).

```mermaid
flowchart TD
  UI["Web / Mobile UI/UX"] -->|HTTPS /api/v1/notifications/**| GW["API Gateway (:8080)"]
  OTHER["Auth Service / Admin BFF / Services khác"] -->|HTTP /internal/**| INTERNAL["Internal Controllers\n(NotificationMetricsController, InternalEmailController)"]

  GW -->|Forward: X-User-Id, X-User-Roles, X-Correlation-Id| PUBLIC["Public Controller\n(NotificationController)"]

  PUBLIC --> NOTIF_SVC["In-App Notification Service\n(NotificationServiceImpl)"]
  INTERNAL --> METRIC_SVC["Notification Metrics Service\n(NotificationMetricsServiceImpl)"]
  INTERNAL --> EMAIL_SVC["Email Dispatch Service\n(EmailDispatchServiceImpl)"]

  NOTIF_SVC --> REDIS_CACHE[("Redis 7: notification:unread:{userId}")]
  NOTIF_SVC --> DOMAIN["Domain Entities & Invariants\n(Notification, BR-NOTIF-01..06)"]
  METRIC_SVC --> DOMAIN
  EMAIL_SVC --> DOMAIN

  DOMAIN --> REPO["Spring Data JPA Repositories"]
  REPO --> DB[("PostgreSQL: notification_db")]

  subgraph AsyncConsumer ["Asynchronous Domain Event Processing"]
    MQ_SRC["5 Core Services\n(Auth, Course, Enroll, Assess, Comm)"] -->|Publish JSON Envelope| EX["RabbitMQ: lms.events"]
    EX -->|Binding keys: auth.#, course.#, ...| QUEUE["Queue: notification.events.queue"]
    QUEUE --> LISTENERS["RabbitMQ Event Listeners\n(Auth, Course, Enroll, Assess, Comm)"]
    
    LISTENERS --> IDEMPOTENT{"Check Idempotency\nconsumed_events (consumed_event_id)"}
    IDEMPOTENT -->|Already Processed| ACK_EARLY["Auto ACK\n(Skip Duplicates)"]
    IDEMPOTENT -->|New Event| TPL["Template Engine\n(Thymeleaf Dynamic Rendering)"]
    
    TPL --> TX["Atomic Transaction\n(notifications + consumed_events + email_logs)"]
    TX --> REPO
    TX -.->|Invalidate Cache| REDIS_CACHE
    
    TX --> ASYNC_MAIL["Virtual Threads Task Executor\n(VirtualThreadTaskExecutor ADR-007)"]
    ASYNC_MAIL --> SMTP_CLIENT["SMTP Client\n(JavaMailSender TLS 587/465)"]
    SMTP_CLIENT --> SMTP_SERVER[("External SMTP Server\nGmail / Mailgun / AWS SES")]
    SMTP_SERVER -.->|Result SENT / FAILED| REPO
    
    LISTENERS -.->|Retry Exceeded 3 times| DLX["DLX: lms.events.dlx\nDLQ: lms.events.dlq"]
  end

  PUBLIC -.->|JSON 2xx / RFC 7807| GW
  GW -.->|Response| UI
  INTERNAL -.->|JSON 2xx / RFC 7807| OTHER
```

**Ý nghĩa các đường đi:**

1. **UI/UX → Gateway → Public Controller:** Client gửi request tới Gateway; Gateway xác thực JWT ở edge, forward identity headers (`X-User-Id`, `X-User-Roles`, `X-Correlation-Id`) vào `NotificationController`.
2. **Notification Service → Redis Cache:** `NotificationServiceImpl` áp dụng Cache-Aside: tra cứu Redis `notification:unread:{userId}` cho badge icon. Nếu cache miss, đếm từ PostgreSQL và nạp lại Redis với TTL 1 giờ. Khi có thay đổi (đọc thông báo, đọc tất cả, thông báo mới), khóa cache bị vô hiệu hóa hoặc gán lại tương ứng.
3. **Core Services → RabbitMQ → Event Listeners:** 5 Microservices xuất bản Domain Events mang đủ dữ liệu hiển thị (ECST). Listener tiếp nhận thông điệp, kiểm tra `consumed_events` chống trùng lặp.
4. **Template Engine → Database Atomic Commit:** Listener lấy template từ `notification_templates`, nạp payload vào Thymeleaf để sinh tiêu đề/nội dung in-app và HTML email. CSDL thực hiện ghi nguyên tử 3 bảng: `notifications` (chưa đọc), `consumed_events` (chốt chặn idempotency) và `email_logs` (`PENDING`).
5. **Virtual Threads → SMTP Dispatcher:** Tác vụ gửi email được bàn giao cho `mailTaskExecutor` chạy trên Java 21 Virtual Threads, kết nối SMTP máy chủ ngoại vi qua TLS mà không bao giờ chặn luồng xử lý RabbitMQ Listener hay API người dùng.
6. **Dead-Letter Handling:** Khi gặp lỗi hệ thống nghiêm trọng kéo dài (Postgres ngắt kết nối, lỗi parse JSON), thông điệp tự động kích hoạt cơ chế thử lại 3 lần (Exponential Backoff $1\text{s} \rightarrow 2\text{s} \rightarrow 4\text{s}$), sau đó đẩy vào `lms.events.dlq` để đội ngũ vận hành kiểm tra và re-drive.

---

### 2.2. Luồng Tuần tự Chi tiết (Sequence Diagrams)

#### Sơ đồ 1: Luồng Tiêu thụ Sự kiện Bất đồng bộ & Phân phối Thông báo / Email

```mermaid
sequenceDiagram
  autonumber
  actor PUB as Publisher Service (Enrollment Service)
  participant MQ as RabbitMQ (lms.events)
  participant Q as Queue (notification.events.queue)
  participant LIS as EnrollmentEventListener
  participant DB as PostgreSQL (notification_db)
  participant REDIS as Redis (notification:unread:{userId})
  participant TPL as TemplateRenderService
  participant MAIL as EmailDispatchService (Virtual Thread)
  participant SMTP as External SMTP Server

  PUB->>MQ: Publish CERTIFICATE_ISSUED (JSON Envelope 7 trường ADR-001)
  MQ->>Q: Route by "enrollment.certificate.issued"
  Q->>LIS: Deliver Message Payload
  
  Note over LIS,DB: Bước 1: Kiểm tra tính Idempotency (BR-NOTIF-02)
  LIS->>DB: SELECT 1 FROM consumed_events WHERE consumed_event_id = :eventId
  alt Bản ghi đã tồn tại (Re-delivery do mạng)
    DB-->>LIS: Exists
    LIS->>Q: Basic ACK (bỏ qua an toàn)
  else Bản ghi chưa tồn tại
    DB-->>LIS: Not Found
    
    Note over LIS,TPL: Bước 2: Dựng nội dung đa kênh qua Thymeleaf
    LIS->>DB: SELECT * FROM notification_templates WHERE code IN ('CERTIFICATE_ISSUED_INAPP', 'CERTIFICATE_ISSUED_EMAIL')
    DB-->>LIS: Templates
    LIS->>TPL: render("CERTIFICATE_ISSUED_INAPP", payload)
    TPL-->>LIS: Rendered In-App Text
    LIS->>TPL: render("CERTIFICATE_ISSUED_EMAIL", payload)
    TPL-->>LIS: Rendered HTML Email Body
    
    Note over LIS,DB: Bước 3: Ghi dữ liệu nguyên tử trong 1 Transaction
    critical @Transactional
      LIS->>DB: INSERT INTO notifications (user_id, type='ENROLLMENT', title, message, data, is_read=false)
      LIS->>DB: INSERT INTO consumed_events (consumed_event_id, event_type, producer, correlation_id)
      LIS->>DB: INSERT INTO email_logs (recipient_email, subject, body_html, status='PENDING')
    end
    
    Note over LIS,REDIS: Bước 4: Xóa Cache Số lượng Chưa đọc
    LIS->>REDIS: DEL notification:unread:{studentId}
    
    Note over LIS,MAIL: Bước 5: Bàn giao gửi mail cho Virtual Thread (BR-NOTIF-04)
    LIS-)MAIL: dispatchEmailAsync(emailLogId, recipientEmail, subject, bodyHtml)
    LIS->>Q: Basic ACK (Xác nhận xử lý thành công)
    
    Note over MAIL,SMTP: Bước 6: Phát tán SMTP ngoại vi độc lập
    MAIL->>SMTP: Send MimeMessage (HTML, UTF-8, TLS 587)
    alt Gửi SMTP Thành công
      SMTP-->>MAIL: 250 OK
      MAIL->>DB: UPDATE email_logs SET status = 'SENT', sent_at = CURRENT_TIMESTAMP WHERE email_log_id = :id
    else Gửi SMTP Thất bại (Lỗi mạng / Quota)
      SMTP-->>MAIL: Exception / Timeout
      MAIL->>DB: UPDATE email_logs SET status = 'FAILED', retry_count = retry_count + 1, error_message = :err WHERE email_log_id = :id
    end
  end
```

#### Sơ đồ 2: Luồng Người dùng Quản lý Hộp thư Thông báo Trong Ứng dụng (UC-COM-06)

```mermaid
sequenceDiagram
  autonumber
  actor C as Client (Web SPA / Mobile App)
  participant GW as API Gateway (:8080)
  participant NOTIF as NotificationController (:8086)
  participant SVC as NotificationServiceImpl
  participant REDIS as Redis Cache
  participant DB as PostgreSQL (notification_db)

  Note over C,NOTIF: Luồng 1: Lấy số lượng chưa đọc (Badge Icon)
  C->>GW: GET /api/v1/notifications/unread-count (Bearer JWT)
  GW->>NOTIF: Forward + X-User-Id: {userId}
  NOTIF->>SVC: getUnreadCount(userId)
  SVC->>REDIS: GET notification:unread:{userId}
  alt Cache Hit (< 1ms)
    REDIS-->>SVC: unreadCount = 3
  else Cache Miss
    SVC->>DB: SELECT COUNT(*) FROM notifications WHERE user_id = :userId AND is_read = false AND is_deleted = false
    DB-->>SVC: count = 3
    SVC->>REDIS: SETEX notification:unread:{userId} 3600 3
  end
  SVC-->>NOTIF: 3
  NOTIF-->>GW: 200 OK {"data": {"unreadCount": 3}}
  GW-->>C: 200 OK {"data": {"unreadCount": 3}}

  Note over C,NOTIF: Luồng 2: Đánh dấu một thông báo đã đọc
  C->>GW: PATCH /api/v1/notifications/{id}/read
  GW->>NOTIF: Forward + X-User-Id: {userId}
  NOTIF->>SVC: markAsRead(id, userId)
  SVC->>DB: SELECT * FROM notifications WHERE notification_id = :id AND is_deleted = false
  alt Không tìm thấy bản ghi
    DB-->>SVC: null
    SVC-->>NOTIF: throw NotificationNotFoundException
    NOTIF-->>GW: 404 Problem Details (RFC 7807)
  else Thuộc về người khác (notification.userId != currentUserId)
    SVC-->>NOTIF: throw NotificationAccessDeniedException (BR-NOTIF-01)
    NOTIF-->>GW: 403 Problem Details (RFC 7807)
  else Hợp lệ
    SVC->>DB: UPDATE notifications SET is_read = true, read_at = CURRENT_TIMESTAMP WHERE notification_id = :id
    SVC->>REDIS: DEL notification:unread:{userId}
    SVC-->>NOTIF: NotificationResponse
    NOTIF-->>GW: 200 OK {"data": {...}}
    GW-->>C: 200 OK {"data": {...}}
  end
```

---

## 3. API Contract

Chuẩn response bao bọc: thành công `{ "data": {...} }` hoặc `{ "data": [...], "pagination": {...} }`; lỗi theo RFC 7807 `application/problem+json`.

### 3.1. Public REST APIs (`/api/v1/notifications/**`)

| Endpoint | Method | Request Query / Body | Response (2xx) | Status | Error Response |
| :--- | :--- | :--- | :--- | :---: | :--- |
| `/api/v1/notifications` | GET | Query: `page,size,isRead,type,sort` (Allowlist: `createdAt,updatedAt,isRead,readAt,type`) | `{data:[NotificationResponse], pagination:{..., last: true/false}}` | `200` | `400 INVALID_NOTIFICATION_TYPE`, `400 INVALID_SORT_FIELD` |
| `/api/v1/notifications/unread-count` | GET | — (Header `X-User-Id`) | `{data: {unreadCount: 5}}` | `200` | `401 TOKEN_INVALID` |
| `/api/v1/notifications/{id}/read` | PATCH | Path: `id` (UUID) | `{data: {id, isRead: true, readAt, updatedAt}}` | `200` | `404 NOTIFICATION_NOT_FOUND`, `403 NOTIFICATION_ACCESS_DENIED` |
| `/api/v1/notifications/read-all` | PATCH | — (Header `X-User-Id`) | `{data: {updatedCount: 5, markedAt}}` | `200` | `401 TOKEN_INVALID` |

> [!NOTE]
> Endpoint `DELETE /api/v1/notifications/{id}` đã bị loại bỏ theo chính sách lưu trữ bất biến (`BR-NOTIF-06`). Bất kỳ yêu cầu HTTP DELETE nào sẽ bị từ chối với HTTP 405 Method Not Allowed (`INVALID_REQUEST`).

### 3.2. Internal REST APIs (`/internal/**`, không public, chỉ Gateway/BFF/Service nội bộ gọi)

| Endpoint | Method | Request Body | Response | Timeout/Fallback |
| :--- | :--- | :--- | :--- | :--- |
| `/internal/notifications/email/otp` | POST | JSON: `SendOtpEmailRequest` (`email, otp, type, expiresInMinutes`) | `{data: {emailLogId, recipientEmail, status: "PENDING", sentAt}}` | 3s; Async Virtual Thread |
| `/internal/notifications/metrics` | GET | — | `{data: {totalInAppSent, totalEmailSent, emailSuccessRate, unreadRate, asOf}}` | 2s; BFF trả cache gần nhất khi lỗi |
| `/actuator/health` | GET | — | `{status: "UP", components: {db: {...}, redis: {...}, rabbit: {...}, mail: {...}}}` | 1s |
| `/actuator/prometheus` | GET | — | Metrics Prometheus format (jvm, rabbitmq consumer lag, mail dispatch latency) | Không expose qua Gateway |

### 3.3. Quy ước mã HTTP Status

| Status | Ý nghĩa trong service này |
| :---: | :--- |
| `200` | Thao tác truy vấn hoặc cập nhật trạng thái thông báo thành công |
| `204` | Xử lý thành công không kèm body nội dung |
| `400` | Tham số lọc danh mục `type` hoặc trường sắp xếp `sort` không hợp lệ (`INVALID_SORT_FIELD`) |
| `401` | Chưa xác thực danh tính hoặc thiếu header danh tính từ Gateway |
| `403` | Cố ý truy cập hoặc thao tác trên thông báo thuộc tài khoản người khác (`NOTIFICATION_ACCESS_DENIED`) |
| `404` | Không tìm thấy thông báo hoặc bản ghi đã bị ẩn |
| `405` | Phương thức HTTP không được hỗ trợ (ví dụ: client gửi lệnh `DELETE /api/v1/notifications/{id}`) |
| `500` | Lỗi máy chủ nội bộ hoặc lỗi biên dịch template Thymeleaf (`TEMPLATE_RENDER_ERROR`) |
| `502` | Máy chủ SMTP ngoại vi từ chối kết nối hoặc lỗi đường truyền mạng |
| `503` | CSDL PostgreSQL hoặc Redis không sẵn sàng |

### 3.4. Cấu trúc Error Response (RFC 7807)

```json
{
  "type": "https://api.lms.com/errors/notification-access-denied",
  "title": "Access Denied",
  "status": 403,
  "detail": "Bạn không có quyền thao tác trên thông báo này do không thuộc quyền sở hữu của bạn.",
  "instance": "/api/v1/notifications/7c9e6679-7425-40de-944b-e07fc1f90ae7/read",
  "code": "NOTIFICATION_ACCESS_DENIED",
  "timestamp": "2026-09-25T14:30:00Z",
  "correlationId": "c9d8e7f6-a5b4-3c2d-1e0f-9a8b7c6d5e4f",
  "invalidParams": []
}
```

Danh mục đầy đủ các mã lỗi (`NOTIFICATION_NOT_FOUND`, `NOTIFICATION_ACCESS_DENIED`, `INVALID_NOTIFICATION_TYPE`, `TEMPLATE_NOT_FOUND`, `TEMPLATE_RENDER_ERROR`, `EMAIL_DISPATCH_FAILED`, `INTERNAL_SERVER_ERROR`) xem `DES-SRV-06_Notification_Service.md` §7.3 — được hiện thực 1-1 thành `enum ErrorCode` + exception tương ứng trong `model/exception/`, xử lý tập trung tại `GlobalExceptionHandler`.

---

## 4. Database

### 4.1. Database Engine & Principles

* **Engine:** PostgreSQL 16, database `notification_db`, container `postgres_notif:5432` trên network `lms-data-net`.
* **Nguyên tắc:** Database-per-service — tuyệt đối không tạo Foreign Key vật lý ra ngoài `notification_db`. Các trường liên service (`user_id`, `recipient_user_id`, `event_id`) là logical reference.

### 4.2. Tables (tóm tắt — schema chi tiết xem `DES-SRV-06_Notification_Service.md` §3.2)

| Bảng | Vai trò | Ghi chú thực thi |
| :--- | :--- | :--- |
| `notifications` | Lưu trữ thông báo trong ứng dụng cá nhân (In-app Notification Center) | `user_id` logical reference; lưu trữ bất biến phục vụ lazy loading; duy trì `is_deleted` tương thích ngược; `data` kiểu `JSONB` |
| `email_logs` | Lưu nhật ký gửi email giao dịch, hỗ trợ kiểm toán và cơ chế retry batch | Khóa phiên bản `version` (`@Version` optimistic lock); `status` kiểu varchar (`PENDING`, `SENT`, `FAILED`); `retry_count >= 0` |
| `notification_templates` | Quản lý mẫu nội dung đa kênh (In-app text & Thymeleaf HTML Email) | `code` unique (e.g. `CERTIFICATE_ISSUED_EMAIL`); `channel` (`IN_APP`, `EMAIL`) |
| `consumed_events` | Bảng chốt chặn Idempotent Consumer (ADR-001) | PK `consumed_event_id` UUID; hiện thực `Persistable<UUID>` (`isNew=true`); lưu vết `event_type`, `producer`, `correlation_id` |

### 4.3. Schema (Entity JPA tương ứng `model/entity/`)

* Mỗi bảng ↔ 1 class `@Entity` cùng tên (PascalCase, số ít) với khóa chính tuân thủ quy ước `<tên bảng_id>`:
  * `notifications` → `Notification` (PK `notification_id` / `notificationId`)
  * `email_logs` → `EmailLog` (PK `email_log_id` / `emailLogId`, `@Version private Integer version`)
  * `notification_templates` → `NotificationTemplate` (PK `notification_template_id` / `notificationTemplateId`)
  * `consumed_events` → `ConsumedEvent` (PK `consumed_event_id` / `consumedEventId`, implements `Persistable<UUID>`)
* `NotificationType`, `EmailStatus`, `TemplateChannel` ánh xạ bằng `@Enumerated(EnumType.STRING)` — không dùng ordinal.
* Cột `data` trong `Notification` được map kiểu JSONB bằng `@JdbcTypeCode(SqlTypes.JSON)` của Hibernate 6+.
* Lọc bản ghi hợp lệ trong `Notification`:
  ```java
  @SQLRestriction("is_deleted = false")
  public class Notification { ... }
  ```
* Bảng `consumed_events` là **immutable** ở tầng Repository: chỉ hỗ trợ `save()` và `existsById()` / `findById()`, không expose `update()` / `delete()`.

### 4.4. Migration / Seed (Flyway, `src/main/resources/db/migration/`)

| File | Nội dung |
| :--- | :--- |
| `V1__init_schema.sql` | `CREATE TABLE` cho 4 bảng (`notifications`, `email_logs`, `notification_templates`, `consumed_events`), extension `pgcrypto` cho hàm `gen_random_uuid()` |
| `V2__seed_templates.sql` | `INSERT` danh mục 15 templates mẫu cho in-app và email tương ứng với 15 Domain Events của hệ thống (§6.2) |
| `V3__indexes.sql` | Tạo 7 chỉ mục tối ưu hiệu năng: composite index `idx_notifications_user_unread`, `idx_notifications_user_created`, `idx_email_logs_status_retry`, partial indexes... |
| `V4__add_email_log_version_and_purge_indexes.sql` | Bổ sung cột `version INTEGER NOT NULL DEFAULT 0` cho `email_logs` (`@Version`) và partial index `idx_email_logs_failed_created` (`created_at` với điều kiện `WHERE status = 'FAILED'`) |

Flyway chạy tự động khi service khởi động (`spring.flyway.enabled=true`); mọi thay đổi schema bắt buộc tạo migration mới `V{n+1}__*.sql`.

---

## 5. Design Patterns

| Pattern | Dùng ở đâu | Tại sao dùng |
| :--- | :--- | :--- |
| **MVC Layered Architecture** (controller / service / repository / model / messaging) | Toàn bộ cấu trúc thư mục §1 | Phân tách rạch ròi theo mô hình MVC tinh gọn của Spring Boot, loại bỏ boilerplate phức tạp nhờ kết hợp cùng `lms-infrastucture` và `lms-common` |
| **Idempotent Consumer Pattern** | `messaging/IdempotencyHandler.java` kết hợp bảng `consumed_events` | Triệt tiêu hoàn toàn nguy cơ tạo trùng thông báo hoặc gửi lặp email khi RabbitMQ giao nhận lại thông điệp (At-Least-Once Delivery) theo `ADR-001` |
| **Event-Carried State Transfer (ECST)** | `messaging/*EventListener.java` kết hợp `EventEnvelope<T>` từ `lms-common` | Nhận trọn vẹn dữ liệu hiển thị từ payload event; loại bỏ 100% các lời gọi OpenFeign đồng bộ ngược lại các Domain Services, triệt tiêu lỗi tầng (Cascading Failures) |
| **Asynchronous Worker with Virtual Threads** | `service/impl/EmailDispatchServiceImpl.java` kết hợp `config/AsyncMailConfig.java` (`ADR-007`) | Xử lý I/O-bound chậm của giao thức SMTP (500–3000ms) trên hàng nghìn luồng ảo siêu nhẹ mà không làm nghẽn Platform Thread Pool hay chặn luồng RabbitMQ Consumer |
| **Optimistic Locking Pattern** | `model/entity/EmailLog.java` (`@Version`), `EmailRetryWorker` | Ngăn chặn race condition giữa nhiều instances worker khi quét batch và gửi lại email thất bại đồng thời |
| **Infinite Scroll / Lazy Loading Pattern** | `controller/NotificationController.java`, `service/impl/NotificationServiceImpl.java` | Tối ưu trải nghiệm hộp thư in-app, trả về `PageResponse` với thuộc tính `last: true/false`, không cần tính toán trang truyền thống |
| **Cache-Aside & Cache Invalidation Pattern** | `service/impl/NotificationServiceImpl.java` kết hợp `config/RedisConfig.java` | Giảm tải 99% lệnh `COUNT(*)` đắt đỏ vào PostgreSQL cho Badge Icon; tự động vô hiệu hóa cache (`DEL`) khi có biến động thông báo |
| **Template Method / Strategy Pattern** | `service/impl/TemplateRenderServiceImpl.java` kết hợp `config/ThymeleafConfig.java` | Cho phép biên dịch linh hoạt giữa kênh văn bản In-app và kênh HTML Email phong phú từ cùng một nguồn ngữ cảnh sự kiện |
| **Dead-Letter Queue (DLQ / DLX)** | `config/RabbitMQConfig.java` (`lms.events.dlx`, `lms.events.dlq`) | Cách ly thông điệp lỗi (poison messages) sau 3 lần retry có Exponential Backoff, ngăn chặn tình trạng tắc nghẽn queue chính |
| **Fault Isolation Pattern** | Tách rời luồng ghi CSDL In-app và luồng gửi Email ngoại vi | Lỗi máy chủ SMTP ngoại vi không bao giờ làm rollback thông báo In-app trong CSDL (`BR-NOTIF-04`) |
| **Centralized Exception Handling (`@RestControllerAdvice`)** | `controller/advice/GlobalExceptionHandler.java` | Ánh xạ chuẩn hóa toàn bộ lỗi hệ thống và lỗi nghiệp vụ sang chuẩn RFC 7807 `application/problem+json` theo `ADR-009` (bao gồm xử lý HTTP 405 Method Not Allowed) |
| **Repository Pattern & DTO Pattern** | `repository/*`, `model/dto/*`, `mapper/NotificationMapper.java` (MapStruct) | Giấu chi tiết truy vấn CSDL; không để lộ cấu trúc bảng ra API contract |

---

## 6. Docker

### 6.1. Dockerfile (multi-stage build)

```dockerfile
# ---- Stage 1: Build ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -B
COPY src ./src
RUN mvn clean package -DskipTests -B

# ---- Stage 2: Runtime ----
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S spring && adduser -S spring -G spring
COPY --from=build /app/target/notification-service-*.jar app.jar
USER spring:spring
EXPOSE 8086
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
  CMD wget -qO- http://localhost:8086/actuator/health | grep -q '"status":"UP"' || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
```

### 6.2. docker-compose.yml (đoạn khai báo `notification-service`, hợp nhất với `lms-infrastructure`)

```yaml
services:
  notification-service:
    build:
      context: ./notification-service
      dockerfile: Dockerfile
    container_name: notification-service
    env_file:
      - ./notification-service/.env
    expose:
      - "8086"
    depends_on:
      postgres_notif:
        condition: service_healthy
      redis:
        condition: service_healthy
      rabbitmq:
        condition: service_healthy
    networks:
      - lms-app-net
      - lms-data-net
    restart: unless-stopped

  postgres_notif:
    image: postgres:16-alpine
    container_name: postgres_notif
    environment:
      POSTGRES_DB: notification_db
      POSTGRES_USER: ${NOTIF_DB_USERNAME}
      POSTGRES_PASSWORD: ${NOTIF_DB_PASSWORD}
    volumes:
      - notif_db_data:/var/lib/postgresql/data
    networks:
      - lms-data-net
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U ${NOTIF_DB_USERNAME} -d notification_db"]
      interval: 10s
      timeout: 5s
      retries: 5

volumes:
  notif_db_data:

networks:
  lms-app-net:
    driver: bridge
  lms-data-net:
    driver: bridge
```

### 6.3. Service container / Database container

* **`notification-service` container:** chạy JAR Spring Boot, expose port `8086` chỉ trong `lms-app-net` nội bộ (không mở port ra Internet trực tiếp — chỉ API Gateway `:8080` được public).
* **`postgres_notif` container:** PostgreSQL 16 riêng cho `notification_db`, tách biệt hoàn toàn với 5 CSDL khác của các service còn lại (đúng nguyên tắc database-per-service và Zero-Trust network theo `ADR-008`).
* **`redis`, `rabbitmq`:** kết nối dùng chung hạ tầng đã khai báo tại `lms-infrastructure`.

### 6.4. Network / Volume / Environment

* **Network:** `lms-app-net` (Gateway ↔ notification-service ↔ Redis/RabbitMQ), `lms-data-net` (notification-service ↔ postgres_notif) — theo layout 3-tier network của `ADR-008`.
* **Volume:** `notif_db_data` (named volume) đảm bảo dữ liệu Postgres không mất khi container restart.
* **Environment:** nạp qua `env_file: ./notification-service/.env` (chỉ commit `.env.example`, không commit secret thật).

---

## 7. Configuration

### 7.1. `.env` (mẫu `.env.example`, không commit giá trị thật)

```dotenv
# Server
SERVER_PORT=8086
SPRING_PROFILES_ACTIVE=docker

# Database PostgreSQL
NOTIF_DB_URL=jdbc:postgresql://postgres_notif:5432/notification_db
NOTIF_DB_USERNAME=notif_user
NOTIF_DB_PASSWORD=changeme

# Redis Cache
REDIS_HOST=redis
REDIS_PORT=6379
REDIS_PASSWORD=

# RabbitMQ
RABBITMQ_HOST=rabbitmq
RABBITMQ_PORT=5672
RABBITMQ_VHOST=/lms
RABBITMQ_USERNAME=lms
RABBITMQ_PASSWORD=changeme
RABBITMQ_EXCHANGE=lms.events
RABBITMQ_QUEUE=notification.events.queue
RABBITMQ_DLX=lms.events.dlx
RABBITMQ_DLQ=lms.events.dlq

# Mail Server (SMTP)
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=notifications@lms.com
MAIL_PASSWORD=app-specific-password
MAIL_PROPERTIES_MAIL_SMTP_AUTH=true
MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE=true
MAIL_FROM_ADDRESS=noreply@lms.com
MAIL_FROM_NAME="LMS Platform"

# Virtual Threads
SPRING_THREADS_VIRTUAL_ENABLED=true
```

### 7.2. Environment variables (nhóm theo mục đích)

| Nhóm | Biến chính | Dùng ở |
| :--- | :--- | :--- |
| Server | `SERVER_PORT`, `SPRING_PROFILES_ACTIVE`, `SPRING_THREADS_VIRTUAL_ENABLED` | `application.yml` |
| Database | `NOTIF_DB_URL`, `NOTIF_DB_USERNAME`, `NOTIF_DB_PASSWORD` | `spring.datasource.*` |
| Redis | `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | `RedisConfig`, `RedisUnreadCountCacheService` |
| RabbitMQ | `RABBITMQ_HOST/PORT/VHOST/USERNAME/PASSWORD/EXCHANGE/QUEUE/DLX/DLQ` | `RabbitMQConfig`, Event Listeners |
| Mail SMTP | `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM_ADDRESS` | `SmtpMailSenderService`, `JavaMailSender` |

### 7.3. Config management

* **Nguồn cấu hình:** `application.yml` (mặc định) + `application-{profile}.yml` (`dev`/`docker`/`prod`) + biến môi trường `.env` (ưu tiên cao nhất, ghi đè YAML) — theo cơ chế Spring Boot Externalized Configuration.
* **Secret:** Mật khẩu SMTP, mật khẩu DB/Redis/RabbitMQ **không** commit vào Git; dùng Docker secret hoặc secret manager ở môi trường production.
* **Validation cấu hình khi khởi động:** dùng `@ConfigurationProperties` + `@Validated` để service fail-fast (không start) nếu thiếu biến bắt buộc (URL DB, Host RabbitMQ, Host SMTP).

---

## 8. Testing

### 8.1. Unit Test (`src/test/java/.../service/` & `controller/`)

* **Công cụ:** JUnit 5 + Mockito, không load Spring context (`@ExtendWith(MockitoExtension.class)`).
* **Phạm vi:**
  * `NotificationServiceImplTest`: mock `NotificationRepository` và `RedisTemplate` để test quyền sở hữu (`BR-NOTIF-01`), logic phân trang cuộn lười Lazy loading / Infinite scroll, chính sách lưu trữ bất biến (`BR-NOTIF-06`).
  * `TemplateRenderServiceImplTest`: kiểm tra việc nạp dữ liệu payload vào biểu thức Thymeleaf và xử lý fallback khi thiếu biến.
  * `IdempotencyHandlerTest`: kiểm tra cơ chế chặn xử lý khi `consumed_events` đã chứa `eventId` (`BR-NOTIF-02`).
  * `EmailDispatchServiceImplTest`: kiểm tra bọc tác vụ bất đồng bộ, cập nhật trạng thái `SENT` / `FAILED` và tăng `retry_count`.
  * `NotificationControllerTest`: mock service và kiểm tra validation tham số phân trang, header danh tính `X-User-Id`, kiểm tra phản hồi HTTP 405 khi gọi DELETE.
* **Coverage mục tiêu:** ≥ 80% cho `service`, 100% cho các business invariants (`BR-NOTIF-01..06`) và edge cases ở `DES-SRV-06_Notification_Service.md` §4.2.

### 8.2. Integration Test (`src/test/java/.../integration/` & `messaging/`)

* **Công cụ:** `@SpringBootTest` + Testcontainers (`postgres:16-alpine`, `redis:7-alpine`, `rabbitmq:3.13-management-alpine`) + GreenMail (Testcontainer / embedded SMTP server).
* **Kịch bản trọng yếu:**
  * `NotificationControllerIntegrationTest`: Full flow lấy danh sách thông báo cá nhân, đọc một thông báo, kiểm tra vô hiệu hóa cache Redis `notification:unread:{userId}`.
  * `RabbitMQConsumerIntegrationTest`: Bắn thông điệp mẫu `CERTIFICATE_ISSUED` vào exchange `lms.events` → kiểm tra CSDL có bản ghi `notifications`, `consumed_events` và `email_logs`. Bắn lại thông điệp lần 2 với cùng `eventId` → kiểm tra không có bản ghi mới nào phát sinh.
  * `RedisUnreadCacheIntegrationTest`: Kiểm tra chuyển tiếp Cache Hit/Miss và đối chiếu số lượng unread count.

### 8.3. API / E2E Test

* **Công cụ:** RestAssured + GreenMail container thật trong môi trường CI.
* **Kịch bản:**
  1. Giả lập service nguồn bắn Domain Event `ENROLLMENT_CREATED` qua RabbitMQ.
  2. Consumer tiếp nhận và lưu thông báo in-app; GreenMail nhận email xác nhận ghi danh.
  3. Client gọi `GET /api/v1/notifications/unread-count` → nhận `unreadCount = 1`.
  4. Client gọi `GET /api/v1/notifications` → kiểm tra nội dung tiêu đề và dữ liệu deep-link khóa học.
  5. Client gọi `PATCH /api/v1/notifications/{id}/read` → unread-count giảm về 0.
  6. Client gọi `DELETE /api/v1/notifications/{id}` → kiểm tra hệ thống trả về HTTP 405 Method Not Allowed theo chính sách Immutable Storage.

---

## 9. Deployment

### 9.1. Build

```bash
# Build JAR
cd notification-service
mvn clean package -DskipTests

# Build Docker image
docker build -t lms/notification-service:{tag} .
```

`{tag}` = short Git commit SHA hoặc semantic version, gắn trong CI pipeline.

### 9.2. Deploy

```bash
# Local / dev
docker compose up -d --build notification-service

# Chỉ recreate notification-service sau khi có image mới
docker compose up -d --no-deps --build notification-service
```

CI/CD (GitHub Actions gợi ý): `test` (unit + Testcontainers) → `build` (Docker image, push registry) → `deploy` (Docker compose pull + up trên máy chủ).

### 9.3. Environment

| Môi trường | Profile | Đặc điểm |
| :--- | :--- | :--- |
| `dev` | `application-dev.yml` | Chạy local, log level `DEBUG`, có thể cấu hình mock SMTP (GreenMail/MailHog) |
| `docker` (staging nội bộ nhóm) | `application-docker.yml` | Toàn bộ qua `docker compose`, dùng service name làm host (`postgres_notif`, `redis`, `rabbitmq`) |
| `prod` (deploy nghiệm thu) | `application-prod.yml` | Log `INFO`, secret qua biến môi trường, máy chủ SMTP thật (SendGrid / AWS SES), `spring.jpa.hibernate.ddl-auto=validate` (chỉ dùng Flyway) |

### 9.4. Health Check / Rollback

* **Health Check:** `GET /actuator/health` (kiểm tra trạng thái UP/DOWN của PostgreSQL, Redis, RabbitMQ Broker và Mail server).
* **Readiness vs Liveness:** tách probe `management.endpoint.health.probes.enabled=true` để container warm-up kết nối SMTP và RabbitMQ consumer trước khi nhận traffic.
* **Rollback:** Giữ image tag theo Git SHA; khi phiên bản mới gặp sự cố, chạy `docker compose up -d --no-deps notification-service` với tag cũ. Migration Flyway luôn tuân thủ nguyên tắc forward-only (không rollback CSDL tự động; nếu có lỗi schema, viết file migration `V{n+1}__*.sql` sửa tiếp).
* **Kiểm tra sau deploy:** So khớp `/actuator/health` = `UP`, kiểm tra queue `notification.events.queue` có consumer hoạt động và không bị ứ đọng thông điệp (Consumer lag = 0).

---

## Ghi chú nghiệm thu tài liệu

* Cấu trúc thư mục, API contract và schema CSDL trong tài liệu này bám sát 1-1 với `DES-SRV-06_Notification_Service.md` (§1–§7) — không tự ý phát sinh endpoint, bảng hoặc business rule ngoài phạm vi đã đặc tả.
* Notification Service là **Pure Consumer** và **Leaf Service**: không có REST client OpenFeign ra ngoài, không phát hành Domain Event lên RabbitMQ Broker.
* Khi `DES-SRV-06_Notification_Service.md` cập nhật (thêm sự kiện tiêu thụ mới, cập nhật template email, sửa đổi cấu trúc dữ liệu), file này (`CB-06`) cần được đồng bộ lại tương ứng để đảm bảo tính nhất quán giữa thiết kế và hiện thực mã nguồn.
