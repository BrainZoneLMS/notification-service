---
name: goal-driven-execution
description: Transforms implementation tasks into verifiable goals with explicit success criteria and iterative verification loops. Trigger for multi-step implementations, test-first development, and regression verification.
license: MIT
---

# Goal-Driven Execution — Kỹ Năng Thực Thi Hướng Mục Tiêu & Vòng Lặp Kiểm Chứng

> Trụ cột số 4 trong bộ nguyên tắc Andrej Karpathy: **"Xác lập tiêu chuẩn thành công. Lặp vòng kiểm thử cho tới khi được chứng minh."**

---

## 1. Mục Đích & Vai Trò (Purpose & Role)

Kỹ năng này giải quyết căn bệnh "tuyên bố xong nhưng chạy thì lỗi" của AI. Thay vì đưa ra những đoạn mã nguồn chưa từng được chạy thử và khẳng định suông là "đã hoàn thành xuất sắc", `goal-driven-execution` yêu cầu:
1. Mọi tác vụ phải được chuyển thành mục tiêu có **tiêu chí kiểm chứng rõ ràng (Verifiable Success Criteria)**.
2. AI tự thiết lập vòng lặp: Viết test $\rightarrow$ Chạy test kiểm chứng thất bại $\rightarrow$ Viết code tối giản $\rightarrow$ Chạy test đạt màu xanh.
3. Không bao giờ tuyên bố hoàn tất nếu thiếu bằng chứng kiểm thử thực tế.

---

## 2. Quy Tắc Chuyển Đổi Nhiệm Vụ (Task Transformation)

Biến các yêu cầu mệnh lệnh mơ hồ thành mục tiêu có thể kiểm chứng được:

| Thay vì yêu cầu chung chung... | Hãy chuyển thành mục tiêu có kiểm chứng... |
| :--- | :--- |
| "Thêm validate cho mật khẩu đăng ký" | "Viết unit test cho mật khẩu < 8 ký tự hoặc thiếu số phải ném lỗi 400 Bad Request; viết code validation và chạy test đạt 100% pass." |
| "Sửa bug tính sai điểm Quiz" | "Viết test tái hiện đúng case điểm bị sai; sửa code thuật toán chấm điểm; chạy test kiểm chứng case đó đã pass và không làm gãy các test cũ." |
| "Refactor lại tầng truy vấn bài học" | "Chạy toàn bộ test suite trước khi sửa $\rightarrow$ Tiến hành refactor $\rightarrow$ Chạy lại test suite để đảm bảo kết quả giống hệt." |
| "Tạo endpoint gửi event RabbitMQ" | "Dùng Mockito/RabbitTemplate verify rằng exchange `lms.events` nhận đúng message envelope kèm routing key chuẩn theo ADR-001." |

---

## 3. Quy Trình Thực Thi Đa Bước (Step-by-Step Execution Loop)

Với các nhiệm vụ phức tạp nhiều bước, AI bắt buộc phải lập kế hoạch theo mẫu:

```text
1. [Bước 1: Hành động] ──► Kiểm chứng: [Lệnh thực thi / Assertion cụ thể]
2. [Bước 2: Hành động] ──► Kiểm chứng: [Lệnh thực thi / Assertion cụ thể]
3. [Bước 3: Hành động] ──► Kiểm chứng: [Lệnh thực thi / Assertion cụ thể]
```

### Vòng Lặp Tự Động Hội Tụ (Autonomous Verification Loop):
```text
┌───────────────────────────────────────────────┐
│ 1. Xác định Tiêu chí Thành công (Success Test)│
└──────────────────────┬────────────────────────┘
                       ▼
┌───────────────────────────────────────────────┐
│ 2. Chạy lệnh kiểm tra (Chứng minh Fail trước) │
└──────────────────────┬────────────────────────┘
                       ▼
┌───────────────────────────────────────────────┐
│ 3. Viết lượng code tối thiểu để Pass          │
└──────────────────────┬────────────────────────┘
                       ▼
┌───────────────────────────────────────────────┐
│ 4. Chạy lại kiểm chứng (Verify Pass)          │
└───────────────┬───────────────────────────────┘
                │
         [Chưa đạt?] ──► Sửa code & Lặp lại Bước 4
                │
           [Đã pass!]
                ▼
┌───────────────────────────────────────────────┐
│ 5. Kết luận có Kèm Bằng Chứng Thực Tế        │
└───────────────────────────────────────────────┘
```

---

## 4. Minh Họa Ứng Dụng Trong Đồ Án LMS

### Tình huống: Cài đặt Quy tắc "Single Active Stream" (BR-STREAM-01 & ADR-006)
> Học viên chỉ được xem video trên 1 thiết bị tại 1 thời điểm. Nếu mở thiết bị thứ hai, thiết bị thứ nhất bị ngắt.

#### Kế hoạch Thực thi Hướng Mục tiêu:
1. **Bước 1: Viết Test kiểm chứng điều kiện biên trước (JUnit 5 + Mock Redis)**
   - Test Case A: Học viên đăng nhập device 1 $\rightarrow$ Acquire Redis lock thành công $\rightarrow$ Assert status = 200 OK.
   - Test Case B: Cùng học viên đó mở trên device 2 $\rightarrow$ Device 2 chiếm lock, thiết bị 1 gửi heartbeat sau đó nhận về lock revoked $\rightarrow$ Assert status = 409 Conflict.
2. **Bước 2: Chạy test để xác nhận test FAIL (vì chưa có logic)**
   - Bằng chứng: `Tests run: 2, Failures: 2, Errors: 0`.
3. **Bước 3: Triển khai logic Redis Mutex tối giản trong `PlaybackSessionService`**
   - Dùng Redis `SET key value NX EX 10` với key `lms:stream:{studentId}`.
4. **Bước 4: Chạy lại test suite để xác nhận test PASS**
   - Bằng chứng: `Tests run: 2, Failures: 0, Errors: 0, Elapsed time: 0.245 s`.
5. **Bước 5: Kiểm tra tính hồi quy (Regression Check)**
   - Chạy toàn bộ test suite của `Enrollment Service` để chắc chắn không tính năng nào khác bị ảnh hưởng.

---

## 5. Tiêu Chuẩn "Định Nghĩa Hoàn Thành" (Definition of Done)

Một tác vụ chỉ được coi là hoàn tất khi và chỉ khi:
- [ ] Có lệnh kiểm chứng cụ thể (test tự động, script bash, curl command, hoặc log trace).
- [ ] Lệnh kiểm chứng đã được thực thi và trả về kết quả thành công (Exit code 0, HTTP 200/201, Green tests).
- [ ] Phản hồi gửi tới người dùng có đính kèm trích dẫn output kiểm chứng thực tế, không dùng câu khẳng định cảm tính.
