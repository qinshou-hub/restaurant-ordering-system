package com.restaurant.backend.ocr.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.restaurant.backend.ocr.config.OcrProperties;
import com.restaurant.backend.ocr.exception.OcrException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class TencentOcrProviderTest {

  @Test
  void missingCredentialsFailClosedWithoutCallingTencent() {
    TencentOcrProvider provider = new TencentOcrProvider(new OcrProperties());

    OcrException exception =
        assertThrows(
            OcrException.class, () -> provider.recognize(new byte[] {1, 2, 3}, "image/jpeg"));

    assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatus());
    assertEquals("腾讯云 OCR 凭据未配置", exception.getMessage());
  }
}
