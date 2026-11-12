package com.lms.notification.messaging;

import com.lms.common.event.DomainEventEnvelope;
import com.lms.notification.model.enums.NotificationType;
import com.lms.notification.repository.EmailLogRepository;
import com.lms.notification.service.EmailDispatchService;
import com.lms.notification.service.NotificationService;
import com.lms.notification.service.TemplateRenderService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Kiểm chứng các Event Listeners không ném UnsupportedOperationException khi payload là Map bất biến hoặc null.
 */
@ExtendWith(MockitoExtension.class)
class EventPayloadImmutabilityTest {

    @Mock
    private IdempotencyHandler idempotencyHandler;

    @Mock
    private NotificationService notificationService;

    @Mock
    private TemplateRenderService templateRenderService;

    @Mock
    private EmailDispatchService emailDispatchService;

    @Mock
    private EmailLogRepository emailLogRepository;

    @Test
    @DisplayName("AssessmentEventListener xử lý an toàn với payload Map.of() bất biến và payload null")
    void assessmentListener_HandlesImmutableAndNullPayload() {
        AssessmentEventListener listener = new AssessmentEventListener(
                idempotencyHandler, notificationService, templateRenderService);
        UUID eventId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();

        DomainEventEnvelope<Map<String, Object>> immutableEnvelope = new DomainEventEnvelope<>(
                eventId, "QUIZ_SUBMITTED", Instant.now(), "assessment-service", "1.0", "c1", "q1",
                Map.of("studentId", studentId.toString(), "passed", true, "score", 90)
        );
        when(idempotencyHandler.isAlreadyConsumed(any())).thenReturn(false);
        when(templateRenderService.renderBody(eq("QUIZ_SUBMITTED_INAPP"), anyMap())).thenReturn("Body");

        assertThatCode(() -> listener.process(immutableEnvelope)).doesNotThrowAnyException();
        verify(notificationService).createInAppNotification(eq(studentId), eq(NotificationType.ASSESSMENT), anyString(), eq("Body"), anyMap());

        DomainEventEnvelope<Map<String, Object>> nullEnvelope = new DomainEventEnvelope<>(
                UUID.randomUUID(), "QUIZ_SUBMITTED", Instant.now(), "assessment-service", "1.0", "c2", "q2", null
        );
        assertThatCode(() -> listener.process(nullEnvelope)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("CommunityEventListener xử lý an toàn với payload Map.of() bất biến")
    void communityListener_HandlesImmutablePayload() {
        CommunityEventListener listener = new CommunityEventListener(
                idempotencyHandler, notificationService, templateRenderService, emailDispatchService, emailLogRepository);
        UUID instructorId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();

        when(idempotencyHandler.isAlreadyConsumed(any())).thenReturn(false);
        when(templateRenderService.renderBody(anyString(), anyMap())).thenReturn("Body");

        DomainEventEnvelope<Map<String, Object>> questionEnvelope = new DomainEventEnvelope<>(
                UUID.randomUUID(), "QA_QUESTION_POSTED", Instant.now(), "community-service", "1.0", "c1", "t1",
                Map.of("instructorId", instructorId.toString(), "studentName", "An", "title", "Hỏi bài")
        );
        assertThatCode(() -> listener.process(questionEnvelope)).doesNotThrowAnyException();

        DomainEventEnvelope<Map<String, Object>> answerEnvelope = new DomainEventEnvelope<>(
                UUID.randomUUID(), "QA_ANSWER_POSTED", Instant.now(), "community-service", "1.0", "c2", "t2",
                Map.of("questionAuthorId", studentId.toString(), "responderName", "Thầy Bình")
        );
        assertThatCode(() -> listener.process(answerEnvelope)).doesNotThrowAnyException();

        DomainEventEnvelope<Map<String, Object>> announcementEnvelope = new DomainEventEnvelope<>(
                UUID.randomUUID(), "ANNOUNCEMENT_POSTED", Instant.now(), "community-service", "1.0", "c3", "a1",
                Map.of("studentId", studentId.toString(), "contentSnippet", "Nội dung thông báo")
        );
        assertThatCode(() -> listener.process(announcementEnvelope)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("EnrollmentEventListener xử lý an toàn CERTIFICATE_ISSUED với payload Map.of() bất biến")
    void enrollmentListener_HandlesImmutablePayload() {
        EnrollmentEventListener listener = new EnrollmentEventListener(
                idempotencyHandler, notificationService, templateRenderService, emailDispatchService, emailLogRepository);
        UUID studentId = UUID.randomUUID();

        when(idempotencyHandler.isAlreadyConsumed(any())).thenReturn(false);
        when(templateRenderService.renderBody(eq("CERTIFICATE_ISSUED_INAPP"), anyMap())).thenReturn("Cert Body");

        DomainEventEnvelope<Map<String, Object>> certEnvelope = new DomainEventEnvelope<>(
                UUID.randomUUID(), "CERTIFICATE_ISSUED", Instant.now(), "enrollment-service", "1.0", "c1", "cert1",
                Map.of("studentId", studentId.toString(), "certificateUuid", "CERT-UUID-123")
        );
        assertThatCode(() -> listener.process(certEnvelope)).doesNotThrowAnyException();
        verify(notificationService).createInAppNotification(eq(studentId), eq(NotificationType.ENROLLMENT), anyString(), eq("Cert Body"), anyMap());
    }
}
