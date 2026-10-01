---
name: lms-domain-invariants
description: Guards and enforces core LMS business invariants (Shadow Draft lifecycle, Single Active Stream mutex, 90% video progress, immutable certificate UUID, anti-cheat quiz engine). Trigger when designing or implementing domain logic, service boundaries, or state transitions across the 6 microservices.
license: MIT
---

# LMS Domain Invariants — Kỹ Năng Bảo Vệ & Thực Thi Bất Biến Nghiệp Vụ LMS

> Chuyên gia kiểm soát tính toàn vẹn nghiệp vụ, đảm bảo mọi đoạn mã nguồn, cỗ máy trạng thái (State Machine) và logic xử lý trên 6 Microservices đều tuân thủ 100% các quy tắc kinh doanh bất biến được đặc tả trong `REQ-001` (SRS), `DES-001`, và `SPEC-001`.

---

## 1. Vai Trò & Phạm Vi (Role & Scope)

Kỹ năng này hoạt động như một "Người gác cổng nghiệp vụ" (Domain Guardian), loại bỏ triệt để tình trạng AI suy đoán sai quy tắc kinh doanh hoặc tạo ra logic mâu thuẫn với thiết kế hệ thống. Kỹ năng áp dụng xuyên suốt 6 microservices: `auth-service`, `course-service`, `community-service`, `enrollment-service`, `assessment-service`, `notification-service`.

---

## 2. Bốn Trụ Cột Quy Tắc Nghiệp Vụ Bất Biến (Core Business Invariants)

### 2.1. Quy Tắc Vòng Đời Khóa Học & Shadow Draft (`BR-COURSE-xx`)
Áp dụng trực tiếp tại `course-service` (`DES-SRV-02`):

1. **Điều kiện nộp duyệt khóa học mới (`BR-COURSE-01`):**
   - Chỉ được chuyển từ `DRAFT` sang `PENDING_REVIEW` khi có: tối thiểu **01 Section (Chương mục)**, tối thiểu **01 Lesson (Bài học)** có video/tài liệu hợp lệ, và đầy đủ metadata (Title, Description, Thumbnail).
2. **Đóng băng chỉnh sửa khi chờ duyệt (`BR-COURSE-02`):**
   - Khi ở trạng thái `PENDING_REVIEW` hoặc `PENDING_UPDATE_REVIEW`, toàn bộ thao tác sửa đổi đề cương, thay video của Giảng viên bị **khóa (Read-Only)**.
3. **Ranh giới công khai (`BR-COURSE-03`):**
   - Chỉ các khóa học có trạng thái `PUBLISHED` mới xuất hiện trên danh mục tìm kiếm công khai cho `GUEST`/`STUDENT` và cho phép ghi danh. Khóa học `DRAFT`, `PENDING_REVIEW`, hoặc `SUSPENDED` phải bị ẩn khỏi API công khai.
4. **Cơ chế Duyệt Cập Nhật Khóa Học Đã Xuất Bản — Shadow Draft (`BR-COURSE-04`):**
   - Khi khóa học đã `PUBLISHED`, mọi chỉnh sửa đề cương của Giảng viên được ghi nhận vào một **bản nháp song song (Shadow Draft)** mang trạng thái `PENDING_UPDATE_REVIEW`.
   - **Tính liên tục:** Khóa học `PUBLISHED` gốc vẫn phục vụ học viên học bình thường mà không hề bị gián đoạn.
   - **Phê duyệt (Admin Approve):** Thực hiện **Atomic Swap** ghi đè bản sửa đổi vào bản `PUBLISHED` đang chạy, đồng thời xuất bản sự kiện `lms.course.course.updated` tới RabbitMQ (kèm danh sách delta lesson IDs bị thay đổi).
   - **Từ chối (Admin Reject):** Bản `PUBLISHED` giữ nguyên; bản Shadow Draft **không bị xóa** mà chuyển sang `REJECTED` (giữ nguyên toàn bộ nội dung đã sửa kèm lý do từ chối của Admin) để Giảng viên sửa lại và nộp tiếp. Bản nháp này chỉ bị dọn dẹp nếu quá 30 ngày không nộp lại.

---

### 2.2. Kiểm Soát Phát Video & Chặn Phát Đồng Thời (`BR-STREAM-01` & `ADR-006`)
Áp dụng tại `enrollment-service` (`DES-SRV-04`) và `course-service`:

1. **Quy tắc Single Active Stream:**
   - Mỗi tài khoản Học viên (`STUDENT`) chỉ được phép duy trì **duy nhất 01 luồng phát video trực tuyến (Active Stream)** tại một thời điểm trên toàn hệ thống (chống chia sẻ tài khoản học lậu).
2. **Cơ chế Phân Tán Redis Mutex Lock:**
   - Khi phát video, client gọi `POST /api/v1/enrollments/playback-session` $\rightarrow$ Service chiếm Redis Key: `lms:stream:{studentId}` với TTL = 15 giây (heartbeat 10 giây).
   - Nếu học viên mở thiết bị thứ hai: Thiết bị thứ hai chiếm lock, thiết bị thứ nhất ở lần heartbeat kế tiếp sẽ nhận về mã lỗi **HTTP 409 Conflict** (`SINGLE_ACTIVE_STREAM_VIOLATION`) và bị buộc dừng phát video ngay lập tức.
