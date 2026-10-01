package com.lms.notification.model.entity;

import com.lms.common.enums.NotificationChannel;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Entity quản lý danh mục mẫu thông báo / email Thymeleaf.
 * Khớp với bảng notification_templates trong CSDL PostgreSQL notification_db (Khóa chính: notification_template_id).
 */
@Entity
@Table(name = "notification_templates")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "notification_template_id", updatable = false, nullable = false)
    private UUID notificationTemplateId;

    @Column(name = "code", nullable = false, unique = true, length = 100)
    private String code;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 20)
    private NotificationChannel channel;

    @Column(name = "subject_template", length = 255)
    private String subjectTemplate;

    @Column(name = "body_template", nullable = false, columnDefinition = "TEXT")
    private String bodyTemplate;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private boolean isActive = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * Alias getter cho id để đảm bảo tính tương thích ngược.
     */
    public UUID getId() {
        return notificationTemplateId;
    }

    /**
     * Alias setter cho id để đảm bảo tính tương thích ngược.
     */
    public void setId(UUID id) {
        this.notificationTemplateId = id;
    }
}
