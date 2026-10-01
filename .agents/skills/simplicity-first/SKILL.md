---
name: simplicity-first
description: Enforces minimal code, zero premature abstractions, and no speculative configurability. Trigger when writing or reviewing code to ensure the simplest senior-grade solution.
license: MIT
---

# Simplicity First — Kỹ Năng Tối Giản Mã Nguồn & Chống Phức Tạp Hóa

> Trụ cột số 2 trong bộ nguyên tắc Andrej Karpathy: **"Lượng code tối thiểu giải quyết bài toán. Tuyệt đối không suy đoán tương lai (YAGNI)."**

---

## 1. Mục Đích & Vai Trò (Purpose & Role)

Kỹ năng này là "vũ khí" chống lại căn bệnh nguy hiểm nhất của AI: **Over-engineering** — xu hướng viết 1.000 dòng code khi chỉ cần 100 dòng, vẽ ra hàng loạt tầng abstraction, design pattern rập khuôn, interface không cần thiết và cấu hình linh hoạt viển vông mà không ai yêu cầu.

---

## 2. Các Điều Cấm Kỵ Tuyệt Đối (Anti-Patterns to Eliminate)

1. **Cấm trừu tượng hóa cho code dùng 1 lần (Single-Use Abstractions):**
   - Không tạo `interface` nếu chỉ có **duy nhất 1 class** `Impl`. Viết thẳng class Service/Component cụ thể. Khi nào thực sự có triển khai thứ 2, lúc đó mới refactor tách interface.
2. **Cấm cấu hình suy đoán (Speculative Configurability):**
   - Không viết code "để sau này dễ đổi DB sang MongoDB", "để sau này cắm thêm Kafka". Dự án đã chốt PostgreSQL 15+ và RabbitMQ 3.12+ (xem `lms-project-context.md`). Hãy dùng các tính năng native tốt nhất của chúng.
3. **Cấm bọc DTO/Mapper quá nhiều tầng:**
   - Tránh việc: `RequestDTO -> IntermediateDTO -> DomainModel -> Entity -> PersistenceDTO -> ResponseDTO`. Giữ luồng thẳng: `RequestDTO -> Entity/Domain -> ResponseDTO`.
4. **Cấm bẫy lỗi cho các kịch bản bất khả thi:**
   - Không viết hàng chục khối `try-catch` lồng nhau để bắt những exception không bao giờ xảy ra trong luồng nội bộ. Hãy để Spring Boot Global Exception Handler (`@RestControllerAdvice`) xử lý tập trung theo chuẩn RFC 7807 (ADR-009).
5. **Quy tắc 200 dòng vs 50 dòng:**
   - Nếu bạn viết ra 200 dòng code mà bài toán có thể giải quyết thanh thoát bằng 50 dòng, bạn **bắt buộc phải xóa đi viết lại**.

---

## 3. Khi Nào Kích Hoạt Kỹ Năng Này (When to Activate)

- Khi đang viết mới một Service, Controller, Entity hoặc Hook/Component.
- Khi đang chuẩn bị áp dụng một Design Pattern phức tạp (Factory, Strategy, Visitor, Decorator).
- Khi review mã nguồn: Thấy code dài dòng, khó hiểu hoặc có quá nhiều class con chỉ làm nhiệm vụ ủy quyền (pass-through).
- Khi người dùng yêu cầu: "Hãy viết code thật đơn giản, ngắn gọn, dễ bảo trì".

---

## 4. Bảng So Sánh Mã Nguồn: Cũ vs. Mới Trong Spring Boot & React

### Ví dụ 1: Xử lý Đánh dấu Bài học Hoàn thành (LMS Course Service / Java 21)

#### ❌ Phức tạp hóa quá mức (Bloated Construction):
```java
// Tạo 1 Interface, 1 Abstract Class, 1 Factory, 1 Impl và 3 DTOs chỉ để đổi status
public interface LessonCompletionHandler<T extends LessonContent> {
    CompletionResult handle(T content, CompletionContext context);
}
public abstract class AbstractLessonCompletionHandler<T extends LessonContent> implements LessonCompletionHandler<T> { ... }
public class VideoLessonCompletionHandler extends AbstractLessonCompletionHandler<VideoContent> { ... }
public class LessonCompletionFactory {
    public LessonCompletionHandler<?> getHandler(LessonType type) { ... }
}
// Hơn 150 dòng code chỉ để cập nhật trạng thái
```

#### ✅ Chuẩn Simplicity First (Minimal & Clean):
```java
// Đúng 1 phương thức xử lý trực tiếp trong LessonProgressService
@Transactional
public LessonProgressResponse completeLesson(UUID studentId, UUID lessonId, int watchedSeconds) {
    Lesson lesson = lessonRepository.findById(lessonId)
        .orElseThrow(() -> new ResourceNotFoundException("Lesson not found: " + lessonId));
    
    boolean isPassed = lesson.getType() == LessonType.VIDEO 
        ? (watchedSeconds >= lesson.getDurationSeconds() * 0.9) // Rule BR-PROGRESS: >= 90%
        : true; // Reading lesson complete on click

    LessonProgress progress = progressRepository.findByStudentIdAndLessonId(studentId, lessonId)
        .orElseGet(() -> new LessonProgress(studentId, lessonId));
    
    progress.markCompleted(isPassed);
    progressRepository.save(progress);

    return LessonProgressResponse.from(progress);
}
```
*Kết quả:* Giảm từ 150 dòng và 5 files xuống **1 file duy nhất với ~25 dòng code**, đọc hiểu ngay lập tức, debug dễ dàng.

---

### Ví dụ 2: Gọi API trên Frontend React (TypeScript)

#### ❌ Over-engineering:
```typescript
// Tạo 1 generic abstract repository class, 1 custom event emitter, 3 custom hooks
class BaseApiRepository<T, ID> { ... }
class CourseApiRepository extends BaseApiRepository<Course, string> { ... }
const useCourseRepositoryWithAutoRetryAndCacheContext = () => { ... }
```

#### ✅ Simplicity First:
```typescript
// 1 custom hook ngắn gọn với TanStack Query / fetch:
export function useCourse(courseId: string) {
  return useQuery({
    queryKey: ['course', courseId],
    queryFn: () => apiClient.get<CourseResponse>(`/api/v1/courses/${courseId}`).then(res => res.data),
  });
}
```

---

## 5. Bài Kiểm Tra Đánh Giá Của Senior Engineer (The Senior Smell Test)

Trước khi gửi code cho người dùng, tự vấn 3 câu hỏi:
1. *"Một lập trình viên mới vào dự án có hiểu được đoạn code này trong 2 phút không?"* $\rightarrow$ Nếu phải mất 15 phút mở 6 files khác nhau để hiểu, hãy làm phẳng nó lại.
2. *"Đoạn code này có class nào chỉ đơn thuần chuyển tiếp dữ liệu mà không mang logic nghiệp vụ nào không?"* $\rightarrow$ Nếu có, hãy xóa bỏ tầng trung gian đó.
3. *"Các tham số/thuộc tính này có phục vụ trực tiếp cho tính năng hiện tại không?"* $\rightarrow$ Nếu là dự trù cho tương lai, hãy xóa ngay lập tức.
