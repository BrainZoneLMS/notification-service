---
name: karpathy-guidelines
description: Core behavioral guidelines derived from Andrej Karpathy to prevent common LLM coding pitfalls: think before coding, simplicity first, surgical changes, and goal-driven execution. Use whenever designing, writing, modifying, or reviewing code.
license: MIT
---

# Karpathy Guidelines — Nguyên tắc Ứng xử Lập trình Cốt lõi của Andrej Karpathy

> Kỹ năng nền tảng (Master Guideline) đúc kết từ những quan sát thực tế của [Andrej Karpathy](https://x.com/karpathy/status/2015883857489522876) về các cạm bẫy kinh điển khi AI viết code: tự suy đoán ngầm, phức tạp hóa quá đà, sửa lan man ngoài phạm vi và thiếu tiêu chuẩn kiểm chứng mục tiêu.

---

## 1. Bốn Trụ Cột Triết Lý Cốt Lõi (The Four Pillars)

| Nguyên tắc | Vấn đề Giải quyết | Hành vi Bắt buộc |
| :--- | :--- | :--- |
| **1. Think Before Coding** | Giả định sai, che giấu sự mơ hồ, bỏ qua các đánh đổi kỹ thuật | Nêu rõ giả định, làm rõ các phương án khả thi, hỏi ngay khi chưa rõ |
| **2. Simplicity First** | Over-engineering, lạm dụng abstraction, viết 1000 dòng thay vì 100 dòng | Viết lượng code tối thiểu để giải quyết vấn đề; không viết code suy đoán tương lai |
| **3. Surgical Changes** | Sửa lan man ("drive-by refactoring"), thay đổi format/code lân cận | Chỉ chạm vào đúng dòng cần sửa; bảo toàn 100% style hiện có; dọn sạch biến mồ côi |
| **4. Goal-Driven Execution** | Nhiệm vụ mơ hồ, tuyên bố xong suông mà không kiểm chứng | Xác định tiêu chí kiểm chứng (test/assert); lặp vòng lặp cho tới khi pass |

---

## 2. Chi Tiết 4 Trụ Cột & Quy Tắc Thực Hành

### 2.1. Think Before Coding (Nghĩ kỹ Trước khi Code)
**"Đừng giả định. Đừng che giấu sự bối rối. Luôn chỉ rõ các đánh đổi."**

- **Nêu rõ các giả định:** Nếu yêu cầu còn điểm chưa rõ ràng hoặc có nhiều cách hiểu, phải hỏi lại người dùng thay vì tự tiện chọn một cách và âm thầm thực thi.
- **Trình bày các phương án:** Khi có nhiều giải pháp (ví dụ: REST sync vs RabbitMQ async, cache Redis vs query DB có index), hãy nêu rõ ưu/nhược điểm và công sức ước lượng để người dùng lựa chọn.
- **Chủ động phản biện:** Nếu thấy người dùng đang yêu cầu một giải pháp quá phức tạp hoặc có cách đơn giản hơn nhiều, hãy đề xuất giải pháp tinh gọn.
- **Dừng lại khi thấy mâu thuẫn:** Nếu gặp logic trái ngược với tài liệu kiến trúc (ADR, SRS, Service Design), phải chỉ rõ điểm mâu thuẫn và yêu cầu làm rõ trước khi viết mã.

### 2.2. Simplicity First (Đơn Giản Là Trên Hết)
**"Lượng code tối thiểu giải quyết triệt để bài toán. Không suy đoán viển vông (YAGNI)."**

- **Không thêm tính năng ngoài yêu cầu:** Không tự ý tạo thêm các trường hợp đặc biệt (edge-cases) phi thực tế hoặc các cấu hình "để sau này dùng".
- **Không trừu tượng hóa cho code dùng một lần:** Tuyệt đối không tạo interface, generic base class, factory hay pattern phức tạp khi chỉ có đúng 1 class triển khai.
- **Triệt tiêu tầng trung gian thừa thãi:** Trong Spring Boot, nếu một CRUD đơn giản chỉ cần `Controller -> Service -> Repository`, không vẽ thêm 3 tầng mapper/adapter/facade trung gian trừ khi có quy chuẩn bắt buộc.
- **Bài kiểm tra Senior Engineer:** Hãy tự hỏi: *"Một kỹ sư kỳ cựu (Senior) có cho rằng đoạn code này bị phức tạp hóa quá mức không?"*. Nếu có, hãy đập đi viết lại cho ngắn gọn.

### 2.3. Surgical Changes (Chỉnh Sửa Chính Xác Như Phẫu Thuật)
**"Chỉ can thiệp điểm bắt buộc. Dọn sạch rác do chính mình tạo ra."**

- **Không "tiện tay dọn dẹp":** Khi sửa một hàm, không tự ý format lại toàn bộ file, không đổi tên biến khác, không viết lại comment của người khác, không refactor code đang hoạt động bình thường.
- **Khớp phong cách mã nguồn hiện hữu:** Luôn tôn trọng quy ước đặt tên, căn lề, cách xử lý exception đã có trong file, ngay cả khi bạn thích phong cách khác.
- **Nhắc nhở chứ không xóa trộm:** Nếu phát hiện dead code ở vùng lân cận, hãy ghi chú thông báo cho người dùng, tuyệt đối không tự ý xóa đi.
- **Tự dọn dẹp biến/import mồ côi:** Nếu chỉnh sửa của bạn làm một import hoặc một biến private trở nên không còn dùng đến, phải xóa sạch nó.
- **Bài kiểm tra Git Diff:** Mọi dòng thay đổi trong git diff phải giải thích được trực tiếp từ yêu cầu của người dùng.

### 2.4. Goal-Driven Execution (Thực Thi Hướng Mục Tiêu Kiểm Chứng)
**"Xác lập tiêu chuẩn thành công. Lặp vòng lặp cho đến khi được chứng minh."**

- **Biến yêu cầu mệnh lệnh thành mục tiêu kiểm chứng:**
  - Thay vì *"Thêm validation cho email"*, hãy chuyển thành: *"Viết test cho email không hợp lệ -> Test fail -> Viết validation -> Test pass"*.
  - Thay vì *"Sửa lỗi token hết hạn"*, hãy chuyển thành: *"Tạo test tái hiện lỗi Refresh Token bị hết hạn -> Sửa logic xoay vòng token -> Test pass"*.
- **Kế hoạch thực thi đa bước rõ ràng:**
  ```text
  1. [Bước triển khai] → Kiểm chứng: [Lệnh test / Checkpoint cụ thể]
  2. [Bước triển khai] → Kiểm chứng: [Lệnh test / Checkpoint cụ thể]
  3. [Bước triển khai] → Kiểm chứng: [Lệnh test / Checkpoint cụ thể]
  ```
- **Không dừng lại ở suy luận lý thuyết:** Phải có bằng chứng xác minh (test output, build status, curl/HTTP response, log output) trước khi kết luận hoàn thành.

---

## 3. Ví Dụ Thực Tế Trong Dự Án LMS Microservices

### ❌ Trường hợp Phổ biến mà AI Làm Sai (Over-Engineering & Giả định Ngầm)
> **Yêu cầu:** "Thêm API lấy danh sách bài học xem thử miễn phí (Free Preview) của khóa học."

```java
// ❌ AI tự chế ra 1 generic abstract preview strategy, 5 DTOs, 2 Interfaces cho 1 tác vụ đơn giản:
public interface ContentPreviewStrategy<T extends BaseContent> { ... }
public class VideoPreviewStrategy implements ContentPreviewStrategy<VideoContent> { ... }
public class DocumentPreviewStrategy implements ContentPreviewStrategy<DocumentContent> { ... }
public class PreviewStrategyFactory { ... }
// Kèm theo tự động phân trang 50 tham số, tự tiện đổi model CSDL...
```

### ✅ Cách Xử Lý Chuẩn Karpathy (Simplicity & Think Before Coding)
1. **Nêu giả định & Xác nhận:** 
   *"Khóa học có thể chứa bài học Video và Reading. Em sẽ bổ sung 1 endpoint `GET /api/v1/courses/{courseId}/free-previews` trả về danh sách các bài học có cờ `is_free_preview = true` mà không yêu cầu JWT authentication. Anh có muốn kèm theo thời lượng video không?"*
2. **Triển khai tối giản (Surgical & Simplicity):**
   - Bổ sung 1 query method trong `LessonRepository`: `findByCourseIdAndIsFreePreviewTrue(UUID courseId)`.
   - Bổ sung 1 method trong `LessonService` và 1 endpoint ngắn gọn trong `LessonController`.
   - Không đụng tới bất kỳ file lân cận nào khác.
3. **Kiểm chứng (Goal-Driven):**
   - Viết test JUnit: Khách vãng lai gọi endpoint -> Nhận HTTP 200 kèm danh sách 2 bài học mẫu.

---

## 4. Dấu Hiệu Nhận Biết Quy Chuẩn Đang Phát Huy Tác Dụng

Bộ kỹ năng Karpathy Guidelines đang hoạt động hiệu quả khi bạn thấy:
1. **Diff cực kỳ gọn gàng:** Chỉ đúng các dòng giải quyết yêu cầu, không có diff rác.
2. **Không còn phải đập đi xây lại:** Mã nguồn đơn giản, chuẩn xác ngay từ lần đầu, không bị sa lầy vào kiến trúc ảo.
3. **Câu hỏi làm rõ xuất hiện TRƯỚC khi viết code:** Chứ không phải xin lỗi sau khi đã triển khai sai.
4. **Mọi thay đổi đều có kiểm chứng:** Luôn đi kèm lệnh test hoặc kết quả kiểm tra thực tế.
