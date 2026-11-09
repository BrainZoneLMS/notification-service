package com.lms.notification.service.impl;

import com.lms.notification.config.AsyncMailConfig;
import com.lms.notification.model.dto.request.SendOtpEmailRequest;
import com.lms.notification.model.dto.response.SendEmailResponse;
import com.lms.notification.model.entity.EmailLog;
import com.lms.notification.model.enums.EmailStatus;
import com.lms.notification.repository.EmailLogRepository;
import com.lms.notification.service.EmailDispatchService;
import com.lms.notification.service.TemplateRenderService;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.Executor;

/**
 * Hiện thực Service phân phối email giao dịch bất đồng bộ qua giao thức SMTP.
 * Sử dụng Virtual Threads ("notif-mail-") per ADR-007 để không chặn RabbitMQ consumer.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailDispatchServiceImpl implements EmailDispatchService {

    private final EmailLogRepository emailLogRepository;
    private final TemplateRenderService templateRenderService;
    private final Optional<JavaMailSender> mailSender;
    @Qualifier(AsyncMailConfig.MAIL_TASK_EXECUTOR)
    private final Executor mailTaskExecutor;

    @Value("${lms.notification.mail.from-address:noreply@lms.com}")
    private String fromAddress;

    @Value("${lms.notification.mail.from-name:LMS Platform}")
    private String fromName;

    @Value("${lms.notification.mail.max-retry-attempts:3}")
    private int maxRetryAttempts;

    @Override
    public void dispatchAfterCommit(UUID emailLogId, String recipientEmail, String subject, String bodyHtml) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sendEmailAsync(emailLogId, recipientEmail, subject, bodyHtml);
                }
            });
        } else {
            sendEmailAsync(emailLogId, recipientEmail, subject, bodyHtml);
        }
    }

    @Override
    public void sendEmailAsync(UUID emailLogId, String recipientEmail, String subject, String bodyHtml) {
        mailTaskExecutor.execute(() -> executeEmailDelivery(emailLogId, recipientEmail, subject, bodyHtml));
    }

    private void executeEmailDelivery(UUID emailLogId, String recipientEmail, String subject, String bodyHtml) {
        log.info("[VirtualThread] Bắt đầu gửi email tới [{}] - Subject: [{}] (EmailLogId: {})",
                recipientEmail, subject, emailLogId);

        Optional<EmailLog> logOpt = emailLogRepository.findById(emailLogId);
        int attempts = 0;
        while (logOpt.isEmpty() && attempts < 10) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                break;
            }
            attempts++;
            logOpt = emailLogRepository.findById(emailLogId);
        }

        if (logOpt.isEmpty()) {
            log.warn("Không tìm thấy bản ghi email_logs với ID: {} sau {} lần thử", emailLogId, attempts);
            return;
        }

        EmailLog emailLog = logOpt.get();

        if (mailSender.isEmpty()) {
            String errMsg = "JavaMailSender chưa được cấu hình. Bỏ qua gửi email thực tế.";
            log.warn(errMsg);
            updateEmailStatus(emailLog, EmailStatus.FAILED, errMsg);
            return;
        }

        try {
            JavaMailSender sender = mailSender.get();
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());

            helper.setFrom(new InternetAddress(fromAddress, fromName, StandardCharsets.UTF_8.name()));
            helper.setTo(recipientEmail);
            helper.setSubject(subject);
            helper.setText(bodyHtml, true); // true = HTML content

            sender.send(message);

            // Cập nhật trạng thái thành công
            emailLog.setStatus(EmailStatus.SENT);
            emailLog.setSentAt(Instant.now());
            emailLog.setErrorMessage(null);
            emailLogRepository.save(emailLog);

            log.info("Gửi email thành công tới [{}] (EmailLogId: {})", recipientEmail, emailLogId);
        } catch (Exception ex) {
            log.error("Lỗi gửi email tới [{}] (EmailLogId: {}): {}", recipientEmail, emailLogId, ex.getMessage(), ex);
            updateEmailStatus(emailLog, EmailStatus.FAILED, ex.getMessage());
        }
    }

    @Override
    @Transactional
    public SendEmailResponse sendOtpEmail(SendOtpEmailRequest request) {
        String templateCode = "PASSWORD_RESET_EMAIL";
        Map<String, Object> variables = new HashMap<>();
        variables.put("email", request.getEmail());
        variables.put("fullName", request.getFullName() != null && !request.getFullName().isBlank()
                ? request.getFullName() : "Người dùng");
        variables.put("otpCode", request.getOtpCode());
        variables.put("resetToken", request.getOtpCode());
        variables.put("expirationMinutes", request.getExpirationMinutes());
        variables.put("purpose", request.getPurpose());

        String subject = templateRenderService.renderSubject(templateCode, variables);
        String bodyHtml = templateRenderService.renderBody(templateCode, variables);

        EmailLog emailLog = EmailLog.builder()
                .recipientEmail(request.getEmail())
                .templateCode(templateCode)
                .subject(subject)
                .bodyHtml(bodyHtml)
                .status(EmailStatus.PENDING)
                .build();

        emailLog = emailLogRepository.save(emailLog);

        // Kích hoạt phát tán email bất đồng bộ trên luồng ảo sau khi commit
        dispatchAfterCommit(emailLog.getEmailLogId(), request.getEmail(), subject, bodyHtml);

        log.info("[InternalAPI] Tiếp nhận yêu cầu gửi OTP tới [{}] - EmailLogId: {}", request.getEmail(), emailLog.getEmailLogId());

        return SendEmailResponse.builder()
                .emailLogId(emailLog.getEmailLogId())
                .recipientEmail(emailLog.getRecipientEmail())
                .status(emailLog.getStatus().name())
                .queuedAt(Instant.now())
                .build();
    }

    @Override
    public void retryFailedEmails() {
        List<EmailLog> failedLogs = emailLogRepository.findByStatusAndRetryCountLessThan(
                EmailStatus.FAILED, maxRetryAttempts);

        if (failedLogs.isEmpty()) {
            return;
        }

        log.info("Tìm thấy {} email FAILED cần thử gửi lại.", failedLogs.size());
        for (EmailLog failedLog : failedLogs) {
            sendEmailAsync(
                    failedLog.getEmailLogId(),
                    failedLog.getRecipientEmail(),
                    failedLog.getSubject(),
                    failedLog.getBodyHtml()
            );
        }
    }

    private void updateEmailStatus(EmailLog emailLog, EmailStatus status, String errorMessage) {
        emailLog.setStatus(status);
        emailLog.setRetryCount(emailLog.getRetryCount() + 1);
        emailLog.setErrorMessage(errorMessage);
        emailLogRepository.save(emailLog);
    }
}
