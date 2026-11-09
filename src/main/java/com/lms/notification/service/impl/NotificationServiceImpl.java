package com.lms.notification.service.impl;

import com.lms.common.dto.api.PageResponse;
import com.lms.notification.mapper.NotificationMapper;
import com.lms.notification.model.dto.request.NotificationFilterRequest;
import com.lms.notification.model.dto.response.MarkAllReadResponse;
import com.lms.notification.model.dto.response.NotificationResponse;
import com.lms.notification.model.dto.response.UnreadCountResponse;
import com.lms.notification.model.entity.Notification;
import com.lms.notification.model.enums.NotificationType;
import com.lms.notification.model.exception.InvalidNotificationTypeException;
import com.lms.notification.model.exception.NotificationAccessDeniedException;
import com.lms.notification.model.exception.NotificationNotFoundException;
import com.lms.notification.repository.NotificationRepository;
import com.lms.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Hiện thực Service quản lý hộp thư thông báo in-app (In-app Notification Center - UC-COM-06).
 * Đảm bảo các bất biến miền (BR-NOTIF-01 đến BR-NOTIF-06) và Cache-Aside qua Redis.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private static final String UNREAD_CACHE_PREFIX = "notification:unread:";

    private final NotificationRepository notificationRepository;
    private final NotificationMapper notificationMapper;
    private final Optional<RedisOperations<String, String>> redisTemplate;

    @Value("${lms.notification.cache.unread-count-ttl-seconds:3600}")
    private long unreadCacheTtlSeconds;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> getNotifications(UUID userId, NotificationFilterRequest request) {
        Pageable pageable = parsePageable(request);
        NotificationType typeEnum = parseNotificationType(request.getType());

        Page<Notification> pageResult;
        if (typeEnum != null && request.getIsRead() != null) {
            pageResult = notificationRepository.findByUserIdAndTypeAndIsRead(
                    userId, typeEnum, request.getIsRead(), pageable);
        } else if (typeEnum != null) {
            pageResult = notificationRepository.findByUserIdAndType(userId, typeEnum, pageable);
        } else if (request.getIsRead() != null) {
            pageResult = notificationRepository.findByUserIdAndIsRead(userId, request.getIsRead(), pageable);
        } else {
            pageResult = notificationRepository.findByUserId(userId, pageable);
        }

        return PageResponse.of(
                notificationMapper.toResponseList(pageResult.getContent()),
                pageResult.getNumber(),
                pageResult.getSize(),
                pageResult.getTotalElements()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationResponse getNotificationById(UUID notificationId, UUID userId) {
        Notification notification = findAndCheckOwnership(notificationId, userId);
        return notificationMapper.toResponse(notification);
    }

    @Override
    @Transactional
    public NotificationResponse markAsRead(UUID notificationId, UUID userId) {
        Notification notification = findAndCheckOwnership(notificationId, userId);

        if (!notification.isRead()) {
            notification.setRead(true);
            notification.setReadAt(Instant.now());
            notification = notificationRepository.save(notification);
            evictUnreadCache(userId);
            log.debug("Đã đánh dấu thông báo [{}] là đã đọc cho userId [{}]", notificationId, userId);
        }

        return notificationMapper.toResponse(notification);
    }

    @Override
    @Transactional
    public MarkAllReadResponse markAllAsRead(UUID userId) {
        Instant requestTime = Instant.now();
        int updatedCount = notificationRepository.markAllAsReadByUserIdBefore(userId, requestTime);

        // Đặt cache về 0 trực tiếp hoặc xóa cache để lần đọc sau query lại
        setUnreadCache(userId, 0L);

        log.info("Đã đánh dấu {} thông báo là đã đọc cho userId [{}]", updatedCount, userId);
        return MarkAllReadResponse.builder()
                .updatedCount(updatedCount)
                .markedAt(requestTime)
                .build();
    }

    @Override
    @Transactional
    public NotificationResponse deleteNotification(UUID notificationId, UUID userId) {
        Notification notification = findAndCheckOwnership(notificationId, userId);

        notification.setDeleted(true);
        notification.setDeletedAt(Instant.now());
        notification = notificationRepository.save(notification);

        evictUnreadCache(userId);
        log.info("Đã xóa mềm thông báo [{}] cho userId [{}]", notificationId, userId);

        return notificationMapper.toResponse(notification);
    }

    @Override
    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount(UUID userId) {
        String cacheKey = UNREAD_CACHE_PREFIX + userId;

        // 1. Kiểm tra cache Redis (Cache Hit)
        if (redisTemplate.isPresent()) {
            try {
                String cachedCount = redisTemplate.get().opsForValue().get(cacheKey);
                if (cachedCount != null) {
                    return UnreadCountResponse.builder()
                            .unreadCount(Long.parseLong(cachedCount))
                            .build();
                }
            } catch (Exception ex) {
                log.warn("Lỗi đọc cache Redis unread count cho user [{}]: {}", userId, ex.getMessage());
            }
        }

        // 2. Cache Miss: Đếm từ CSDL PostgreSQL
        long unreadCount = notificationRepository.countByUserIdAndIsReadFalse(userId);

        // 3. Nạp lại cache Redis với TTL 1 giờ
        setUnreadCache(userId, unreadCount);

        return UnreadCountResponse.builder()
                .unreadCount(unreadCount)
                .build();
    }

    @Override
    @Transactional
    public Notification createInAppNotification(UUID userId, NotificationType type, String title,
                                               String message, Map<String, Object> data) {
        Notification notification = Notification.builder()
                .userId(userId)
                .type(type)
                .title(title)
                .message(message)
                .data(data != null ? data : Map.of())
                .isRead(false)
                .isDeleted(false)
                .build();

        Notification saved = notificationRepository.save(notification);
        evictUnreadCache(userId);

        log.debug("Tạo thành công thông báo in-app [{}] cho user [{}]", saved.getNotificationId(), userId);
        return saved;
    }

    /**
     * Tra cứu thông báo và kiểm tra bất biến quyền sở hữu tài nguyên (BR-NOTIF-01).
     */
    private Notification findAndCheckOwnership(UUID notificationId, UUID userId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotificationNotFoundException(notificationId));

        if (!notification.getUserId().equals(userId)) {
            log.warn("Người dùng [{}] cố truy cập thông báo [{}] của người khác [{}]",
                    userId, notificationId, notification.getUserId());
            throw new NotificationAccessDeniedException();
        }

        return notification;
    }

    /**
     * Chuyển đổi và validate chuỗi type thành NotificationType enum.
     */
    private NotificationType parseNotificationType(String typeStr) {
        if (typeStr == null || typeStr.isBlank()) {
            return null;
        }
        try {
            return NotificationType.valueOf(typeStr.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new InvalidNotificationTypeException(typeStr);
        }
    }

    /**
     * Xây dựng Pageable từ tham số lọc và sort.
     */
    private Pageable parsePageable(NotificationFilterRequest request) {
        Sort sort = Sort.by(Sort.Direction.DESC, "createdAt");
        if (request.getSort() != null && !request.getSort().isBlank()) {
            String[] parts = request.getSort().split(",");
            String property = parts[0].trim();
            Sort.Direction direction = (parts.length > 1 && "asc".equalsIgnoreCase(parts[1].trim()))
                    ? Sort.Direction.ASC : Sort.Direction.DESC;
            sort = Sort.by(direction, property);
        }
        return PageRequest.of(request.getPage(), request.getSize(), sort);
    }

    /**
     * Xóa cache Redis cho số lượng chưa đọc của một người dùng.
     */
    private void evictUnreadCache(UUID userId) {
        redisTemplate.ifPresent(redis -> {
            try {
                redis.delete(UNREAD_CACHE_PREFIX + userId);
            } catch (Exception ex) {
                log.warn("Không thể xóa cache Redis cho user [{}]: {}", userId, ex.getMessage());
            }
        });
    }

    /**
     * Gán giá trị cache số lượng chưa đọc vào Redis kèm TTL.
     */
    private void setUnreadCache(UUID userId, long count) {
        redisTemplate.ifPresent(redis -> {
            try {
                redis.opsForValue().set(
                        UNREAD_CACHE_PREFIX + userId,
                        String.valueOf(count),
                        Duration.ofSeconds(unreadCacheTtlSeconds)
                );
            } catch (Exception ex) {
                log.warn("Không thể ghi cache Redis cho user [{}]: {}", userId, ex.getMessage());
            }
        });
    }
}
