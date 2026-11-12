package com.lms.notification.service;

import com.lms.notification.model.entity.EmailLog;
import com.lms.notification.model.enums.EmailStatus;
import com.lms.notification.repository.EmailLogRepository;
import com.lms.notification.service.impl.EmailDispatchServiceImpl;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailDispatchServiceImplTest {

    @Mock
    private EmailLogRepository emailLogRepository;

    @Mock
    private TemplateRenderService templateRenderService;

    @Mock
    private JavaMailSender mailSender;

    private final Executor directExecutor = Runnable::run;

    private EmailDispatchServiceImpl emailDispatchService;

    @BeforeEach
    void setUp() {
        emailDispatchService = new EmailDispatchServiceImpl(
                emailLogRepository,
                templateRenderService,
                Optional.of(mailSender),
                directExecutor
        );
        ReflectionTestUtils.setField(emailDispatchService, "fromAddress", "noreply@lms.com");
        ReflectionTestUtils.setField(emailDispatchService, "fromName", "LMS Platform");
        ReflectionTestUtils.setField(emailDispatchService, "maxRetryAttempts", 3);
        ReflectionTestUtils.setField(emailDispatchService, "retryBatchSize", 50);
        ReflectionTestUtils.setField(emailDispatchService, "retryMaxJitterMs", 0);
    }

    @Test
    @DisplayName("retryFailedEmails quét theo batch giới hạn, claim atomic và chỉ gửi bản ghi claim thành công")
    void retryFailedEmails_UsesBatchPageableAndSkipsUnclaimedRows() {
        UUID claimedId = UUID.randomUUID();
        UUID alreadyClaimedId = UUID.randomUUID();

        EmailLog claimedLog = EmailLog.builder()
                .emailLogId(claimedId)
                .recipientEmail("user1@example.com")
                .templateCode("PASSWORD_RESET_EMAIL")
                .subject("Subject 1")
                .bodyHtml("<p>Body 1</p>")
                .status(EmailStatus.FAILED)
                .retryCount(1)
                .build();

        EmailLog contestedLog = EmailLog.builder()
                .emailLogId(alreadyClaimedId)
                .recipientEmail("user2@example.com")
                .templateCode("PASSWORD_RESET_EMAIL")
                .subject("Subject 2")
                .bodyHtml("<p>Body 2</p>")
                .status(EmailStatus.FAILED)
                .retryCount(1)
                .build();

        when(emailLogRepository.findByStatusAndRetryCountLessThan(
                eq(EmailStatus.FAILED), eq(3), any(Pageable.class)))
                .thenReturn(List.of(claimedLog, contestedLog));
        when(emailLogRepository.claimFailedEmailForRetry(claimedId, 3)).thenReturn(1);
        when(emailLogRepository.claimFailedEmailForRetry(alreadyClaimedId, 3)).thenReturn(0);

        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);
        when(emailLogRepository.findById(claimedId)).thenReturn(Optional.of(claimedLog));

        emailDispatchService.retryFailedEmails();

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(emailLogRepository).findByStatusAndRetryCountLessThan(
                eq(EmailStatus.FAILED), eq(3), pageableCaptor.capture());
        Pageable pageable = pageableCaptor.getValue();
        assertThat(pageable.getPageNumber()).isEqualTo(0);
        assertThat(pageable.getPageSize()).isEqualTo(50);
        assertThat(pageable.getSort().getOrderFor("createdAt")).isNotNull();
        assertThat(pageable.getSort().getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.ASC);

        verify(emailLogRepository).claimFailedEmailForRetry(claimedId, 3);
        verify(emailLogRepository).claimFailedEmailForRetry(alreadyClaimedId, 3);
        verify(emailLogRepository, times(1)).findById(claimedId);
        verify(emailLogRepository, never()).findById(alreadyClaimedId);
        verify(mailSender, times(1)).send(mimeMessage);
        assertThat(claimedLog.getStatus()).isEqualTo(EmailStatus.SENT);
    }

    @Test
    @DisplayName("retryFailedEmails không thực hiện claim hoặc gửi khi không có email FAILED")
    void retryFailedEmails_EmptyBatch_DoesNothing() {
        when(emailLogRepository.findByStatusAndRetryCountLessThan(
                eq(EmailStatus.FAILED), eq(3), any(Pageable.class)))
                .thenReturn(List.of());

        emailDispatchService.retryFailedEmails();

        verify(emailLogRepository, never()).claimFailedEmailForRetry(any(), anyInt());
        verifyNoInteractions(mailSender);
    }

    @Test
    @DisplayName("sendEmailAsync bỏ qua ngay không sleep polling khi không tìm thấy EmailLog")
    void sendEmailAsync_MissingEmailLog_ReturnsWithoutPolling() {
        UUID missingId = UUID.randomUUID();
        when(emailLogRepository.findById(missingId)).thenReturn(Optional.empty());

        emailDispatchService.sendEmailAsync(missingId, "user@example.com", "Sub", "<p>Hi</p>");

        verify(emailLogRepository, times(1)).findById(missingId);
        verifyNoInteractions(mailSender);
    }

    @Test
    @DisplayName("sendEmailAsync khi chưa cấu hình JavaMailSender thì tăng retryCount và đánh dấu FAILED")
    void sendEmailAsync_NoMailSender_MarksFailedAndIncrementsRetry() {
        EmailDispatchServiceImpl serviceWithoutMail = new EmailDispatchServiceImpl(
                emailLogRepository,
                templateRenderService,
                Optional.empty(),
                directExecutor
        );
        UUID logId = UUID.randomUUID();
        EmailLog emailLog = EmailLog.builder()
                .emailLogId(logId)
                .recipientEmail("user@example.com")
                .templateCode("USER_REGISTERED_EMAIL")
                .subject("Chào mừng")
                .bodyHtml("<p>Hi</p>")
                .status(EmailStatus.PENDING)
                .retryCount(0)
                .build();

        when(emailLogRepository.findById(logId)).thenReturn(Optional.of(emailLog));

        serviceWithoutMail.sendEmailAsync(logId, "user@example.com", "Chào mừng", "<p>Hi</p>");

        assertThat(emailLog.getStatus()).isEqualTo(EmailStatus.FAILED);
        assertThat(emailLog.getRetryCount()).isEqualTo(1);
        assertThat(emailLog.getErrorMessage()).isNotBlank();
        verify(emailLogRepository).save(emailLog);
    }
}
