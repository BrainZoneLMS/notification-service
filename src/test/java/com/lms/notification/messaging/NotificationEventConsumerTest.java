package com.lms.notification.messaging;

import com.lms.common.event.DomainEventEnvelope;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/**
 * Unit Test cho NotificationEventConsumer:
 * Kiểm chứng cơ chế propagate exception cho Spring Retry, xử lý envelope lỗi và xung đột idempotency.
 */
@ExtendWith(MockitoExtension.class)
class NotificationEventConsumerTest {

    @Mock
    private AuthEventListener authEventListener;

    @Mock
    private CourseEventListener courseEventListener;

    @Mock
    private EnrollmentEventListener enrollmentEventListener;

    @Mock
    private AssessmentEventListener assessmentEventListener;

    @Mock
    private CommunityEventListener communityEventListener;

    @Mock
    private IdempotencyHandler idempotencyHandler;

    @InjectMocks
    private NotificationEventConsumer consumer;

    @Test
    @DisplayName("Điều phối thành công sự kiện hợp lệ tới listener tương ứng")
    void onMessage_RoutesToExpectedListener() {
        UUID eventId = UUID.randomUUID();
        DomainEventEnvelope<Map<String, Object>> envelope = new DomainEventEnvelope<>(
                eventId, "USER_REGISTERED", Instant.now(), "auth-service", "1.0", "corr-1", "u-1", Map.of()
        );
        Message message = createMessage("auth.user.registered");

        assertThatCode(() -> consumer.onMessage(envelope, message)).doesNotThrowAnyException();
        verify(authEventListener).process(envelope);
    }

    @Test
    @DisplayName("Ném AmqpRejectAndDontRequeueException khi envelope null hoặc thiếu eventId để đẩy DLQ")
    void onMessage_InvalidEnvelope_ThrowsAmqpReject() {
        Message message = createMessage("auth.user.registered");
        DomainEventEnvelope<Map<String, Object>> missingEventId = new DomainEventEnvelope<>(
                null, "USER_REGISTERED", Instant.now(), "auth-service", "1.0", "corr-1", "u-1", Map.of()
        );

        assertThatThrownBy(() -> consumer.onMessage(null, message))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        assertThatThrownBy(() -> consumer.onMessage(missingEventId, message))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }

    @Test
    @DisplayName("Không nuốt exception tạm thời để Spring AMQP Retry (1s->2s->4s) được kích hoạt")
    void onMessage_TransientFailure_PropagatesExceptionForRetry() {
        UUID eventId = UUID.randomUUID();
        DomainEventEnvelope<Map<String, Object>> envelope = new DomainEventEnvelope<>(
                eventId, "COURSE_APPROVED", Instant.now(), "course-service", "1.0", "corr-2", "c-1", Map.of()
        );
        Message message = createMessage("course.moderation.approved");

        doThrow(new RuntimeException("Database connection timeout"))
                .when(courseEventListener).process(envelope);

        assertThatThrownBy(() -> consumer.onMessage(envelope, message))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Database connection timeout");
    }

    @Test
    @DisplayName("ACK an toàn khi DataIntegrityViolationException xảy ra do nhận trùng đồng thời (đã có trong consumed_events)")
    void onMessage_ConcurrentDuplicate_HandledGracefully() {
        UUID eventId = UUID.randomUUID();
        DomainEventEnvelope<Map<String, Object>> envelope = new DomainEventEnvelope<>(
                eventId, "ENROLLMENT_CREATED", Instant.now(), "enrollment-service", "1.0", "corr-3", "e-1", Map.of()
        );
        Message message = createMessage("enrollment.course.created");

        doThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint"))
                .when(enrollmentEventListener).process(envelope);
        when(idempotencyHandler.isAlreadyConsumed(eventId)).thenReturn(true);

        assertThatCode(() -> consumer.onMessage(envelope, message)).doesNotThrowAnyException();
        verify(idempotencyHandler).isAlreadyConsumed(eventId);
    }

    @Test
    @DisplayName("Ném tiếp DataIntegrityViolationException nếu không phải do trùng eventId (ví dụ lỗi ràng buộc cột)")
    void onMessage_NonIdempotencyConstraintViolation_PropagatesException() {
        UUID eventId = UUID.randomUUID();
        DomainEventEnvelope<Map<String, Object>> envelope = new DomainEventEnvelope<>(
                eventId, "ENROLLMENT_CREATED", Instant.now(), "enrollment-service", "1.0", "corr-4", "e-2", Map.of()
        );
        Message message = createMessage("enrollment.course.created");

        doThrow(new DataIntegrityViolationException("null value in column title"))
                .when(enrollmentEventListener).process(envelope);
        when(idempotencyHandler.isAlreadyConsumed(eventId)).thenReturn(false);

        assertThatThrownBy(() -> consumer.onMessage(envelope, message))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Message createMessage(String routingKey) {
        MessageProperties props = new MessageProperties();
        props.setReceivedRoutingKey(routingKey);
        props.setDeliveryTag(1L);
        return new Message(new byte[0], props);
    }
}
