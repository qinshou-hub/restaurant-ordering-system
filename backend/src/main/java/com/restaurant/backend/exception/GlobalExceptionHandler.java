package com.restaurant.backend.exception;

import com.restaurant.backend.common.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(
            GlobalExceptionHandler.class
    );

    private <T> ResponseEntity<Result<T>> response(
            HttpStatus status,
            String message
    ) {
        return ResponseEntity
                .status(status)
                .body(Result.error(status.value(), message));
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<Result<String>> handleMissingFile(
            MissingServletRequestPartException error
    ) {
        return response(HttpStatus.BAD_REQUEST, "请选择要上传的图片");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Result<String>> handleMaxUploadSize(
            MaxUploadSizeExceededException error
    ) {
        return response(HttpStatus.PAYLOAD_TOO_LARGE, "图片大小不能超过5MB");
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Result<String>> handleMultipart(
            MultipartException error
    ) {
        return response(HttpStatus.BAD_REQUEST, "图片上传失败，请重试");
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<String>> handleBusinessException(
            BusinessException error
    ) {
        return response(HttpStatus.BAD_REQUEST, error.getMessage());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Result<String>> handleNotFound(
            NoResourceFoundException error
    ) {
        return response(HttpStatus.NOT_FOUND, "请求的接口不存在");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Result<String>> handleMethodNotAllowed(
            HttpRequestMethodNotSupportedException error
    ) {
        return response(HttpStatus.METHOD_NOT_ALLOWED, "请求方法不支持");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Result<String>> handleMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException error
    ) {
        return response(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "请求内容类型不支持");
    }

    @ExceptionHandler({
            MethodArgumentNotValidException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<Result<String>> handleBadRequest(
            Exception error
    ) {
        return response(HttpStatus.BAD_REQUEST, "请求参数不正确");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<String>> handleException(
            Exception error
    ) {
        log.error("Unhandled request exception", error);
        return response(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "系统异常，请稍后重试"
        );
    }
}
