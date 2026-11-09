package com.lms.notification.model.exception;

import com.lms.common.enums.ErrorCode;
import com.lms.common.exception.BaseLmsException;
import org.springframework.http.HttpStatus;

/**
 * Ngoại lệ ném ra khi xảy ra lỗi trong quá trình biên dịch Thymeleaf template - HTTP 500 Internal Server Error.
 */
public class TemplateRenderException extends BaseLmsException {

    public TemplateRenderException(String templateCode, Throwable cause) {
        super(ErrorCode.INTERNAL_SERVER_ERROR, HttpStatus.INTERNAL_SERVER_ERROR,
              "Lỗi biên dịch mẫu thông báo [" + templateCode + "]: " + cause.getMessage(), cause);
    }
}
