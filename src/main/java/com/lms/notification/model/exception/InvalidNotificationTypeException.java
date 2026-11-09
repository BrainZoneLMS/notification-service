package com.lms.notification.model.exception;

import com.lms.common.enums.ErrorCode;
import com.lms.common.exception.BaseLmsException;
import org.springframework.http.HttpStatus;

/**
 * Ngoại lệ ném ra khi loại thông báo (NotificationType) không hợp lệ - HTTP 400 Bad Request.
 */
public class InvalidNotificationTypeException extends BaseLmsException {

    public InvalidNotificationTypeException(String type) {
        super(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST,
              "Loại thông báo không hợp lệ: '" + type + "'. Các loại hợp lệ: SYSTEM, COURSE, ENROLLMENT, ASSESSMENT, COMMUNITY.");
    }
}
