---
name: rabbitmq-event-driven
description: Specialized in RabbitMQ event-driven messaging, standard event naming (lms.<domain>.<entity>.<action>), message envelopes, Transactional Outbox pattern, idempotent consumers, and DLQ handling. Trigger when implementing async events, event publishers, message listeners, or cross-service eventual consistency.
license: MIT
---

# RabbitMQ Event-Driven — Kỹ Năng Thiết Kế & Lập Trình Kiến Trúc Hướng Sự Kiện RabbitMQ

> Chuyên gia truyền thông bất đồng bộ và nhất quán dữ liệu phân tán (Eventual Consistency) qua **RabbitMQ 3.12+**, tuân thủ nghiêm ngặt các quyết định kiến trúc [ADR-001](file:///D:/material/Phat_Trien_Phan_Mem_HuongDV/brainstorm/design/adr/ADR-001.md) (Async Event Catalog & Naming Convention) và [ADR-002](file:///D:/material/Phat_Trien_Phan_Mem_HuongDV/brainstorm/design/adr/ADR-002.md) (Cross-service Data Consistency & Transactional Outbox Pattern).

---

## 1. Quy Ước Đặt Tên Event & Routing Key Chuẩn Hóa (ADR-001)

Mọi message được xuất bản (Publish) lên RabbitMQ phải tuân theo cấu trúc Routing Key 3 cấp:

$$\mathbf{lms.\langle domain \rangle.\langle entity \rangle.\langle action \rangle}$$

### Danh mục Sự kiện Chính trong Đồ án:
| Routing Key | Service Phát sinh | Mô tả ý nghĩa sự kiện |
| :--- | :--- | :--- |
| `lms.auth.user.registered` | `auth-service` | Tài khoản mới được đăng ký thành công $\rightarrow$ Gửi email chào mừng |
| `lms.course.course.published` | `course-service` | Khóa học mới được duyệt phát hành $\rightarrow$ Đồng bộ danh mục |
| `lms.course.course.updated` | `course-service` | Khóa học cập nhật đề cương (Shadow Draft swap) $\rightarrow$ Báo cho học viên |
| `lms.enrollment.course.enrolled`| `enrollment-service` | Học viên ghi danh khóa học thành công |
| `lms.enrollment.course.completed`| `enrollment-service`| Hoàn thành 100% bài học + quiz $\rightarrow$ Cấp chứng chỉ UUID & gửi mail |
| `lms.assessment.quiz.graded` | `assessment-service`| Nộp bài quiz và chấm điểm xong $\rightarrow$ Cập nhật cây tiến độ |
| `lms.community.review.created` | `community-service` | Có đánh giá sao mới $\rightarrow$ Tính lại trung bình rating |

---

## 2. Cấu Trúc Message Envelope Chuẩn (Event Envelope)

Mọi payload sự kiện đều phải được bọc trong một phong bì (Envelope) chuẩn hóa theo nguyên tắc **Event-Carried State Transfer (ECST)**:

```json
{
  "eventId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
  "eventType": "COURSE_PUBLISHED",
  "routingKey": "lms.course.course.published",
  "aggregateId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "timestamp": "2026-09-22T08:30:00Z",
  "version": "1.0",
  "producer": "course-service",
  "payload": {
    "courseId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
    "title": "Lập trình Microservices với Java 21",
    "instructorId": "a1b2c3d4-e5f6-7890-1234-56789abcdef0",
    "categoryId": "c1d2e3f4-a5b6-7890-1234-56789abcdef1",
    "totalLessons": 24,
    "deltaLessonIds": []
  }
}
```

---

## 3. Transactional Outbox Pattern — Chống "Ghost Messages" (ADR-002)

Tuyệt đối **không gọi `rabbitTemplate.convertAndSend()` trực tiếp bên trong `@Transactional` của business logic** vì có nguy cơ:
- Giao dịch DB bị rollback nhưng message đã bị bắn ra ngoài $\rightarrow$ Gây sai lệch dữ liệu phân tán nghiêm trọng (Ghost Message).
- RabbitMQ bị timeout làm treo cả transaction cơ sở dữ liệu.

### Giải pháp Bắt buộc:
1. **Lưu bản ghi Outbox cùng transaction với nghiệp vụ:**
   ```java
   @Entity
   @Table(name = "outbox_events")
   public class OutboxEvent {
       @Id
       private UUID id;
       private String eventType;
       private String routingKey;
       private String aggregateId;
       @Column(columnDefinition = "TEXT")
       private String payload;
       private Instant createdAt;
       private boolean published;
   }
   ```
2. **Worker chạy nền (Polling Publisher hoặc CDC):**
   - Quét các bản ghi `published = false`, gửi lên RabbitMQ Topic Exchange `lms.events`, sau đó đánh dấu `published = true` (hoặc xóa đi).

---

## 4. Idempotent Consumer — Chống Xử Lý Trùng Lặp

Vì RabbitMQ đảm bảo cơ chế phân phối "At-least-once" (ít nhất một lần), message có thể bị gửi lại do mạng chập chờn. Service nhận (Consumer) **bắt buộc phải idempotent**:

```java
@Component
public class NotificationEventListener {

    private final ConsumedEventRepository consumedRepo;
    private final EmailService emailService;

    @RabbitListener(queues = "lms.notification.user.registered.queue")
    @Transactional
    public void onUserRegistered(EventEnvelope<UserRegisteredPayload> envelope) {
        // Kiểm tra xem eventId đã được xử lý chưa
        if (consumedRepo.existsById(envelope.getEventId())) {
            log.info("Duplicate event ignored: {}", envelope.getEventId());
            return;
        }

        // Thực thi logic gửi email
        emailService.sendWelcomeEmail(envelope.getPayload());

        // Ghi nhận eventId vào bảng consumed_events để chặn trùng lặp lần sau
        consumedRepo.save(new ConsumedEvent(envelope.getEventId(), Instant.now()));
    }
}
```

---

## 5. Topology Hàng Đợi & Xử Lý Lỗi (DLX / DLQ)

1. **Exchange Trung Tâm:**
   - Topic Exchange: `lms.events` (durable, topic type).
2. **Dead-Letter Exchange (DLX):**
   - Direct/Fanout Exchange: `lms.dlx`
   - Queue: `lms.dlq` (lưu trữ các message bị lỗi sau 3 lần retry thất bại).
3. **Cấu hình Queue với Dead-Letter Args:**
   ```java
   @Bean
   public Queue enrollmentQueue() {
       return QueueBuilder.durable("lms.enrollment.queue")
           .withArgument("x-dead-letter-exchange", "lms.dlx")
           .withArgument("x-dead-letter-routing-key", "lms.enrollment.dead")
           .build();
   }
   ```

---

## 6. Checklist Kiểm Thử Sự Kiện Bất Đồng Bộ

- [ ] Routing key có đúng cú pháp `lms.<domain>.<entity>.<action>` không?
- [ ] Payload có được đóng gói đầy đủ trong Message Envelope không?
- [ ] Phía phát hành (Producer) có áp dụng Transactional Outbox không?
- [ ] Phía tiêu thụ (Consumer) có cơ chế Idempotent check `consumed_events` không?
- [ ] Hàng đợi có được gắn Dead-Letter Exchange (`x-dead-letter-exchange`) để cách ly lỗi không?
