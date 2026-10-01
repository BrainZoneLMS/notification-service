package com.lms.notification.model.exception;

import com.lms.common.enums.ErrorCode;
import com.lms.common.exception.BaseLmsException;
import org.springframework.http.HttpStatus;

/**
 * Ngoại lệ vi phạm quy tắc sở hữu thông báo (BR-NOTIF-01) - HTTP 403 Forbidden.
 */
public class NotificationAccessDeniedException extends BaseLmsException {

    public NotificationAccessDeniedException() {
        super(ErrorCode.FORBIDDEN, HttpStatus.FORBIDDEN,
              "Bạn không có quyền thao tác trên thông báo này do không thuộc quyền sở hữu của bạn.");
    }

    public NotificationAccessDeniedException(String message) {
        super(ErrorCode.FORBIDDEN, HttpStatus.FORBIDDEN, message);
    }
}
