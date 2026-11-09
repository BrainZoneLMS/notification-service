package com.lms.notification.mapper;

import com.lms.notification.model.dto.response.NotificationResponse;
import com.lms.notification.model.entity.Notification;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.util.List;

/**
 * MapStruct Mapper chuyển đổi giữa Entity {@link Notification} và DTO {@link NotificationResponse}.
 * Thực hiện sinh mã chuyển đổi compile-time hiệu năng cao.
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface NotificationMapper {

    /**
     * Chuyển đổi một bản ghi Entity sang DTO phản hồi.
     */
    @Mapping(source = "notificationId", target = "id")
    NotificationResponse toResponse(Notification notification);

    /**
     * Chuyển đổi danh sách Entity sang danh sách DTO phản hồi.
     */
    List<NotificationResponse> toResponseList(List<Notification> notifications);
}
