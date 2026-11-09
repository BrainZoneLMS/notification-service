package com.lms.notification.model.exception;

import com.lms.common.enums.ErrorCode;
import com.lms.common.exception.BaseLmsException;
import org.springframework.http.HttpStatus;

/**
 * Ngoại lệ ném ra khi không tìm thấy mẫu thông báo theo mã template - HTTP 404 Not Found.
 */
public class TemplateNotFoundException extends BaseLmsException {

    public TemplateNotFoundException(String templateCode) {
        super(ErrorCode.INVALID_REQUEST, HttpStatus.NOT_FOUND,
              "Không tìm thấy mẫu thông báo với mã: " + templateCode);
    }
}
