package com.restaurant.backend.ocr.exception;

import org.springframework.http.HttpStatus;

public class OcrException extends RuntimeException {

  private final HttpStatus status;
  private final String requestId;

  public OcrException(HttpStatus status, String message) {
    this(status, message, null);
  }

  public OcrException(HttpStatus status, String message, String requestId) {
    super(message);
    this.status = status;
    this.requestId = requestId;
  }

  public HttpStatus getStatus() {
    return status;
  }

  public String getRequestId() {
    return requestId;
  }
}
