package com.lms.notification.messaging;

import com.lms.notification.model.entity.ConsumedEvent;
import com.lms.notification.repository.ConsumedEventRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * Unit Test cho IdempotencyHandler (BR-NOTIF-02).
 */
@ExtendWith(MockitoExtension.class)
class IdempotencyHandlerTest {

    @Mock
    private ConsumedEventRepository consumedEventRepository;

    @InjectMocks
    private IdempotencyHandler idempotencyHandler;

    @Test
    @DisplayName("isAlreadyConsumed trả về true khi eventId đã tồn tại trong CSDL")
    void isAlreadyConsumed_ReturnsTrue() {
        UUID eventId = UUID.randomUUID();
        when(consumedEventRepository.existsByConsumedEventId(eventId)).thenReturn(true);

        boolean result = idempotencyHandler.isAlreadyConsumed(eventId);

        assertThat(result).isTrue();
        verify(consumedEventRepository).existsByConsumedEventId(eventId);
    }

    @Test
    @DisplayName("isAlreadyConsumed trả về false khi eventId chưa từng xử lý")
    void isAlreadyConsumed_ReturnsFalse() {
        UUID eventId = UUID.randomUUID();
        when(consumedEventRepository.existsByConsumedEventId(eventId)).thenReturn(false);

        boolean result = idempotencyHandler.isAlreadyConsumed(eventId);

        assertThat(result).isFalse();
        verify(consumedEventRepository).existsByConsumedEventId(eventId);
    }

    @Test
    @DisplayName("isAlreadyConsumed an toàn trả về false khi eventId null")
    void isAlreadyConsumed_NullEventId() {
        boolean result = idempotencyHandler.isAlreadyConsumed(null);

        assertThat(result).isFalse();
        verifyNoInteractions(consumedEventRepository);
    }

    @Test
    @DisplayName("markAsConsumed lưu bản ghi ConsumedEvent bất biến thành công")
    void markAsConsumed_Success() {
        UUID eventId = UUID.randomUUID();
        String eventType = "CERTIFICATE_ISSUED";
        String producer = "enrollment-service";
        String correlationId = "corr-123";

        idempotencyHandler.markAsConsumed(eventId, eventType, producer, correlationId);

        ArgumentCaptor<ConsumedEvent> captor = ArgumentCaptor.forClass(ConsumedEvent.class);
        verify(consumedEventRepository).save(captor.capture());

        ConsumedEvent saved = captor.getValue();
        assertThat(saved.getConsumedEventId()).isEqualTo(eventId);
        assertThat(saved.getEventType()).isEqualTo(eventType);
        assertThat(saved.getProducer()).isEqualTo(producer);
        assertThat(saved.getCorrelationId()).isEqualTo(correlationId);
        assertThat(saved.getConsumedAt()).isNotNull();
    }
}
