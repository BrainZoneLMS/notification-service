package com.lms.notification.model.entity;

import com.lms.notification.model.enums.EmailStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Entity lưu nhật ký phát tán email giao dịch tự động và phục vụ cơ chế retry.
 * Khớp với bảng email_logs trong CSDL PostgreSQL notification_db (Khóa chính: email_log_id).
 */
@Entity
@Table(name = "email_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmailLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "email_log_id", updatable = false, nullable = false)
    private UUID emailLogId;

    @Column(name = "recipient_email", nullable = false, length = 255)
    private String recipientEmail;

    @Column(name = "recipient_user_id")
    private UUID recipientUserId;

    @Column(name = "template_code", nullable = false, length = 100)
    private String templateCode;

    @Column(name = "subject", nullable = false, length = 255)
    private String subject;

    @Column(name = "body_html", nullable = false, columnDefinition = "TEXT")
    private String bodyHtml;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private EmailStatus status = EmailStatus.PENDING;

    @Column(name = "retry_count", nullable = false)
    @Builder.Default
    private int retryCount = 0;

    @Version
    @Column(name = "version", nullable = false)
    @Builder.Default
    private int version = 0;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "event_id")
    private UUID eventId;

    @Column(name = "sent_at")
    private Instant sentAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * Alias getter cho id để đảm bảo tính tương thích ngược.
     */
    public UUID getId() {
        return emailLogId;
    }

    /**
     * Alias setter cho id để đảm bảo tính tương thích ngược.
     */
    public void setId(UUID id) {
        this.emailLogId = id;
    }
}
