package com.lms.notification.controller;

import com.lms.notification.model.entity.Notification;
import com.lms.notification.model.entity.NotificationTemplate;
import com.lms.notification.model.enums.NotificationType;
import com.lms.notification.repository.NotificationRepository;
import com.lms.notification.repository.NotificationTemplateRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "Notification APIs", description = "Các API kiểm thử và quản lý thông báo, email, templates")
public class NotificationController {

    private final NotificationRepository notificationRepository;
    private final NotificationTemplateRepository templateRepository;
    private final Optional<StringRedisTemplate> redisTemplate;
    private final Optional<JavaMailSender> mailSender;

    @GetMapping
    @Operation(summary = "Lấy danh sách thông báo", description = "Lấy danh sách thông báo hỗ trợ lọc theo userId, isRead và phân trang")
    public ResponseEntity<Map<String, Object>> getNotifications(
            @Parameter(description = "User ID (ưu tiên header X-User-Id từ API Gateway)")
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @Parameter(description = "User ID (query param khi test qua Swagger/Postman)")
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) Boolean isRead,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        UUID targetUserId = headerUserId != null ? headerUserId : userId;
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<Notification> result;
        if (targetUserId != null) {  
            if (isRead != null) {
                result = notificationRepository.findByUserIdAndIsRead(targetUserId, isRead, pageable);
            } else {
                result = notificationRepository.findByUserId(targetUserId, pageable);
            }
        } else {
            result = notificationRepository.findAll(pageable);
        }

        Map<String, Object> response = new HashMap<>();
        response.put("status", "SUCCESS");
        response.put("totalElements", result.getTotalElements());
        response.put("totalPages", result.getTotalPages());
        response.put("currentPage", result.getNumber());
        response.put("data", result.getContent());

        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết một thông báo theo ID")
    public ResponseEntity<Map<String, Object>> getNotificationById(@PathVariable UUID id) {
        return notificationRepository.findById(id)
                .map(notif -> {
                    Map<String, Object> res = new HashMap<>();
                    res.put("status", "SUCCESS");
                    res.put("data", notif);
                    return ResponseEntity.ok(res);
                })
                .orElseGet(() -> {
                    Map<String, Object> err = new HashMap<>();
                    err.put("status", "NOT_FOUND");
                    err.put("message", "Không tìm thấy thông báo với ID: " + id);
                    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(err);
                });
    }

