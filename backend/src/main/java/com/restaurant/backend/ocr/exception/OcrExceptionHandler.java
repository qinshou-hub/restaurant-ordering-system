package com.restaurant.backend.ocr.exception;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.ocr.controller.OcrController;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = OcrController.class)
public class OcrExceptionHandler {

  @ExceptionHandler(OcrException.class)
  public ResponseEntity<Result<String>> handleOcrException(
      OcrException exception, HttpServletRequest request) {
    String requestId = exception.getRequestId();
    if (requestId == null || requestId.isBlank()) {
      requestId = request.getHeader("X-Request-Id");
    }
    if (requestId == null || requestId.isBlank()) {
      requestId = UUID.randomUUID().toString();
    }
    return ResponseEntity.status(exception.getStatus())
        .header("X-Request-Id", requestId)
        .body(Result.error(exception.getStatus().value(), exception.getMessage()));
  }
}
