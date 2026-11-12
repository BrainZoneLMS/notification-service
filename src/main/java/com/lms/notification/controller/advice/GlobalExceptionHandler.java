package com.lms.notification.controller.advice;

import com.lms.common.dto.common.LmsProblemDetail;
import com.lms.common.enums.ErrorCode;
import com.lms.common.exception.GlobalExceptionHandlerBase;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;

/**
 * Bộ xử lý ngoại lệ tập trung cho Notification Service, kế thừa chuẩn RFC 7807 từ lms-common.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends GlobalExceptionHandlerBase {

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<LmsProblemDetail> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        LmsProblemDetail problem = LmsProblemDetail.builder()
                .type(URI.create("urn:lms:problem:method-not-allowed"))
                .title("Method Not Allowed")
                .status(HttpStatus.METHOD_NOT_ALLOWED.value())
                .detail("Phương thức HTTP '" + ex.getMethod() + "' không được hỗ trợ cho endpoint này.")
                .instance(request.getRequestURI())
                .code(ErrorCode.INVALID_REQUEST)
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(problem);
    }
}
