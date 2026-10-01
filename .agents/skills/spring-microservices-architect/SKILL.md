---
name: spring-microservices-architect
description: Specialized in designing and coding Java 21 LTS and Spring Boot 4.x microservices utilizing Virtual Threads (Loom), Resilience4j circuit breakers, OpenFeign, and RFC 7807 problem details. Trigger when creating controllers, services, gateway routing, resilience patterns, or inter-service sync calls.
license: MIT
---

# Spring Microservices Architect — Kỹ Năng Thiết Kế & Lập Trình Spring Boot 4.x / Java 21 LTS

> Chuyên gia kiến trúc và lập trình backend cho 6 Microservices phân tán và API Gateway, bám sát các quyết định kiến trúc [ADR-003](file:///D:/material/Phat_Trien_Phan_Mem_HuongDV/brainstorm/design/adr/ADR-003.md), [ADR-005](file:///D:/material/Phat_Trien_Phan_Mem_HuongDV/brainstorm/design/adr/ADR-005.md), [ADR-007](file:///D:/material/Phat_Trien_Phan_Mem_HuongDV/brainstorm/design/adr/ADR-007.md), [ADR-008](file:///D:/material/Phat_Trien_Phan_Mem_HuongDV/brainstorm/design/adr/ADR-008.md), và [ADR-009](file:///D:/material/Phat_Trien_Phan_Mem_HuongDV/brainstorm/design/adr/ADR-009.md).

---

## 1. Ngăn Xếp Công Nghệ Chuẩn (Technology Baseline)

Mọi giải pháp kỹ thuật Spring Boot trong đồ án phải tuân thủ nghiêm ngặt:
- **Ngôn ngữ & Runtime:** **Java 21 LTS** chuẩn mực (sẵn sàng tương thích Java 25 LTS).
- **Framework:** **Spring Boot 4.x** (Spring Framework 7.x).
- **Concurrency Model:** **Virtual Threads (Project Loom)** kích hoạt toàn diện cho các service I/O-bound (`spring.threads.virtual.enabled=true`).
- **Doanh nghiệp:** **Jakarta EE 11** (Servlet 6.1, Jakarta Persistence 3.2 / Hibernate 7.x, Bean Validation 3.1).
- **JSON Serialization:** **Jackson 3** mặc định.
- **Inter-service Sync:** Spring Cloud OpenFeign + **Resilience4j 2.x**.
- **Exception Format:** Chuẩn quốc tế **RFC 7807** (`application/problem+json`).

---

## 2. Các Quy Tắc Kỹ Thuật Bắt Buộc (Mandatory Architectural Rules)

### 2.1. Cấu Hình & Tối Ưu Virtual Threads (Project Loom — ADR-007)
Khi sử dụng Virtual Threads trong Spring Boot 4.x:
1. **Bật cờ cấu hình:**
   ```yaml
   spring:
     threads:
       virtual:
         enabled: true
   ```
2. **Tuyệt đối tránh "Thread Pinning":**
   - Không sử dụng từ khóa `synchronized` bọc quanh các thao tác blocking I/O (gọi HTTP Feign, truy vấn DB, đọc file MinIO).
   - Thay thế toàn bộ bằng `java.util.concurrent.locks.ReentrantLock` khi cần đồng bộ hóa tài nguyên.
3. **Điều chỉnh HikariCP Pool Size:**
   - Virtual Threads có thể tạo ra hàng nghìn luồng đồng thời nhưng Database Connection Pool không thể mở vô hạn. Cấu hình `maximum-pool-size: 20` đến `30` cho mỗi service để tránh cạn kiệt tài nguyên PostgreSQL.

---

### 2.2. Giao Tiếp Liên Service & Khả Năng Chịu Lỗi (OpenFeign + Resilience4j — ADR-003)
Mọi lời gọi đồng bộ giữa các service qua OpenFeign phải tuân thủ đồ thị phụ thuộc phi chu trình (DAG) và bọc qua Resilience4j:

1. **Phân ranh giới Fail-Closed vs. Fail-Open:**
   - **Fail-Closed (Chặn đứng):** Áp dụng cho các luồng quan trọng về an ninh và phân quyền (ví dụ: `enrollment-service` gọi `auth-service` để xác thực danh tính). Khi Feign call lỗi $\rightarrow$ Ném mã lỗi `503 Service Unavailable`, tuyệt đối không cho phép bypass.
   - **Fail-Open (Cho phép suy thoái nhẹ):** Áp dụng cho các thông tin bổ trợ không cốt lõi (ví dụ: Course Service gọi Community Service để lấy số sao đánh giá trung bình). Khi Feign call lỗi $\rightarrow$ Fallback trả về giá trị mặc định (`rating = 0.0`) kèm log cảnh báo.
2. **Cấu hình Circuit Breaker mẫu:**
   ```yaml
   resilience4j:
     circuitbreaker:
       instances:
         courseServiceClient:
           slidingWindowSize: 20
           failureRateThreshold: 50
           waitDurationInOpenState: 10s
           permittedNumberOfCallsInHalfOpenState: 5
     timelimiter:
       instances:
         courseServiceClient:
           timeoutDuration: 3s
   ```

---

### 2.3. Chuẩn Hóa Response Lỗi Theo RFC 7807 (ADR-009)
Toàn bộ 6 Microservices bắt buộc sử dụng `@RestControllerAdvice` để chuyển đổi ngoại lệ thành cấu trúc `ProblemDetail` chuẩn:

```java
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setType(URI.create("https://lms.edu.vn/errors/not-found"));
        problem.setTitle("Resource Not Found");
        problem.setProperty("timestamp", Instant.now());
        problem.setProperty("path", request.getRequestURI());
        return problem;
    }

    @ExceptionHandler(BusinessRuleViolationException.class)
    public ProblemDetail handleBusinessViolation(BusinessRuleViolationException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setType(URI.create("https://lms.edu.vn/errors/business-rule-violation"));
        problem.setTitle("Business Rule Violation");
        problem.setProperty("ruleCode", ex.getRuleCode()); // e.g. "BR-STREAM-01"
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}
```

---

### 2.4. Định Tuyến & Phiên Bản Hóa API (API Gateway & ADR-005)
1. **Spring Cloud Gateway làm cổng vào duy nhất:**
   - Mọi request từ Client (Web/Mobile) đều đi qua API Gateway tại port `8080`.
   - Các Microservices nội bộ chạy trên cổng riêng (`8081` Auth, `8082` Course, `8083` Community, `8084` Enrollment, `8085` Assessment, `8086` Notification) nhưng **nằm trong mạng nội bộ cô lập (app network per ADR-008)**, không mở trực tiếp ra ngoài Internet.
2. **Quy ước URI Versioning:**
   - Tất cả các endpoint công khai đều có tiền tố: `/api/v1/{service-route}/...`
   - Gateway xác thực JWT và chuyển tiếp thông tin định danh qua header nội bộ: `X-User-Id`, `X-User-Roles`, `X-User-Email`.

---

## 3. Checklist Thiết Kế & Kiểm Thử Spring Boot

- [ ] `application.yml` đã kích hoạt `spring.threads.virtual.enabled=true` chưa?
- [ ] Mã nguồn có chứa `synchronized` bọc quanh I/O không? (Phải thay bằng `ReentrantLock`).
- [ ] Các OpenFeign client có cấu hình Timeout (Connect $\le 2s$, Read $\le 5s$) và Circuit Breaker không?
- [ ] Khi xảy ra lỗi, response trả về có đúng `Content-Type: application/problem+json` không?
- [ ] Dịch vụ có tuân thủ Database-per-service và không trỏ vào CSDL của dịch vụ khác không?
- [ ] Đã cấu hình Spring Actuator health check (`/actuator/health`) cho Docker Compose monitor chưa?
