package com.lms.notification.service.impl;

import com.lms.notification.model.entity.NotificationTemplate;
import com.lms.notification.model.exception.TemplateNotFoundException;
import com.lms.notification.model.exception.TemplateRenderException;
import com.lms.notification.repository.NotificationTemplateRepository;
import com.lms.notification.service.TemplateRenderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import java.util.Map;

/**
 * Hiện thực Service biên dịch mẫu giao diện Thymeleaf (In-App text & HTML Email).
 * Hỗ trợ nạp biểu thức template từ CSDL và ánh xạ các mẫu Email sang file HTML trong templates/email/.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TemplateRenderServiceImpl implements TemplateRenderService {

    private static final Map<String, String> EMAIL_HTML_TEMPLATES = Map.of(
            "USER_REGISTERED_EMAIL", "user-registered",
            "PASSWORD_RESET_EMAIL", "password-reset",
            "OTP_VERIFICATION_EMAIL", "otp-verification",
            "COURSE_APPROVED_EMAIL", "course-approved",
            "COURSE_REJECTED_EMAIL", "course-rejected",
            "COURSE_SUSPENDED_EMAIL", "course-suspended",
            "ENROLLMENT_CREATED_EMAIL", "enrollment-confirm",
            "CERTIFICATE_ISSUED_EMAIL", "certificate-issued",
            "ANNOUNCEMENT_POSTED_EMAIL", "announcement"
    );

    private final NotificationTemplateRepository templateRepository;
    private final ITemplateEngine templateEngine;

    @Override
    public String renderSubject(String templateCode, Map<String, Object> variables) {
        NotificationTemplate template = findActiveTemplate(templateCode);
        if (template.getSubjectTemplate() == null || template.getSubjectTemplate().isBlank()) {
            return "";
        }

        String rawSubject = template.getSubjectTemplate();
        if (!rawSubject.contains("${") && !rawSubject.contains("[(")) {
            return rawSubject.trim();
        }

        try {
            Context context = buildContext(variables);
            return templateEngine.process(rawSubject, context).trim();
        } catch (Exception ex) {
            log.error("Lỗi biên dịch tiêu đề template [{}]: {}", templateCode, ex.getMessage(), ex);
            throw new TemplateRenderException(templateCode, ex);
        }
    }

    @Override
    public String renderBody(String templateCode, Map<String, Object> variables) {
        NotificationTemplate template = findActiveTemplate(templateCode);
        String templateToRender = EMAIL_HTML_TEMPLATES.getOrDefault(templateCode, template.getBodyTemplate());

        try {
            Context context = buildContext(variables);
            return templateEngine.process(templateToRender, context).trim();
        } catch (Exception ex) {
            log.error("Lỗi biên dịch nội dung template [{}]: {}", templateCode, ex.getMessage(), ex);
            throw new TemplateRenderException(templateCode, ex);
        }
    }

    /**
     * Tra cứu template trong CSDL theo mã định danh duy nhất (code) và kiểm tra cờ isActive.
     */
    private NotificationTemplate findActiveTemplate(String templateCode) {
        return templateRepository.findByCodeAndIsActiveTrue(templateCode)
                .orElseThrow(() -> {
                    log.warn("Không tìm thấy mẫu thông báo khả dụng với mã: {}", templateCode);
                    return new TemplateNotFoundException(templateCode);
                });
    }

    /**
     * Chuyển đổi Map dữ liệu thành Thymeleaf Context an toàn (tránh NullPointerException).
     */
    private Context buildContext(Map<String, Object> variables) {
        Context context = new Context();
        if (variables != null) {
            variables.forEach((key, value) -> {
                if (key != null && value != null) {
                    context.setVariable(key, value);
                }
            });
        }
        return context;
    }
}
