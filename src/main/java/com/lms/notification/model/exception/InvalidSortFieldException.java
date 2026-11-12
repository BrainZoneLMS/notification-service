package com.lms.notification.model.exception;

import com.lms.common.enums.ErrorCode;
import com.lms.common.exception.BaseLmsException;
import org.springframework.http.HttpStatus;

/**
 * Ngoại lệ ném ra khi trường sắp xếp (sort) không nằm trong danh sách cho phép - HTTP 400 Bad Request.
 */
public class InvalidSortFieldException extends BaseLmsException {

    public InvalidSortFieldException(String field) {
        super(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST,
              "Trường sắp xếp không hợp lệ: '" + field + "'. Các trường hợp lệ: createdAt, updatedAt, isRead, readAt, type.");
    }
}
