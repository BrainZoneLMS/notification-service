package com.lms.notification.repository;

import com.lms.notification.model.entity.EmailLog;
import com.lms.notification.model.enums.EmailStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Tầng truy xuất dữ liệu cho bảng email_logs (Nhật ký gửi email giao dịch).
 */
@Repository
public interface EmailLogRepository extends JpaRepository<EmailLog, UUID> {

    /**
     * Lấy danh sách email bị lỗi theo batch giới hạn, có số lần thử lại nhỏ hơn ngưỡng tối đa để retry.
     */
    List<EmailLog> findByStatusAndRetryCountLessThan(EmailStatus status, int maxRetries, Pageable pageable);

    /**
     * Chiếm quyền xử lý lại bản ghi email theo hướng atomic (FAILED -> PENDING) để tránh trùng lặp giữa nhiều worker.
     */
    @Modifying
    @Query("UPDATE EmailLog e SET e.status = com.lms.notification.model.enums.EmailStatus.PENDING " +
           "WHERE e.emailLogId = :emailLogId AND e.status = com.lms.notification.model.enums.EmailStatus.FAILED " +
           "AND e.retryCount < :maxRetries")
    int claimFailedEmailForRetry(@Param("emailLogId") UUID emailLogId, @Param("maxRetries") int maxRetries);

    /**
     * Tra cứu nhật ký gửi email dựa trên eventId kích hoạt.
     */
    Optional<EmailLog> findByEventId(UUID eventId);

    /**
     * Đếm số lượng email theo trạng thái gửi (PENDING, SENT, FAILED).
     */
    long countByStatus(EmailStatus status);
}
