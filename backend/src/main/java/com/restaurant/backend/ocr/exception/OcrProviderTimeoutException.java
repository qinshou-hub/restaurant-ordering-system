package com.restaurant.backend.ocr.exception;

public class OcrProviderTimeoutException extends RuntimeException {

  public OcrProviderTimeoutException(String message, Throwable cause) {
    super(message, cause);
  }
}
