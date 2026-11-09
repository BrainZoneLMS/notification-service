package com.lms.notification.controller;

import com.lms.common.dto.api.PageResponse;
import com.lms.notification.controller.advice.GlobalExceptionHandler;
import com.lms.notification.model.dto.request.NotificationFilterRequest;
import com.lms.notification.model.dto.response.MarkAllReadResponse;
import com.lms.notification.model.dto.response.NotificationResponse;
import com.lms.notification.model.dto.response.UnreadCountResponse;
import com.lms.notification.model.enums.NotificationType;
import com.lms.notification.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Controller MockMvc Test kiểm tra các endpoint của NotificationController.
 */
@ExtendWith(MockitoExtension.class)
class NotificationControllerTest {

    private MockMvc mockMvc;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private NotificationController notificationController;

    private UUID userId;
    private UUID notificationId;
    private NotificationResponse sampleResponse;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(notificationController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        userId = UUID.randomUUID();
        notificationId = UUID.randomUUID();

        sampleResponse = NotificationResponse.builder()
                .id(notificationId)
                .userId(userId)
                .type(NotificationType.ENROLLMENT)
                .title("Ghi danh khóa học thành công")
                .message("Chúc mừng bạn đã ghi danh")
                .isRead(false)
                .createdAt(Instant.now())
                .build();
    }

    @Test
    @DisplayName("GET /api/v1/notifications thành công khi có header X-User-Id")
    void getNotifications_Success() throws Exception {
        PageResponse<NotificationResponse> page = PageResponse.of(List.of(sampleResponse), 0, 10, 1);
        when(notificationService.getNotifications(eq(userId), any(NotificationFilterRequest.class)))
                .thenReturn(page);

        mockMvc.perform(get("/api/v1/notifications")
                        .header("X-User-Id", userId.toString())
                        .param("page", "0")
                        .param("size", "10")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content[0].id").value(notificationId.toString()));
    }

    @Test
    @DisplayName("GET /api/v1/notifications thất bại HTTP 401 khi thiếu header X-User-Id")
    void getNotifications_Unauthorized_WhenMissingHeader() throws Exception {
        mockMvc.perform(get("/api/v1/notifications")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("GET /api/v1/notifications/unread-count thành công")
    void getUnreadCount_Success() throws Exception {
        when(notificationService.getUnreadCount(userId))
                .thenReturn(UnreadCountResponse.builder().unreadCount(5L).build());

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("X-User-Id", userId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.unreadCount").value(5));
    }

    @Test
    @DisplayName("PATCH /api/v1/notifications/{id}/read thành công")
    void markAsRead_Success() throws Exception {
        when(notificationService.markAsRead(notificationId, userId))
                .thenReturn(sampleResponse);

        mockMvc.perform(patch("/api/v1/notifications/" + notificationId + "/read")
                        .header("X-User-Id", userId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("PATCH /api/v1/notifications/read-all thành công")
    void markAllAsRead_Success() throws Exception {
        when(notificationService.markAllAsRead(userId))
                .thenReturn(MarkAllReadResponse.builder().updatedCount(3).markedAt(Instant.now()).build());

        mockMvc.perform(patch("/api/v1/notifications/read-all")
                        .header("X-User-Id", userId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.updatedCount").value(3));
    }

    @Test
    @DisplayName("DELETE /api/v1/notifications/{id} thành công")
    void deleteNotification_Success() throws Exception {
        when(notificationService.deleteNotification(notificationId, userId))
                .thenReturn(sampleResponse);

        mockMvc.perform(delete("/api/v1/notifications/" + notificationId)
                        .header("X-User-Id", userId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
