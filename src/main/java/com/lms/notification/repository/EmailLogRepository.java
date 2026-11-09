package com.lms.notification.repository;

import com.lms.notification.model.entity.EmailLog;
import com.lms.notification.model.enums.EmailStatus;
import org.springframework.data.jpa.repository.JpaRepository;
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
     * Lấy danh sách email bị lỗi có số lần thử lại nhỏ hơn ngưỡng tối đa để retry.
     */
    List<EmailLog> findByStatusAndRetryCountLessThan(EmailStatus status, int maxRetries);

    /**
     * Tra cứu nhật ký gửi email dựa trên eventId kích hoạt.
     */
    Optional<EmailLog> findByEventId(UUID eventId);

    /**
     * Đếm số lượng email theo trạng thái gửi (PENDING, SENT, FAILED).
     */
    long countByStatus(EmailStatus status);
}
