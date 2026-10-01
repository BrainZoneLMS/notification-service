---
name: surgical-changes
description: Enforces precision edits with minimal diffs, zero drive-by refactoring, style matching, and cleanup of self-created orphan code. Trigger for bug fixes, code edits, and maintenance tasks.
license: MIT
---

# Surgical Changes — Kỹ Năng Chỉnh Sửa Mã Nguồn Chính Xác Như Phẫu Thuật

> Trụ cột số 3 trong bộ nguyên tắc Andrej Karpathy: **"Chỉ chạm vào đúng điểm cần sửa. Dọn sạch rác do chính mình tạo ra."**

---

## 1. Mục Đích & Vai Trò (Purpose & Role)

Kỹ năng này ngăn chặn thói quen "sửa 1 dòng nhưng làm hỏng cả file" của AI. Khi được giao nhiệm vụ sửa lỗi hoặc chỉnh sửa tính năng, AI thường có xu hướng:
- Tự tiện format lại toàn bộ file (làm git diff phình to từ 5 dòng lên 500 dòng).
- Sửa lại tên biến, comment hoặc logic ở các hàm lân cận theo "sở thích" cá nhân.
- Refactor những đoạn code đang chạy ổn định của dự án, vô tình tạo ra bug hồi quy (regression bugs).
- Bỏ quên các import hoặc biến mồ côi (unused variables/imports) sau khi sửa.

`surgical-changes` biến mọi thao tác chỉnh sửa thành các đường rạch phẫu thuật chuẩn xác từng ký tự.

---

## 2. Các Quy Tắc Bất Di Bất Dịch (Non-Negotiable Rules)

1. **Tuyệt đối không sửa code lân cận (Zero Drive-by Refactoring):**
   - Không được "tiện tay" sửa formatting, không đổi tên biến, không viết lại comment của người khác trong file đang sửa.
   - Nếu bạn phát hiện code cũ có mùi (code smell) hoặc dead code, hãy **ghi chú vào câu trả lời để báo cho người dùng**, tuyệt đối không tự ý xóa hay refactor.
2. **Khớp 100% phong cách mã nguồn hiện có (Match Existing Style):**
   - Tuân thủ quy ước thụt đầu dòng (indentation 2 spaces hay 4 spaces), cách đặt tên (`camelCase`, `snake_case`), cách dùng annotation của file hiện tại.
   - Dù bạn thích viết lambda hay stream API, nếu file đang dùng vòng lặp truyền thống để tối ưu hiệu năng Virtual Threads, hãy giữ nguyên phong cách đó.
3. **Tự dọn sạch code mồ côi do chính mình sinh ra (Clean Your Own Mess):**
   - Nếu việc sửa đổi của bạn làm một `import`, một biến `private`, hay một `helper method` trở nên không còn được gọi, bạn **bắt buộc phải xóa bỏ nó** trong cùng lần chỉnh sửa.
4. **Không xóa dead code có sẵn:**
   - Không xóa các hàm/biến không sử dụng đã có từ trước trong codebase nếu người dùng không yêu cầu.
5. **Đòn bẩy Git Diff:**
   - Mỗi một dòng dấu `+` (thêm) hoặc `-` (bớt) trong git diff phải liên kết trực tiếp tới câu lệnh của người dùng. Không có bất kỳ dòng diff "vô nghĩa" nào.

---

## 3. Khi Nào Kích Hoạt Kỹ Năng Này (When to Activate)

- Khi fix bug (sửa lỗi NPE, lỗi logic, lỗi truy vấn CSDL).
- Khi thêm một trường (field) mới vào Entity/DTO có sẵn.
- Khi cập nhật logic một endpoint mà không được làm vỡ các client đang dùng.
- Khi refactor có chủ đích theo yêu cầu của người dùng.
- Trước khi tạo Pull Request hoặc hoàn tất câu trả lời: Rà soát git diff xem có dòng nào thừa thãi không.

---

## 4. Minh Họa Đối Chiếu Thực Chiến

### Bài toán: Sửa lỗi tính sai thời lượng bài học Video trong LMS (`Course Service`)
> **Yêu cầu:** "Thời lượng bài học video đang tính bằng mili-giây, hãy đổi sang giây (chia cho 1000) trong hàm `calculateDuration`."

#### ❌ AI làm ẩu (Non-Surgical / Phá hoại diff):
```diff
--- a/LessonService.java
+++ b/LessonService.java
@@ -1,25 +1,18 @@
 package com.lms.course.service;
 
-import java.util.*;
-import com.lms.course.repository.LessonRepository;
-import com.lms.course.model.Lesson;
-import org.slf4j.Logger;
-import org.slf4j.LoggerFactory;
+import com.lms.course.model.Lesson;
+import com.lms.course.repository.LessonRepository;
+import java.util.UUID;
 
 public class LessonService {
-    private static final Logger log = LoggerFactory.getLogger(LessonService.class);
-    private final LessonRepository lessonRepository;
+    private final LessonRepository repo; // ❌ Tự ý đổi tên biến đang dùng!
 
-    public LessonService(LessonRepository lessonRepository) {
-        this.lessonRepository = lessonRepository;
+    public LessonService(LessonRepository repo) {
+        this.repo = repo;
     }
 
-    // Calculate lesson duration from video metadata
-    public int calculateDuration(long videoLengthMs) {
-        return (int) videoLengthMs;
+    public int calculateDuration(long videoLengthMs) { // ❌ Xóa mất comment giải thích!
+        return (int) (videoLengthMs / 1000);
     }
-
-    public void legacyMethod() { ... } // ❌ Tự tiện xóa method cũ!
 }
```
*Hậu quả:* Git diff 25 dòng! Đổi tên trường của cả class, xóa comment, xóa phương thức của đồng nghiệp, làm xung đột git merge cho cả nhóm!

#### ✅ AI thực hiện chuẩn Surgical Changes:
```diff
--- a/LessonService.java
+++ b/LessonService.java
@@ -18,3 +18,3 @@
     // Calculate lesson duration from video metadata
     public int calculateDuration(long videoLengthMs) {
-        return (int) videoLengthMs;
+        return (int) (videoLengthMs / 1000);
     }
```
*Kết quả:* **Chính xác 1 dòng duy nhất thay đổi**! 100% code xung quanh, comment, style, formatting và các method khác được bảo toàn tuyệt đối.

---

## 5. Quy Trình Rà Soát Trước Khi Xuất Code (Pre-Delivery Checklist)

Trước khi gửi thay đổi cho người dùng, AI phải tự kiểm tra:
- [ ] Mình có sửa bất kỳ dòng nào ngoài phạm vi yêu cầu không?
- [ ] Có file nào bị thay đổi chỉ vì format/indentation không? (Nếu có $\rightarrow$ revert ngay).
- [ ] Tất cả các import mới thêm vào có được sử dụng không?
- [ ] Có import nào cũ bị mồ côi do việc xóa code của mình không?
- [ ] Git diff có ở mức nhỏ nhất có thể không?
