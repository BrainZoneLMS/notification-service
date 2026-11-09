package com.lms.notification.model.exception;

import com.lms.common.enums.ErrorCode;
import com.lms.common.exception.BaseLmsException;
import org.springframework.http.HttpStatus;

/**
 * Ngoại lệ ném ra khi gửi email qua SMTP thất bại - HTTP 502 Bad Gateway.
 */
public class EmailDispatchFailedException extends BaseLmsException {

    public EmailDispatchFailedException(String recipient, Throwable cause) {
        super(ErrorCode.DOWNSTREAM_SERVICE_UNAVAILABLE, HttpStatus.BAD_GATEWAY,
              "Gửi email đến [" + recipient + "] thất bại: " + cause.getMessage(), cause);
    }
}
