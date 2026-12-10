package com.lms.notification.service;

import com.lms.common.enums.NotificationChannel;
import com.lms.notification.config.ThymeleafConfig;
import com.lms.notification.model.entity.NotificationTemplate;
import com.lms.notification.model.exception.TemplateNotFoundException;
import com.lms.notification.repository.NotificationTemplateRepository;
import com.lms.notification.service.impl.TemplateRenderServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit Test cho TemplateRenderServiceImpl.
 */
@ExtendWith(MockitoExtension.class)
class TemplateRenderServiceImplTest {

    @Mock
    private NotificationTemplateRepository templateRepository;

    @Mock
    private ITemplateEngine templateEngine;

    @InjectMocks
    private TemplateRenderServiceImpl templateRenderService;

    private NotificationTemplate sampleTemplate;

    @BeforeEach
    void setUp() {
        sampleTemplate = NotificationTemplate.builder()
                .code("COURSE_APPROVED_INAPP")
                .name("Khóa học được duyệt")
                .channel(NotificationChannel.IN_APP)
                .subjectTemplate("Khóa học [(${courseTitle})] được duyệt")
                .bodyTemplate("Khóa học [(${courseTitle})] đã sẵn sàng.")
                .isActive(true)
                .build();
    }

    @Test
    @DisplayName("Render subject thành công khi template tồn tại")
    void renderSubject_Success() {
        when(templateRepository.findByCodeAndIsActiveTrue("COURSE_APPROVED_INAPP"))
                .thenReturn(Optional.of(sampleTemplate));
        when(templateEngine.process(eq(sampleTemplate.getSubjectTemplate()), any(Context.class)))
                .thenReturn("Khóa học Microservices được duyệt");

        String result = templateRenderService.renderSubject("COURSE_APPROVED_INAPP", Map.of("courseTitle", "Microservices"));

        assertThat(result).isEqualTo("Khóa học Microservices được duyệt");
        verify(templateRepository).findByCodeAndIsActiveTrue("COURSE_APPROVED_INAPP");
    }

    @Test
    @DisplayName("Render body thành công khi template tồn tại")
    void renderBody_Success() {
        when(templateRepository.findByCodeAndIsActiveTrue("COURSE_APPROVED_INAPP"))
                .thenReturn(Optional.of(sampleTemplate));
        when(templateEngine.process(eq(sampleTemplate.getBodyTemplate()), any(Context.class)))
                .thenReturn("Khóa học Microservices đã sẵn sàng.");

        String result = templateRenderService.renderBody("COURSE_APPROVED_INAPP", Map.of("courseTitle", "Microservices"));

        assertThat(result).isEqualTo("Khóa học Microservices đã sẵn sàng.");
        verify(templateRepository).findByCodeAndIsActiveTrue("COURSE_APPROVED_INAPP");
    }

