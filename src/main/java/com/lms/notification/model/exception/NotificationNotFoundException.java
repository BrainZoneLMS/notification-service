package com.lms.notification.model.exception;

import com.lms.common.enums.ErrorCode;
import com.lms.common.exception.BaseLmsException;
import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * Ngoại lệ ném ra khi không tìm thấy thông báo hoặc bản ghi đã bị xóa mềm.
 */
public class NotificationNotFoundException extends BaseLmsException {

    public NotificationNotFoundException(UUID notificationId) {
        super(ErrorCode.INVALID_REQUEST, HttpStatus.NOT_FOUND, 
              "Không tìm thấy thông báo với ID: " + notificationId);
    }

    public NotificationNotFoundException(String message) {
        super(ErrorCode.INVALID_REQUEST, HttpStatus.NOT_FOUND, message);
    }
}
