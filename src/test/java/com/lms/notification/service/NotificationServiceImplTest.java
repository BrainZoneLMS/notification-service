package com.lms.notification.service;

import com.lms.common.dto.api.PageResponse;
import com.lms.notification.mapper.NotificationMapper;
import com.lms.notification.model.dto.request.NotificationFilterRequest;
import com.lms.notification.model.dto.response.MarkAllReadResponse;
import com.lms.notification.model.dto.response.NotificationResponse;
import com.lms.notification.model.dto.response.UnreadCountResponse;
import com.lms.notification.model.entity.Notification;
import com.lms.notification.model.enums.NotificationType;
import com.lms.notification.model.exception.InvalidSortFieldException;
import com.lms.notification.model.exception.NotificationAccessDeniedException;
import com.lms.notification.model.exception.NotificationNotFoundException;
import com.lms.notification.repository.NotificationRepository;
import com.lms.notification.service.impl.NotificationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit Test cho NotificationServiceImpl (không load Spring context).
 * Kiểm tra các bất biến miền (BR-NOTIF-01..06) và Cache-Aside.
 */
@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private NotificationMapper notificationMapper;

    @Mock
    private RedisOperations<String, String> redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private NotificationServiceImpl notificationService;

    private UUID userId;
    private UUID notificationId;
    private Notification sampleNotification;
    private NotificationResponse sampleResponse;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        notificationId = UUID.randomUUID();

        ReflectionTestUtils.setField(notificationService, "redisTemplate", Optional.of(redisTemplate));
        ReflectionTestUtils.setField(notificationService, "unreadCacheTtlSeconds", 3600L);

        sampleNotification = Notification.builder()
                .notificationId(notificationId)
                .userId(userId)
                .type(NotificationType.ENROLLMENT)
                .title("Ghi danh thành công")
                .message("Chúc mừng bạn đã ghi danh khóa học")
                .data(Map.of("courseId", "123"))
                .isRead(false)
                .isDeleted(false)
                .createdAt(Instant.now())
                .build();

        sampleResponse = NotificationResponse.builder()
                .id(notificationId)
                .userId(userId)
                .type(NotificationType.ENROLLMENT)
                .title("Ghi danh thành công")
                .message("Chúc mừng bạn đã ghi danh khóa học")
                .isRead(false)
                .build();
    }

    @Test
    @DisplayName("Lấy danh sách thông báo cá nhân thành công")
    void getNotifications_Success() {
        NotificationFilterRequest request = NotificationFilterRequest.builder()
                .page(0)
                .size(10)
                .build();

        Page<Notification> page = new PageImpl<>(List.of(sampleNotification));
        when(notificationRepository.findByUserId(eq(userId), any(Pageable.class))).thenReturn(page);
        when(notificationMapper.toResponseList(anyList())).thenReturn(List.of(sampleResponse));

        PageResponse<NotificationResponse> result = notificationService.getNotifications(userId, request);

        assertThat(result).isNotNull();
        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getTotalElements()).isEqualTo(1);
        verify(notificationRepository).findByUserId(eq(userId), any(Pageable.class));
    }

    @Test
    @DisplayName("Xem chi tiết thông báo hợp lệ thành công")
    void getNotificationById_Success() {
        when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(sampleNotification));
        when(notificationMapper.toResponse(sampleNotification)).thenReturn(sampleResponse);

        NotificationResponse result = notificationService.getNotificationById(notificationId, userId);

        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(notificationId);
    }

    @Test
    @DisplayName("Vi phạm quyền sở hữu thông báo ném NotificationAccessDeniedException (BR-NOTIF-01)")
    void getNotificationById_AccessDenied() {
        UUID strangerUserId = UUID.randomUUID();
        when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(sampleNotification));

        assertThatThrownBy(() -> notificationService.getNotificationById(notificationId, strangerUserId))
                .isInstanceOf(NotificationAccessDeniedException.class);
    }

    @Test
    @DisplayName("Không tìm thấy thông báo ném NotificationNotFoundException")
    void getNotificationById_NotFound() {
        when(notificationRepository.findById(notificationId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> notificationService.getNotificationById(notificationId, userId))
                .isInstanceOf(NotificationNotFoundException.class);
    }

    @Test
    @DisplayName("Đánh dấu thông báo là đã đọc và xóa cache Redis thành công")
    void markAsRead_Success() {
        when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(sampleNotification));
        when(notificationRepository.save(any(Notification.class))).thenReturn(sampleNotification);
        when(notificationMapper.toResponse(any(Notification.class))).thenReturn(sampleResponse);

        NotificationResponse result = notificationService.markAsRead(notificationId, userId);

        assertThat(result).isNotNull();
        assertThat(sampleNotification.isRead()).isTrue();
        assertThat(sampleNotification.getReadAt()).isNotNull();
        verify(redisTemplate).delete("notification:unread:" + userId);
    }

    @Test
    @DisplayName("Đánh dấu toàn bộ thông báo là đã đọc thành công")
    void markAllAsRead_Success() {
        when(notificationRepository.markAllAsReadByUserIdBefore(eq(userId), any(Instant.class))).thenReturn(5);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        MarkAllReadResponse response = notificationService.markAllAsRead(userId);

        assertThat(response.getUpdatedCount()).isEqualTo(5);
        assertThat(response.getMarkedAt()).isNotNull();
        verify(notificationRepository).markAllAsReadByUserIdBefore(eq(userId), any(Instant.class));
        verify(valueOperations).set(eq("notification:unread:" + userId), eq("0"), any());
    }

    @Test
    @DisplayName("Lấy unread count khi Cache Hit từ Redis")
    void getUnreadCount_CacheHit() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("notification:unread:" + userId)).thenReturn("3");

        UnreadCountResponse response = notificationService.getUnreadCount(userId);

        assertThat(response.getUnreadCount()).isEqualTo(3);
        verifyNoInteractions(notificationRepository);
    }

    @Test
    @DisplayName("Lấy unread count khi Cache Miss: query PostgreSQL và nạp lại Redis")
    void getUnreadCount_CacheMiss() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("notification:unread:" + userId)).thenReturn(null);
        when(notificationRepository.countByUserIdAndIsReadFalse(userId)).thenReturn(7L);

        UnreadCountResponse response = notificationService.getUnreadCount(userId);

        assertThat(response.getUnreadCount()).isEqualTo(7L);
        verify(notificationRepository).countByUserIdAndIsReadFalse(userId);
        verify(valueOperations).set(eq("notification:unread:" + userId), eq("7"), any());
    }

    @Test
    @DisplayName("Truyền trường sort không hợp lệ ném InvalidSortFieldException (HTTP 400)")
    void getNotifications_InvalidSortField_ThrowsException() {
        NotificationFilterRequest request = NotificationFilterRequest.builder()
                .page(0)
                .size(10)
                .sort("invalidField,asc")
                .build();

        assertThatThrownBy(() -> notificationService.getNotifications(userId, request))
                .isInstanceOf(InvalidSortFieldException.class);
        verifyNoInteractions(notificationRepository);
    }

    @Test
    @DisplayName("Truyền trường sort nằm trong allowlist áp dụng đúng Sort vào Pageable")
    void getNotifications_ValidSortField_Success() {
        NotificationFilterRequest request = NotificationFilterRequest.builder()
                .page(0)
                .size(10)
                .sort("updatedAt,asc")
                .build();

        Page<Notification> page = new PageImpl<>(List.of(sampleNotification));
        when(notificationRepository.findByUserId(eq(userId), any(Pageable.class))).thenReturn(page);
        when(notificationMapper.toResponseList(anyList())).thenReturn(List.of(sampleResponse));

        notificationService.getNotifications(userId, request);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificationRepository).findByUserId(eq(userId), pageableCaptor.capture());
        Sort.Order order = pageableCaptor.getValue().getSort().getOrderFor("updatedAt");
        assertThat(order).isNotNull();
        assertThat(order.getDirection()).isEqualTo(Sort.Direction.ASC);
    }
}
