package com.lms.notification.messaging;

import com.lms.common.event.DomainEventEnvelope;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;

/**
 * Consumer điều phối tiếp nhận thông điệp từ hàng đợi RabbitMQ (notification.events.queue).
 * Sử dụng chế độ xác nhận thủ công (Manual ACK per ADR-001) và điều phối tới 5 Listener chuyên biệt.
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

    @RabbitListener(queues = "${lms.notification.rabbitmq.queue:notification.events.queue}")
    public void onMessage(DomainEventEnvelope<Map<String, Object>> envelope, Message message, Channel channel) throws IOException {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();
        String routingKey = message.getMessageProperties().getReceivedRoutingKey();
        String eventType = envelope != null ? envelope.eventType() : "UNKNOWN";

        log.info("[NotificationEventConsumer] Nhận thông điệp từ RabbitMQ: RoutingKey=[{}], EventType=[{}], EventId=[{}]",
                routingKey, eventType, envelope != null ? envelope.eventId() : "null");

        if (envelope == null || envelope.eventId() == null) {
            log.warn("Bỏ qua thông điệp không hợp lệ (envelope null hoặc thiếu eventId). ACK an toàn.");
            channel.basicAck(deliveryTag, false);
            return;
        }

        try {
            // Điều phối xử lý dựa trên Routing Key hoặc Event Type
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
                log.warn("Không tìm thấy Listener phù hợp cho sự kiện: RoutingKey=[{}], Type=[{}]. ACK an toàn.",
                        routingKey, eventType);
            }

            // Xác nhận xử lý thành công (Basic ACK)
            channel.basicAck(deliveryTag, false);
            log.debug("Đã gửi basicAck thành công cho deliveryTag: {}", deliveryTag);

        } catch (Exception ex) {
            log.error("Lỗi nghiêm trọng khi xử lý sự kiện [{}]: {}. Chuyển hướng sang DLQ.",
                    eventType, ex.getMessage(), ex);
            // Từ chối thông điệp không requeue (requeue = false) -> tự động chuyển sang DLX lms.events.dlx
            channel.basicNack(deliveryTag, false, false);
        }
    }

    private boolean isAuthEvent(String routingKey, String eventType) {
        return (routingKey != null && routingKey.startsWith("auth.")) ||
                "USER_REGISTERED".equals(eventType) ||
                "PASSWORD_RESET_REQUESTED".equals(eventType);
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