    @PostMapping
    @Operation(summary = "Tạo thông báo mới (Test API)", description = "Lưu một thông báo mới vào PostgreSQL notification_db")
    public ResponseEntity<Map<String, Object>> createNotification(@RequestBody CreateNotificationRequest request) {
        UUID userId = request.userId() != null ? request.userId() : UUID.randomUUID();
        NotificationType type = request.type() != null ? request.type() : NotificationType.SYSTEM;

        Notification notification = Notification.builder()
                .userId(userId)
                .type(type)
                .title(request.title() != null ? request.title() : "Thông báo thử nghiệm")
                .message(request.message() != null ? request.message() : "Nội dung thông báo kiểm thử kết nối hạ tầng.")
                .data(request.data() != null ? request.data() : Map.of("source", "manual_test"))
                .isRead(false)
                .isDeleted(false)
                .build();

        Notification saved = notificationRepository.save(notification);

        // Cập nhật hoặc xóa cache unread count trong Redis (nếu Redis khả dụng)
        redisTemplate.ifPresent(redis -> {
            try {
                String cacheKey = "notification:unread:" + userId;
                redis.delete(cacheKey);
            } catch (Exception ex) {
                log.warn("Không thể xóa cache Redis: {}", ex.getMessage());
            }
        });

        Map<String, Object> response = new HashMap<>();
        response.put("status", "SUCCESS");
        response.put("message", "Đã tạo thông báo thành công!");
        response.put("data", saved);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Đánh dấu thông báo là đã đọc")
    public ResponseEntity<Map<String, Object>> markAsRead(@PathVariable UUID id) {
        return notificationRepository.findById(id)
                .map(notif -> {
                    notif.setRead(true);
                    notif.setReadAt(Instant.now());
                    Notification updated = notificationRepository.save(notif);

                    redisTemplate.ifPresent(redis -> {
                        try {
                            redis.delete("notification:unread:" + updated.getUserId());
                        } catch (Exception ignored) {}
                    });

                    Map<String, Object> res = new HashMap<>();
                    res.put("status", "SUCCESS");
                    res.put("data", updated);
                    return ResponseEntity.ok(res);
                })
                .orElseGet(() -> {
                    Map<String, Object> err = new HashMap<>();
                    err.put("status", "NOT_FOUND");
                    err.put("message", "Không tìm thấy thông báo.");
                    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(err);
                });
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Xóa mềm thông báo")
    public ResponseEntity<Map<String, Object>> deleteNotification(@PathVariable UUID id) {
        return notificationRepository.findById(id)
                .map(notif -> {
                    notif.setDeleted(true);
                    notif.setDeletedAt(Instant.now());
                    notificationRepository.save(notif);

                    Map<String, Object> res = new HashMap<>();
                    res.put("status", "SUCCESS");
                    res.put("message", "Đã xóa mềm thông báo ID: " + id);
                    return ResponseEntity.ok(res);
                })
                .orElseGet(() -> {
                    Map<String, Object> err = new HashMap<>();
                    err.put("status", "NOT_FOUND");
                    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(err);
                });
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Đếm số thông báo chưa đọc (kết hợp Redis Cache)")
    public ResponseEntity<Map<String, Object>> getUnreadCount(
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @RequestParam(required = false) UUID userId
    ) {
        UUID targetUserId = headerUserId != null ? headerUserId : userId;
        if (targetUserId == null) {
            Map<String, Object> err = new HashMap<>();
            err.put("status", "BAD_REQUEST");
            err.put("message", "Vui lòng truyền userId qua query param hoặc header X-User-Id.");
            return ResponseEntity.badRequest().body(err);
        }

        String cacheKey = "notification:unread:" + targetUserId;
        Long count = null;

        if (redisTemplate.isPresent()) {
            try {
                String cachedVal = redisTemplate.get().opsForValue().get(cacheKey);
                if (cachedVal != null) {
                    count = Long.parseLong(cachedVal);
                }
            } catch (Exception ex) {
                log.warn("Lỗi đọc cache Redis: {}", ex.getMessage());
            }
        }

        if (count == null) {
            count = notificationRepository.countByUserIdAndIsReadFalse(targetUserId);
            Long finalCount = count;
            redisTemplate.ifPresent(redis -> {
                try {
                    redis.opsForValue().set(cacheKey, String.valueOf(finalCount));
                } catch (Exception ignored) {}
            });
        }

        Map<String, Object> response = new HashMap<>();
        response.put("status", "SUCCESS");
        response.put("userId", targetUserId);
        response.put("unreadCount", count);

        return ResponseEntity.ok(response);
    }

    @GetMapping("/templates")
    @Operation(summary = "Xem danh sách mẫu thông báo / Email đã seed trong CSDL")
    public ResponseEntity<Map<String, Object>> getTemplates() {
        List<NotificationTemplate> templates = templateRepository.findAll();
        Map<String, Object> response = new HashMap<>();
        response.put("status", "SUCCESS");
        response.put("total", templates.size());
        response.put("data", templates);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/test-email")
    @Operation(summary = "Gửi email kiểm thử qua Mailpit / SMTP", description = "Kiểm tra tính năng phát tán email đến Mailpit (port 1025, xem thư tại port 8025)")
    public ResponseEntity<Map<String, Object>> sendTestEmail(@RequestBody SendEmailTestRequest request) {
        if (mailSender.isEmpty()) {
            Map<String, Object> err = new HashMap<>();
            err.put("status", "ERROR");
            err.put("message", "Dịch vụ MailSender chưa được cấu hình.");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(err);
        }

        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setTo(request.to() != null ? request.to() : "test-student@lms.com");
            msg.setSubject(request.subject() != null ? request.subject() : "Thư thử nghiệm từ LMS Notification Service");
            msg.setText(request.content() != null ? request.content() : "Đây là thư thử nghiệm gửi từ hệ thống LMS Notification Service.");
            msg.setFrom("noreply@lms.com");

            mailSender.get().send(msg);

            Map<String, Object> response = new HashMap<>();
            response.put("status", "SUCCESS");
            response.put("message", "Đã gửi email thử nghiệm thành công! Hãy mở http://localhost:8025 để xem hộp thư Mailpit.");
            response.put("to", msg.getTo());
            response.put("subject", msg.getSubject());
            return ResponseEntity.ok(response);
        } catch (Exception ex) {
            log.error("Lỗi gửi email test: {}", ex.getMessage(), ex);
            Map<String, Object> err = new HashMap<>();
            err.put("status", "ERROR");
            err.put("message", "Lỗi gửi email: " + ex.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(err);
        }
    }

    public record CreateNotificationRequest(
            UUID userId,
            NotificationType type,
            String title,
            String message,
            Map<String, Object> data
    ) {}

    public record SendEmailTestRequest(
            String to,
            String subject,
            String content
    ) {}
}
