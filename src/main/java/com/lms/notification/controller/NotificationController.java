package com.lms.notification.controller;

import com.lms.common.context.UserContextHolder;
import com.lms.common.dto.api.ApiResponse;
import com.lms.common.dto.api.PageResponse;
import com.lms.common.exception.UnauthorizedException;
import com.lms.notification.model.dto.request.NotificationFilterRequest;
import com.lms.notification.model.dto.response.MarkAllReadResponse;
import com.lms.notification.model.dto.response.NotificationResponse;
import com.lms.notification.model.dto.response.UnreadCountResponse;
import com.lms.notification.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * REST Controller tiếp nhận và xử lý các yêu cầu quản lý thông báo trong ứng dụng (UC-COM-06).
 * Danh tính người dùng được trích xuất ưu tiên từ Header X-User-Id do API Gateway chuyển tiếp,
 * hoặc fallback sang UserContextHolder từ lms-common.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "Notification APIs", description = "Các API quản lý hộp thư thông báo in-app (UC-COM-06)")
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    @Operation(summary = "Lấy danh sách thông báo cá nhân",
               description = "Lấy danh sách thông báo phân trang, hỗ trợ lọc theo isRead và danh mục type")
    public ResponseEntity<ApiResponse<PageResponse<NotificationResponse>>> getNotifications(
            @Parameter(description = "Header X-User-Id do API Gateway chuyển tiếp")
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @Valid @ModelAttribute NotificationFilterRequest request
    ) {
        UUID currentUserId = resolveUserId(headerUserId);
        PageResponse<NotificationResponse> pageResponse = notificationService.getNotifications(currentUserId, request);
        return ResponseEntity.ok(ApiResponse.ok(pageResponse));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Đếm số thông báo chưa đọc",
               description = "Lấy số lượng thông báo chưa đọc kết hợp đệm Redis Cache-Aside để hiển thị Badge Icon")
    public ResponseEntity<ApiResponse<UnreadCountResponse>> getUnreadCount(
            @Parameter(description = "Header X-User-Id do API Gateway chuyển tiếp")
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId
    ) {
        UUID currentUserId = resolveUserId(headerUserId);
        UnreadCountResponse response = notificationService.getUnreadCount(currentUserId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết một thông báo",
               description = "Lấy thông tin chi tiết của một thông báo, kiểm tra quyền sở hữu (BR-NOTIF-01)")
    public ResponseEntity<ApiResponse<NotificationResponse>> getNotificationById(
            @PathVariable UUID id,
            @Parameter(description = "Header X-User-Id do API Gateway chuyển tiếp")
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId
    ) {
        UUID currentUserId = resolveUserId(headerUserId);
        NotificationResponse response = notificationService.getNotificationById(id, currentUserId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Đánh dấu một thông báo là đã đọc",
               description = "Cập nhật isRead = true, mốc thời gian readAt và vô hiệu hóa cache Redis")
    public ResponseEntity<ApiResponse<NotificationResponse>> markAsRead(
            @PathVariable UUID id,
            @Parameter(description = "Header X-User-Id do API Gateway chuyển tiếp")
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId
    ) {
        UUID currentUserId = resolveUserId(headerUserId);
        NotificationResponse response = notificationService.markAsRead(id, currentUserId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PatchMapping("/read-all")
    @Operation(summary = "Đánh dấu toàn bộ thông báo là đã đọc",
               description = "Đánh dấu toàn bộ thông báo chưa đọc của tài khoản hiện tại thành đã đọc (Edge Case 2)")
    public ResponseEntity<ApiResponse<MarkAllReadResponse>> markAllAsRead(
            @Parameter(description = "Header X-User-Id do API Gateway chuyển tiếp")
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId
    ) {
        UUID currentUserId = resolveUserId(headerUserId);
        MarkAllReadResponse response = notificationService.markAllAsRead(currentUserId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Xóa mềm thông báo khỏi hộp thư",
               description = "Ẩn thông báo khỏi hộp thư cá nhân theo kịch bản UC-COM-06 (BR-NOTIF-06)")
    public ResponseEntity<ApiResponse<NotificationResponse>> deleteNotification(
            @PathVariable UUID id,
            @Parameter(description = "Header X-User-Id do API Gateway chuyển tiếp")
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId
    ) {
        UUID currentUserId = resolveUserId(headerUserId);
        NotificationResponse response = notificationService.deleteNotification(id, currentUserId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * Trích xuất userId an toàn: ưu tiên HTTP Header X-User-Id, sau đó tới UserContextHolder.
     * Nếu không tìm thấy bất kỳ danh tính nào -> ném UnauthorizedException (HTTP 401).
     */
    private UUID resolveUserId(UUID headerUserId) {
        if (headerUserId != null) {
            return headerUserId;
        }

        UUID contextUserId = UserContextHolder.getUserIdAsUuid();
        if (contextUserId != null) {
            return contextUserId;
        }

        throw new UnauthorizedException("Yêu cầu chưa xác thực: thiếu định danh người dùng X-User-Id.");
    }
}
