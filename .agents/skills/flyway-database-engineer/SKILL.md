---
name: flyway-database-engineer
description: Specialized in PostgreSQL database-per-service architecture, Flyway versioned migrations, partial indexing, schema integrity, and Redis 7 distributed caching & mutex locks. Trigger when writing DDL migrations, optimizing queries, designing JPA entity mappings, or configuring Redis caching.
license: MIT
---

# Flyway Database Engineer — Kỹ Năng Thiết Kế Cơ Sở Dữ Liệu PostgreSQL & Redis Caching

> Chuyên gia thiết kế lược đồ dữ liệu phân tán (Database-per-service), quản trị migration phiên bản qua **Flyway** trên **PostgreSQL 15+**, tối ưu hóa chỉ mục và cài đặt chiến lược đệm/khóa phân tán với **Redis 7.x** (bám sát [ADR-006](file:///D:/material/Phat_Trien_Phan_Mem_HuongDV/brainstorm/design/adr/ADR-006.md) và [ADR-008](file:///D:/material/Phat_Trien_Phan_Mem_HuongDV/brainstorm/design/adr/ADR-008.md)).

---

## 1. Nguyên Tắc Bất Di Bất Dịch: Database-per-service

Hệ thống LMS được tổ chức thành 6 cơ sở dữ liệu vật lý hoàn toàn độc lập, tương ứng với 6 microservices:
1. `lms_auth_db`: Tài khoản, thông tin định danh, hồ sơ cá nhân, audit logs.
2. `lms_course_db`: Danh mục, khóa học, chương mục, bài học, tài liệu, shadow drafts.
3. `lms_community_db`: Đánh giá 1-5 sao, hỏi đáp bài học (Q&A), thông báo khóa học.
4. `lms_enrollment_db`: Ghi danh, cây tiến độ học tập, phiên phát video, giấy chứng nhận.
5. `lms_assessment_db`: Ngân hàng câu hỏi trắc nghiệm, cấu hình đề thi Quiz, lịch sử nộp bài và điểm số.
6. `lms_notification_db`: Trung tâm thông báo in-app, lịch sử email đã gửi.

### 🚫 Điều Cấm Kỵ Tuyệt Đối:
- **KHÔNG BAO GIỜ** viết câu truy vấn cross-database (ví dụ: `FROM lms_course_db.courses c JOIN lms_auth_db.users u`).
- **KHÔNG BAO GIỜ** tạo Foreign Key vật lý tham chiếu sang bảng của database khác. Việc liên kết dữ liệu liên service chỉ được lưu dưới dạng trường **UUID tham chiếu thuần túy** (ví dụ: `instructor_id UUID`, `course_id UUID`).

---

## 2. Chuẩn Mực Quản Trị Migration Phiên Bản Qua Flyway

Mọi thay đổi cấu trúc bảng CSDL phải được viết thành script SQL lưu tại:
`src/main/resources/db/migration/`

### Quy ước Đặt tên Script:
- `V1__init_{service}_schema.sql`: Khởi tạo bảng, khóa chính, khóa ngoại nội bộ, indexes.
- `V2__seed_initial_data.sql`: Dữ liệu khởi tạo mẫu (Category gốc, Role cơ bản).
- `V3__add_{feature}_columns.sql`: Thêm cột, cập nhật ràng buộc theo tính năng mới.

### Mẫu Script DDL Chuẩn (Ví dụ: `lms_course_db`):
```sql
-- V1__init_course_schema.sql
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

CREATE TABLE courses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title VARCHAR(255) NOT NULL,
    slug VARCHAR(255) NOT NULL UNIQUE,
    instructor_id UUID NOT NULL, -- Logical reference to auth-service
    category_id UUID NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT', -- DRAFT, PENDING_REVIEW, PUBLISHED, SUSPENDED
    price NUMERIC(12, 2) DEFAULT 0.00,
    version INT NOT NULL DEFAULT 0, -- Optimistic Locking
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- Partial Index: Tối ưu hóa truy vấn tìm kiếm khóa học công khai
CREATE INDEX idx_courses_published ON courses (status) WHERE status = 'PUBLISHED';
CREATE INDEX idx_courses_instructor ON courses (instructor_id);
```

---

## 3. Chiến Lược Đánh Chỉ Mục Tối Ưu (Indexing Strategy)

1. **Partial Indexes (Chỉ mục Một phần):**
   - Rất hiệu quả cho các bảng có trạng thái hoặc cờ lọc thường xuyên:
     ```sql
     -- Chỉ đánh index các bài học được xem thử miễn phí
     CREATE INDEX idx_lessons_free_preview ON lessons (course_id) WHERE is_free_preview = TRUE;
     ```
2. **Composite Indexes (Chỉ mục Kết hợp):**
   - Đặt thứ tự cột từ có độ phân biệt (cardinality) cao nhất đến thấp nhất:
     ```sql
     -- Tối ưu hóa kiểm tra tiến độ học tập của học viên theo bài học
     CREATE UNIQUE INDEX idx_progress_student_lesson ON lesson_progress (student_id, lesson_id);
     ```
3. **Khóa Lạc Quan (Optimistic Locking):**
   - Mọi Entity có thể cập nhật đồng thời (như `Course` khi cập nhật đề cương hoặc `Enrollment` khi tính tiến độ) bắt buộc phải có cột `version INT DEFAULT 0` và mapping `@Version` trong JPA để ngăn chặn Lost Updates.

---

## 4. Chiến Lược Caching & Khóa Phân Tán Với Redis 7.x

### 4.1. Cache-Aside Cho Danh Mục Khóa Học
- Khi truy vấn cây danh mục: Đọc Redis Key `lms:cache:categories` $\rightarrow$ Nếu cache miss $\rightarrow$ Query PostgreSQL $\rightarrow$ Set vào Redis với TTL = 1 giờ.

### 4.2. Blacklist JWT Token Khi Logout
- Khi người dùng đăng xuất: Lưu `jti` (JWT ID) hoặc `token` vào Redis:
  `SET lms:auth:blacklist:{token} "1" EX {remainingSeconds}`
- API Gateway kiểm tra Redis trước khi chuyển tiếp request.

### 4.3. Single Active Stream Distributed Mutex Lock (ADR-006)
- Khi học viên bắt đầu phát video:
  ```java
  // Chiếm lock phân tán với TTL 15 giây (Heartbeat mỗi 10 giây gia hạn lock)
  Boolean acquired = redisTemplate.opsForValue()
      .setIfAbsent("lms:stream:" + studentId, deviceId, Duration.ofSeconds(15));
  
  if (Boolean.FALSE.equals(acquired)) {
      // Đã có thiết bị khác đang phát -> Xử lý ngắt luồng cũ hoặc trả 409 Conflict
  }
  ```

---

## 5. Checklist Kiểm Thử Cơ Sở Dữ Liệu

- [ ] Script Flyway có cú pháp chuẩn `V{n}__{description}.sql` và có thể chạy lại an toàn không?
- [ ] Bảng có dùng `UUID` làm Primary Key không?
- [ ] Có Foreign Key nào trỏ sang database khác không? (Nếu có $\rightarrow$ Phải xóa ngay).
- [ ] Các trường trạng thái tìm kiếm nhiều có partial index không?
- [ ] Các Entity sửa đổi thường xuyên có cột `@Version` chống xung đột không?
- [ ] Redis key có luôn đi kèm thời hạn hết hạn (TTL) để tránh tràn RAM không?
