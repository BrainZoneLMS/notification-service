package com.lms.notification.service;

import com.lms.notification.model.dto.response.NotificationMetricsResponse;

/**
 * Service tổng hợp số liệu đo lường sản lượng gửi thông báo và email phục vụ Admin BFF / Gateway.
 */
public interface NotificationMetricsService {

    /**
     * Thu thập và tính toán các chỉ số vận hành của hệ thống thông báo.
     *
     * @return DTO chứa tổng lượng gửi, tỷ lệ email thành công, tỷ lệ chưa đọc
     */
    NotificationMetricsResponse getMetrics();
}