    @Test
    @DisplayName("Ném TemplateNotFoundException khi template không tồn tại trong CSDL")
    void renderBody_NotFound() {
        when(templateRepository.findByCodeAndIsActiveTrue("INVALID_CODE"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> templateRenderService.renderBody("INVALID_CODE", Map.of()))
                .isInstanceOf(TemplateNotFoundException.class);
    }

    @Test
    @DisplayName("Render đủ 8 mẫu Email từ file HTML trong templates/email/ với ThymeleafConfig thật")
    void renderBody_EmailHtmlTemplatesWithRealEngine() {
        TemplateRenderServiceImpl realService = new TemplateRenderServiceImpl(
                templateRepository,
                new ThymeleafConfig().emailTemplateEngine()
        );

        record TemplateCase(String code, Map<String, Object> vars, List<String> expectedSnippets) {}

        List<TemplateCase> cases = List.of(
                new TemplateCase("USER_REGISTERED_EMAIL",
                        Map.of("email", "student@lms.vn", "fullName", "Nguyễn Văn A"),
                        List.of("<!DOCTYPE html>", "HỆ THỐNG ĐÀO TẠO TRỰC TUYẾN LMS", "student@lms.vn", "Nguyễn Văn A")),
                new TemplateCase("PASSWORD_RESET_EMAIL",
                        Map.of("otp", "036709", "expiresInMinutes", 5),
                        List.of("<!DOCTYPE html>", "YÊU CẦU ĐẶT LẠI MẬT KHẨU", "036709", "Người dùng", "5 phút")),
                new TemplateCase("OTP_VERIFICATION_EMAIL",
                        Map.of("otpCode", "433478", "otpTitle", "XÁC THỰC TÀI KHOẢN ĐĂNG KÝ", "expiresInMinutes", 15),
                        List.of("<!DOCTYPE html>", "XÁC THỰC TÀI KHOẢN ĐĂNG KÝ", "433478", "15 phút")),
                new TemplateCase("COURSE_APPROVED_EMAIL",
                        Map.of("instructorName", "Thầy Minh", "courseTitle", "Spring Boot Microservices"),
                        List.of("<!DOCTYPE html>", "KHÓA HỌC ĐÃ ĐƯỢC PHÊ DUYỆT!", "Thầy Minh", "Spring Boot Microservices")),
                new TemplateCase("COURSE_REJECTED_EMAIL",
                        Map.of("courseTitle", "Java Cơ Bản", "reason", "Thiếu bài tập cuối khóa"),
                        List.of("<!DOCTYPE html>", "CẦN CHỈNH SỬA NỘI DUNG KHÓA HỌC", "Java Cơ Bản", "Thiếu bài tập cuối khóa")),
                new TemplateCase("COURSE_SUSPENDED_EMAIL",
                        Map.of("courseTitle", "Docker Thực Chiến", "reason", "Vi phạm bản quyền"),
                        List.of("<!DOCTYPE html>", "TẠM NGƯNG XUẤT BẢN KHÓA HỌC", "Docker Thực Chiến", "Vi phạm bản quyền")),
                new TemplateCase("ENROLLMENT_CREATED_EMAIL",
                        Map.of("studentName", "Lan Anh", "courseTitle", "ReactJS", "courseId", "c-101"),
                        List.of("<!DOCTYPE html>", "XÁC NHẬN GHI DANH THÀNH CÔNG", "Lan Anh", "ReactJS", "https://lms.brainzone.vn/learning/courses/c-101")),
                new TemplateCase("CERTIFICATE_ISSUED_EMAIL",
                        Map.of("studentName", "Lan Anh", "courseTitle", "ReactJS", "certificateCode", "CERT-2026", "downloadUrl", "https://cdn.lms/cert.pdf"),
                        List.of("<!DOCTYPE html>", "CHỨNG CHỈ TỐT NGHIỆP KHÓA HỌC", "CERT-2026", "https://cdn.lms/cert.pdf")),
                new TemplateCase("ANNOUNCEMENT_POSTED_EMAIL",
                        Map.of("studentName", "Lan Anh", "instructorName", "Cô Hoa", "courseTitle", "SQL", "title", "Lịch thi", "content", "Thi vào thứ 7"),
                        List.of("<!DOCTYPE html>", "THÔNG BÁO TỪ GIẢNG VIÊN KHÓA HỌC", "Lịch thi", "Thi vào thứ 7"))
        );

        for (TemplateCase tc : cases) {
            when(templateRepository.findByCodeAndIsActiveTrue(tc.code()))
                    .thenReturn(Optional.of(NotificationTemplate.builder()
                            .code(tc.code())
                            .name(tc.code())
                            .channel(NotificationChannel.EMAIL)
                            .subjectTemplate("Khóa học \"[(${courseTitle})]\" thông báo")
                            .bodyTemplate("<p>fallback</p>")
                            .isActive(true)
                            .build()));

            String rendered = realService.renderBody(tc.code(), tc.vars());
            for (String expected : tc.expectedSnippets()) {
                assertThat(rendered).contains(expected);
            }
        }

        String renderedSubject = realService.renderSubject("COURSE_APPROVED_EMAIL", Map.of("courseTitle", "Microservices"));
        assertThat(renderedSubject).isEqualTo("Khóa học \"Microservices\" thông báo");

        when(templateRepository.findByCodeAndIsActiveTrue("OTP_VERIFICATION_EMAIL"))
                .thenReturn(Optional.of(NotificationTemplate.builder()
                        .code("OTP_VERIFICATION_EMAIL")
                        .name("OTP")
                        .channel(NotificationChannel.EMAIL)
                        .subjectTemplate("[(${otpSubject != null ? otpSubject : 'Mã xác thực OTP tài khoản BrainZone LMS'})]")
                        .bodyTemplate("<p>fallback</p>")
                        .isActive(true)
                        .build()));
        String otpSubject = realService.renderSubject("OTP_VERIFICATION_EMAIL",
                Map.of("otpSubject", "Mã OTP xác thực đăng ký tài khoản BrainZone LMS"));
        assertThat(otpSubject).isEqualTo("Mã OTP xác thực đăng ký tài khoản BrainZone LMS");
    }
}
