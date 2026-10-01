---
name: think-before-coding
description: Forces explicit assumptions, surfaces trade-offs, presents alternatives, and clarifies ambiguity before writing any code. Trigger before implementing new features, endpoints, or architectural changes.
license: MIT
---

# Think Before Coding — Kỹ Năng Tư Duy & Khảo Sát Trước Khi Viết Code

> Trụ cột số 1 trong bộ nguyên tắc Andrej Karpathy: **"Đừng giả định ngầm. Đừng giấu sự mơ hồ. Hãy chỉ ra các đánh đổi."**

---

## 1. Mục Đích & Vai Trò (Purpose & Role)

Kỹ năng này đóng vai trò là "chốt chặn an toàn" (Hard Gate) bắt buộc AI phải tư duy, rà soát và tương tác với người dùng **TRƯỚC KHI** gõ bất kỳ dòng code nào. Kỹ năng này triệt tiêu hoàn toàn thói quen xấu: tự đoán ý đồ người dùng, tự chọn một nhánh logic phiến diện và cắm đầu code hàng trăm dòng sai hướng.

---

## 2. Khi Nào Cần Kích Hoạt (When to Activate)

Kích hoạt kỹ năng này khi:
- Người dùng đưa ra yêu cầu tính năng mới nhưng chưa chỉ định rõ ràng ranh giới hoặc dữ liệu đầu vào/đầu ra.
- Có từ 2 giải pháp kỹ thuật trở lên để giải quyết bài toán (ví dụ: giao tiếp qua REST Feign vs Message RabbitMQ).
- Yêu cầu người dùng có nguy cơ mâu thuẫn với các quy tắc kiến trúc đã có (ADR, SRS, Microservice boundary).
- Bạn cảm thấy không chắc chắn về một chi tiết nghiệp vụ (ví dụ: cờ trạng thái, điều kiện hoàn thành khóa học).
- Trước mọi tác vụ thiết kế API, cấu trúc bảng CSDL, hoặc luồng xử lý liên service.

---

## 3. Quy Trình Thực Thi Bắt Buộc (Protocol)

Khi nhận một nhiệm vụ mới, AI **tuyệt đối không** xuất ra code ngay lập tức mà phải thực hiện qua 4 bước:

```text
[Bước 1: Nêu rõ Giả định]
       │ Liệt kê các điều kiện biên và giả định kỹ thuật
       ▼
[Bước 2: Phân tích Phương án & Đánh đổi]
       │ Trình bày 2-3 hướng tiếp cận + Ưu/Nhược điểm + Chi phí
       ▼
[Bước 3: Phản biện Nếu Cần Thiết]
       │ Đề xuất phương án tinh giản hơn nếu yêu cầu quá cồng kềnh
       ▼
[Bước 4: Xác nhận với Người dùng]
       │ Đặt câu hỏi súc tích và chỉ bắt đầu code khi đã đồng thuận
```

### Bước 1: Nêu Rõ Giả Định (State Assumptions Explicitly)
- Nêu rõ những gì bạn đang giả định về: mô hình dữ liệu, quyền hạn người dùng (RBAC: `STUDENT`, `INSTRUCTOR`, `ADMIN`), các mã lỗi trả về (RFC 7807) và các dependency liên quan.
- *Ví dụ:* "Em đang giả định rằng API này chỉ dành cho Học viên đã ghi danh (Enrollment status = `ACTIVE`), và nếu chưa ghi danh thì API sẽ trả về HTTP 403 Forbidden."

### Bước 2: Trình Bày Phương Án & Đánh Đổi (Surface Trade-offs)
- Không âm thầm chọn một cách cài đặt phức tạp. Hãy đưa ra các lựa chọn:
  - **Phương án A (Tinh gọn nhất):** Ít code nhất, triển khai nhanh, phù hợp hiện tại.
  - **Phương án B (Mở rộng hơn):** Đòi hỏi thêm bảng hoặc event, phù hợp khi tải rất lớn.
- Nêu rõ trade-off: Tốc độ xử lý vs Tính nhất quán (Eventual Consistency) vs Độ phức tạp hạ tầng.

### Bước 3: Phản Biện Khi Thấy Có Cách Đơn Giản Hơn (Push Back When Warranted)
- Nếu người dùng yêu cầu một công nghệ hoặc pattern quá phức tạp cho một bài toán nhỏ (ví dụ: dùng Saga Orchestrator cho luồng ghi danh 2 bước), hãy lịch sự đề xuất giải pháp đơn giản hơn (ví dụ: choreography event + Outbox pattern per ADR-002).

### Bước 4: Dừng Lại & Đặt Câu Hỏi (Stop & Ask Clarifications)
- Đưa ra tối đa 2 - 3 câu hỏi trúng đích để chốt quyết định thiết kế. Chờ người dùng trả lời rồi mới tiến hành lập kế hoạch chi tiết hoặc viết mã.

---

## 4. Ví Dụ Minh Họa Trong Đồ Án LMS

### ❌ Trường hợp AI Không "Think Before Coding"
> **Người dùng:** "Làm tính năng thống kê tiến độ học tập cho sinh viên."

*AI âm thầm làm:*
- Tự tạo một bảng mới `student_statistics_summary` trong database.
- Tự viết một cron job chạy mỗi 5 phút quét toàn bộ database để tính toán.
- Tự inject RabbitMQ event mỗi giây.
*Hậu quả:* Thừa thãi, gây nghẽn database, sai lệch với thiết kế `curriculum progress tree` có sẵn trong `Enrollment Service`.

### ✅ Cách Ứng Xử Chuẩn Của `think-before-coding`
*AI phản hồi:*
> "Trước khi bắt tay vào triển khai tính năng thống kê tiến độ học tập, em đã rà soát `DES-SRV-04` (Enrollment Service) và thấy có 2 phương án:
> 
> 1. **Phương án 1 (Khuyến nghị - Tinh gọn):** Tính toán trực tiếp on-the-fly dựa trên bảng `enrollments` và `lesson_progress` hiện có:
>    - *Ưu điểm:* Không cần tạo bảng mới, không lo bất đồng bộ dữ liệu, chỉ cần 1 câu query có index `(student_id, course_id)`.
>    - *Đánh đổi:* Phù hợp với số lượng bài học dưới 500 bài/khóa.
> 2. **Phương án 2 (Đệm Redis Cache):** Lưu trường `completed_lessons_count / total_lessons_count` ngay trên bản ghi `enrollments` và cache kết quả vào Redis với TTL 10 phút:
>    - *Ưu điểm:* Tốc độ phản hồi cực nhanh (<5ms).
>    - *Đánh đổi:* Cần cập nhật trường này mỗi khi học viên hoàn thành bài học.
> 
> Anh muốn đi theo **Phương án 1** trước để giữ hệ thống đơn giản nhất, hay muốn dùng **Phương án 2** luôn ạ?"

---

## 5. Tiêu Chuẩn Nghiệm Thu Kỹ Năng (Smell Test)
- [ ] Không có bất kỳ dòng code suy đoán nào được viết ra khi chưa rõ yêu cầu.
- [ ] Mọi giả định kỹ thuật đều được viết rõ ràng bằng văn bản cho người dùng thấy.
- [ ] Người dùng luôn có quyền quyết định hướng đi trước khi AI triển khai.
