package com.restaurant.backend.ocr.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.restaurant.backend.ocr.config.OcrProperties;
import com.restaurant.backend.ocr.exception.OcrException;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class OcrRequestRateLimiterTest {

  @Test
  void rejectedRetryDoesNotExtendTheAcceptedRequestWindow() {
    OcrProperties properties = new OcrProperties();
    properties.setRequestIntervalMillis(1_000L);
    AtomicLong now = new AtomicLong(10_000L);
    OcrRequestRateLimiter limiter = new OcrRequestRateLimiter(properties, now::get);

    limiter.check("merchant-1");
    now.set(10_500L);
    OcrException limited = assertThrows(OcrException.class, () -> limiter.check("merchant-1"));
    assertEquals(HttpStatus.TOO_MANY_REQUESTS, limited.getStatus());

    // The rejected retry did not move the window; a request is accepted 1,000 ms after the first
    // one.
    now.set(11_000L);
    limiter.check("merchant-1");
  }

  @Test
  void rateLimitIsTrackedIndependentlyPerMerchant() {
    OcrProperties properties = new OcrProperties();
    properties.setRequestIntervalMillis(1_000L);
    OcrRequestRateLimiter limiter = new OcrRequestRateLimiter(properties, () -> 10_000L);

    limiter.check("merchant-1");
    limiter.check("merchant-2");
    assertThrows(OcrException.class, () -> limiter.check("merchant-1"));
  }
}
