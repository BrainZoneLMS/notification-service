package com.lms.notification.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

/**
 * Entity lưu vết sự kiện đã tiêu thụ để đảm bảo tính Idempotency (ADR-001).
 * Bảng này là bất biến (immutable), chỉ ghi nhận và kiểm tra sự tồn tại.
 * Khớp với bảng consumed_events trong CSDL PostgreSQL notification_db (Khóa chính: consumed_event_id).
 */
@Entity
@Table(name = "consumed_events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConsumedEvent implements Persistable<UUID> {

    @Id
    @Column(name = "consumed_event_id", nullable = false, updatable = false)
    private UUID consumedEventId;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(name = "producer", nullable = false, length = 50)
    private String producer;

    @Column(name = "correlation_id", length = 100)
    private String correlationId;

    @CreationTimestamp
    @Column(name = "consumed_at", nullable = false, updatable = false)
    private Instant consumedAt;

    @Transient
    @Builder.Default
    private boolean isNew = true;

    /**
     * Alias getter cho eventId để đảm bảo tính tương thích ngược với RabbitMQ Envelope.
     */
    public UUID getEventId() {
        return consumedEventId;
    }

    /**
     * Alias setter cho eventId để đảm bảo tính tương thích ngược với RabbitMQ Envelope.
     */
    public void setEventId(UUID eventId) {
        this.consumedEventId = eventId;
    }

    /**
     * Trả về khóa chính cho Spring Data Persistable để save() luôn thực hiện INSERT thay vì SELECT + merge.
     */
    @Override
    public UUID getId() {
        return consumedEventId;
    }

    /**
     * Alias setter cho id để tương thích chuẩn JPA Id.
     */
    public void setId(UUID id) {
        this.consumedEventId = id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostPersist
    @PostLoad
    void markNotNew() {
        this.isNew = false;
    }
}
