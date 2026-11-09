package com.lms.notification.messaging;

import com.lms.notification.model.entity.ConsumedEvent;
import com.lms.notification.repository.ConsumedEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Thành phần chốt chặn kiểm tra và ghi nhận tính Idempotency (ADR-001 / BR-NOTIF-02).
 * Đảm bảo mỗi Domain Event từ RabbitMQ chỉ được xử lý đúng một lần duy nhất (Exactly-once semantic on application level).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdempotencyHandler {

    private final ConsumedEventRepository consumedEventRepository;

    /**
     * Kiểm tra xem sự kiện đã được tiêu thụ thành công trước đó hay chưa.
     *
     * @param eventId UUID định danh sự kiện từ Message Envelope
     * @return true nếu sự kiện đã tồn tại trong consumed_events, ngược lại false
     */
    public boolean isAlreadyConsumed(UUID eventId) {
        if (eventId == null) {
            return false;
        }
        return consumedEventRepository.existsByConsumedEventId(eventId);
    }

    /**
     * Ghi nhận sự kiện đã tiêu thụ vào bảng consumed_events trong transaction hiện tại.
     *
     * @param eventId UUID sự kiện
     * @param eventType tên loại sự kiện (e.g. 'USER_REGISTERED')
     * @param producer tên dịch vụ phát hành (e.g. 'auth-service')
     * @param correlationId mã truy vết phân tán W3C
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void markAsConsumed(UUID eventId, String eventType, String producer, String correlationId) {
        ConsumedEvent record = ConsumedEvent.builder()
                .consumedEventId(eventId)
                .eventType(eventType)
                .producer(producer != null ? producer : "unknown-producer")
                .correlationId(correlationId)
                .consumedAt(Instant.now())
                .build();

        consumedEventRepository.save(record);
        log.debug("Đã ghi nhận sự kiện [{}] (type: {}) vào consumed_events thành công.", eventId, eventType);
    }
}
