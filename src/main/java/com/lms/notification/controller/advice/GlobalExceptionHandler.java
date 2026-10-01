package com.lms.notification.controller.advice;

import com.lms.common.exception.GlobalExceptionHandlerBase;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Bộ xử lý ngoại lệ tập trung cho Notification Service, kế thừa chuẩn RFC 7807 từ lms-common.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends GlobalExceptionHandlerBase {
    // Có thể bổ sung các @ExceptionHandler chuyên biệt cho notification-service nếu cần
}
