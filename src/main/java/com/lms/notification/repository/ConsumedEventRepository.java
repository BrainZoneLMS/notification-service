package com.lms.notification.repository;

import com.lms.notification.model.entity.ConsumedEvent;
import org.springframework.data.repository.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * Repository bất biến (immutable) cho bảng consumed_events.
 * Chỉ cho phép lưu mới và kiểm tra sự tồn tại của consumed_event_id (Idempotent Consumer).
 */
@org.springframework.stereotype.Repository
public interface ConsumedEventRepository extends Repository<ConsumedEvent, UUID> {

    ConsumedEvent save(ConsumedEvent entity);

    boolean existsById(UUID eventId);

    Optional<ConsumedEvent> findById(UUID eventId);

    boolean existsByConsumedEventId(UUID consumedEventId);

    Optional<ConsumedEvent> findByConsumedEventId(UUID consumedEventId);
}
