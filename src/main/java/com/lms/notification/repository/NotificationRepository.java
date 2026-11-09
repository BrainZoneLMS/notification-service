package com.lms.notification.repository;

import com.lms.notification.model.entity.Notification;
import com.lms.notification.model.enums.NotificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Tầng truy xuất dữ liệu cho bảng notifications (In-app Notification Center).
 * Tự động loại trừ các bản ghi đã xóa mềm nhờ @SQLRestriction("is_deleted = false").
 */
@Repository
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    /**
     * Lấy danh sách thông báo của một người dùng theo phân trang.
     */
    Page<Notification> findByUserId(UUID userId, Pageable pageable);

    /**
     * Lấy danh sách thông báo có lọc theo trạng thái đọc (isRead).
     */
    Page<Notification> findByUserIdAndIsRead(UUID userId, boolean isRead, Pageable pageable);

    /**
     * Lấy danh sách thông báo có lọc theo danh mục nghiệp vụ (type).
     */
    Page<Notification> findByUserIdAndType(UUID userId, NotificationType type, Pageable pageable);

    /**
     * Lấy danh sách thông báo kết hợp cả loại (type) và trạng thái đọc (isRead).
     */
    Page<Notification> findByUserIdAndTypeAndIsRead(UUID userId, NotificationType type, boolean isRead, Pageable pageable);

    /**
     * Đếm số lượng thông báo chưa đọc của người dùng (phục vụ unread badge icon).
     */
    long countByUserIdAndIsReadFalse(UUID userId);

    /**
     * Đếm tổng số lượng thông báo chưa đọc trên toàn hệ thống (phục vụ metrics).
     */
    long countByIsReadFalse();

    /**
     * Tìm thông báo theo ID và đối chiếu đúng quyền sở hữu của userId (BR-NOTIF-01).
     */
    Optional<Notification> findByNotificationIdAndUserId(UUID notificationId, UUID userId);

    /**
     * Đánh dấu toàn bộ thông báo chưa đọc của người dùng thành đã đọc trước mốc thời gian yêu cầu (Edge Case 2).
     */
    @Modifying
    @Query("UPDATE Notification n SET n.isRead = true, n.readAt = CURRENT_TIMESTAMP, n.updatedAt = CURRENT_TIMESTAMP " +
           "WHERE n.userId = :userId AND n.isRead = false AND n.createdAt <= :requestTime")
    int markAllAsReadByUserIdBefore(@Param("userId") UUID userId, @Param("requestTime") Instant requestTime);

    /**
     * Đánh dấu toàn bộ thông báo chưa đọc của người dùng thành đã đọc.
     */
    @Modifying
    @Query("UPDATE Notification n SET n.isRead = true, n.readAt = CURRENT_TIMESTAMP, n.updatedAt = CURRENT_TIMESTAMP " +
           "WHERE n.userId = :userId AND n.isRead = false")
    int markAllAsReadByUserId(@Param("userId") UUID userId);

    /**
     * Dọn dẹp vật lý các bản ghi đã xóa mềm vượt quá ngưỡng thời gian quy định (BR-NOTIF-06).
     */
    @Modifying
    @Query(value = "DELETE FROM notifications WHERE is_deleted = true AND deleted_at < :threshold", nativeQuery = true)
    int purgeDeletedNotificationsBefore(@Param("threshold") Instant threshold);
}
