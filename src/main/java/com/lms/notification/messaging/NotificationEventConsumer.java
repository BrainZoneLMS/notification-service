package com.lms.notification.messaging;

import com.lms.common.event.DomainEventEnvelope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Consumer điều phối tiếp nhận thông điệp từ hàng đợi RabbitMQ (notification.events.queue).
 * Sử dụng acknowledge-mode: auto kết hợp Spring Retry (3 lần) và default-requeue-rejected: false
 * để tự động ACK khi thành công hoặc chuyển NACK (requeue=false) sang DLQ sau khi hết retry.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationEventConsumer {

    private final AuthEventListener authEventListener;
    private final CourseEventListener courseEventListener;
    private final EnrollmentEventListener enrollmentEventListener;
    private final AssessmentEventListener assessmentEventListener;
    private final CommunityEventListener communityEventListener;
    private final IdempotencyHandler idempotencyHandler;

    @RabbitListener(queues = "${lms.notification.rabbitmq.queue:notification.events.queue}")
    public void onMessage(DomainEventEnvelope<Map<String, Object>> envelope, Message message) {
        String routingKey = (message != null && message.getMessageProperties() != null)
                ? message.getMessageProperties().getReceivedRoutingKey()
                : null;
        String eventType = envelope != null ? envelope.eventType() : "UNKNOWN";

        log.info("[NotificationEventConsumer] Nhận thông điệp từ RabbitMQ: RoutingKey=[{}], EventType=[{}], EventId=[{}]",
                routingKey, eventType, envelope != null ? envelope.eventId() : "null");

        if (envelope == null || envelope.eventId() == null) {
            log.warn("Từ chối thông điệp không hợp lệ (envelope null hoặc thiếu eventId). Chuyển hướng sang DLQ.");
            throw new AmqpRejectAndDontRequeueException("Invalid domain event envelope: missing envelope or eventId");
        }

        try {
            dispatchEvent(envelope, routingKey, eventType);
        } catch (DataIntegrityViolationException ex) {
            // Chống race condition khi hai delivery của cùng eventId chạy song song qua idempotency check
            if (idempotencyHandler.isAlreadyConsumed(envelope.eventId())) {
                log.info("Sự kiện [{}] (EventId: [{}]) đã được xử lý đồng thời trước đó. Bỏ qua an toàn.",
                        eventType, envelope.eventId());
                return;
            }
            throw ex;
        }
    }

    private void dispatchEvent(DomainEventEnvelope<Map<String, Object>> envelope, String routingKey, String eventType) {
        if (isAuthEvent(routingKey, eventType)) {
            authEventListener.process(envelope);
        } else if (isCourseEvent(routingKey, eventType)) {
            courseEventListener.process(envelope);
        } else if (isEnrollmentEvent(routingKey, eventType)) {
            enrollmentEventListener.process(envelope);
        } else if (isAssessmentEvent(routingKey, eventType)) {
            assessmentEventListener.process(envelope);
        } else if (isCommunityEvent(routingKey, eventType)) {
            communityEventListener.process(envelope);
        } else {
            log.warn("Không tìm thấy Listener phù hợp cho sự kiện: RoutingKey=[{}], Type=[{}]. Bỏ qua an toàn.",
                    routingKey, eventType);
        }
    }

    private boolean isAuthEvent(String routingKey, String eventType) {
        return (routingKey != null && routingKey.startsWith("auth.")) ||
                "USER_REGISTERED".equals(eventType) ||
                "PASSWORD_RESET_REQUESTED".equals(eventType) ||
                "OTP_SENT".equals(eventType) ||
                "AUTH_OTP_SENT".equals(eventType) ||
                "OTP_REQUESTED".equals(eventType) ||
                "OTP_GENERATED".equals(eventType);
    }

    private boolean isCourseEvent(String routingKey, String eventType) {
        return (routingKey != null && (routingKey.startsWith("course.moderation.") || routingKey.equals("course.content.updated"))) ||
                "COURSE_SUBMITTED".equals(eventType) ||
                "COURSE_APPROVED".equals(eventType) ||
                "COURSE_REJECTED".equals(eventType) ||
                "COURSE_SUSPENDED".equals(eventType) ||
                "COURSE_UPDATED".equals(eventType);
    }

    private boolean isEnrollmentEvent(String routingKey, String eventType) {
        return (routingKey != null && routingKey.startsWith("enrollment.")) ||
                "ENROLLMENT_CREATED".equals(eventType) ||
                "COURSE_COMPLETED".equals(eventType) ||
                "CERTIFICATE_ISSUED".equals(eventType);
    }

    private boolean isAssessmentEvent(String routingKey, String eventType) {
        return (routingKey != null && routingKey.startsWith("assessment.")) ||
                "QUIZ_SUBMITTED".equals(eventType);
    }

    private boolean isCommunityEvent(String routingKey, String eventType) {
        return (routingKey != null && routingKey.startsWith("community.")) ||
                "QA_QUESTION_POSTED".equals(eventType) ||
                "QA_ANSWER_POSTED".equals(eventType) ||
                "COURSE_REVIEWED".equals(eventType) ||
                "ANNOUNCEMENT_POSTED".equals(eventType);
    }
}
