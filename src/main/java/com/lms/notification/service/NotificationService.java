package com.lms.notification.service;

import com.lms.common.dto.api.PageResponse;
import com.lms.notification.model.dto.request.NotificationFilterRequest;
import com.lms.notification.model.dto.response.MarkAllReadResponse;
import com.lms.notification.model.dto.response.NotificationResponse;
import com.lms.notification.model.dto.response.UnreadCountResponse;
import com.lms.notification.model.entity.Notification;
import com.lms.notification.model.enums.NotificationType;

import java.util.Map;
import java.util.UUID;

/**
 * Service quản lý thông báo trong ứng dụng (In-app Notification Center - UC-COM-06).
 */
public interface NotificationService {

    /**
     * Lấy danh sách thông báo cá nhân phân trang, hỗ trợ lọc theo trạng thái đọc và danh mục.
     */
    PageResponse<NotificationResponse> getNotifications(UUID userId, NotificationFilterRequest request);

    /**
     * Xem chi tiết một thông báo cá nhân theo ID, kiểm tra quyền sở hữu (BR-NOTIF-01).
     */
    NotificationResponse getNotificationById(UUID notificationId, UUID userId);

    /**
     * Đánh dấu một thông báo là đã đọc (isRead = true) và xóa cache Redis.
     */
    NotificationResponse markAsRead(UUID notificationId, UUID userId);

    /**
     * Đánh dấu toàn bộ thông báo chưa đọc của tài khoản hiện tại thành đã đọc (Edge Case 2).
     */
    MarkAllReadResponse markAllAsRead(UUID userId);

    /**
     * Xóa mềm một thông báo khỏi hộp thư cá nhân (BR-NOTIF-06).
     */
    NotificationResponse deleteNotification(UUID notificationId, UUID userId);

    /**
     * Lấy số lượng thông báo chưa đọc kết hợp bộ đệm Redis Cache-Aside (TTL 1 giờ).
     */
    UnreadCountResponse getUnreadCount(UUID userId);

    /**
     * Tạo mới một thông báo in-app (dành cho Event Listeners hoặc internal caller).
     */
    Notification createInAppNotification(UUID userId, NotificationType type, String title, String message, Map<String, Object> data);
}