3. **Bảo mật Video VOD qua MinIO Pre-signed URLs:**
   - Tuyệt đối không trả về URL trực tiếp tới MinIO bucket. Bắt buộc tạo **Pre-signed URL có thời hạn ngắn (Dynamic TTL từ 15 - 30 phút)** thông qua S3 Client và chỉ cấp khi học viên đã ghi danh hợp lệ.

---

### 2.3. Ngưỡng Hoàn Thành & Bất Biến Giấy Chứng Nhận (`BR-PROGRESS-xx`)
Áp dụng tại `enrollment-service` (`DES-SRV-04`):

1. **Ngưỡng Hoàn Thành Bài Học (`BR-PROGRESS-01`):**
   - Bài học Video: Thời lượng xem thực tế tích lũy phải đạt $\mathbf{\ge 90\%}$ tổng thời lượng bài học (`watched_seconds >= duration * 0.9`).
   - Bài học Reading (Markdown): Đánh dấu hoàn thành khi học viên cuộn hết trang và nhấn xác nhận.
2. **Điều kiện Hoàn Thành Khóa Học (`BR-PROGRESS-02`):**
   $$\text{Hoàn thành Khóa học} \iff (100\% \text{ Bài học bắt buộc Hoàn thành}) \land (100\% \text{ Bài Quiz bắt buộc Đạt PASS})$$
3. **Tính Bất Biến của Giấy Chứng Nhận PDF (`BR-PROGRESS-03`):**
   - Khi thỏa mãn điều kiện, hệ thống tự động sinh một mã định danh bất biến **Certificate UUID** duy nhất.
   - File PDF chứng chỉ được sinh và lưu trữ tĩnh trên MinIO. Dữ liệu chứng chỉ không thể bị chỉnh sửa, cập nhật hay thu hồi sau khi đã phát hành.
4. **Cập Nhật Đề Cương Khóa Học (`BR-PROGRESS-04`):**
   - Học viên đã nhận chứng chỉ trước đó: Giữ nguyên chứng chỉ bất biến, nhận thông báo bài học mới bổ sung.
   - Học viên chưa hoàn thành ($< 100\%$): Hệ thống tự động cập nhật lại tổng số bài học mới vào mẫu số để tính lại phần trăm tiến độ chính xác.

---

### 2.4. Động Cơ Bài Thi Trắc Nghiệm Chống Gian Lận (`BR-QUIZ-xx`)
Áp dụng tại `assessment-service` (`DES-SRV-05`):

1. **Thu Bài Tự Động Khi Hết Giờ (`BR-QUIZ-01`):**
   - Khi đồng hồ đếm ngược (Countdown Timer) chạm mốc 0, hệ thống tự động thu bài và gửi toàn bộ câu trả lời lên máy chủ để chấm điểm tức thì.
2. **Tiêu Chuẩn Điểm Đạt (`BR-QUIZ-02`):**
   - Mặc định $\text{Passing Score} \ge 70\%$. Không đạt ngưỡng này thì bài Quiz có trạng thái `FAILED` và chưa đủ điều kiện nhận chứng chỉ.
3. **Chính Sách Làm Lại & Điểm Chính Thức (`BR-QUIZ-03`):**
   - Cho phép làm lại theo số lần `maxRetakes`. Hệ thống lưu lịch sử mọi lần nộp nhưng **luôn ghi nhận điểm cao nhất (Best Score)** vào cây tiến độ hoàn thành khóa học.
4. **Xáo Trộn Đề Thi Chống Gian Lận (`BR-QUIZ-04`):**
   - Tự động xáo trộn ngẫu nhiên thứ tự câu hỏi và thứ tự các đáp án (A, B, C, D) cho mỗi phiên làm bài riêng biệt của học viên.
   - Tuyệt đối giấu trường `is_correct` trong response gửi về client khi học viên đang làm bài. Chỉ tiết lộ đáp án đúng sau khi đã nộp bài thành công.

---

## 3. Checklist Kiểm Tra Bất Biến Nghiệp Vụ (Verification Checklist)

Trước khi nghiệm thu bất kỳ đoạn mã nguồn nào liên quan đến nghiệp vụ:
- [ ] Logic có tôn trọng nguyên tắc State Machine của khóa học và Shadow Draft không?
- [ ] API phát video có kích hoạt Redis distributed mutex lock cho Single Active Stream không?
- [ ] Video URL có được bảo vệ bằng MinIO Pre-signed URL có TTL không?
- [ ] Công thức tính tiến độ có chuẩn xác ngưỡng $90\%$ thời lượng không?
- [ ] Điều kiện cấp chứng chỉ có kiểm tra đủ cả Bài học ($100\%$) lẫn Quiz ($100\%$ Pass) không?
- [ ] UUID chứng chỉ có phải là giá trị bất biến (immutable) không?
- [ ] Đề thi Quiz có xáo trộn câu hỏi/đáp án và giấu đáp án đúng trong phiên làm bài không?
