package com.lms.notification.controller;

import com.lms.common.dto.api.ApiResponse;
import com.lms.notification.model.dto.response.NotificationMetricsResponse;
import com.lms.notification.service.NotificationMetricsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller nội bộ cung cấp số liệu thống kê cho Admin BFF / Gateway (/internal/**).
 * Endpoint này chỉ được truy cập qua mạng Docker nội bộ lms-app-net, bị chặn từ Internet.
 */
@Slf4j
@RestController
@RequestMapping("/internal/notifications")
@RequiredArgsConstructor
@Tag(name = "Internal Notification APIs", description = "Các API nội bộ phục vụ giám sát và Admin Dashboard")
public class NotificationMetricsController {

    private final NotificationMetricsService metricsService;

    @GetMapping("/metrics")
    @Operation(summary = "Lấy số liệu đo lường sản lượng thông báo và email",
               description = "Cung cấp tổng số thông báo in-app, tổng email gửi, tỷ lệ thành công cho Admin Dashboard")
    public ResponseEntity<ApiResponse<NotificationMetricsResponse>> getMetrics() {
        NotificationMetricsResponse response = metricsService.getMetrics();
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
