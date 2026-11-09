package com.lms.notification.service;

import com.lms.common.enums.NotificationChannel;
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
}
