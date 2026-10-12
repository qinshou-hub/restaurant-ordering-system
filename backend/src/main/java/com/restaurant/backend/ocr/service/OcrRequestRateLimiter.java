package com.restaurant.backend.ocr.service;

import com.restaurant.backend.ocr.config.OcrProperties;
import com.restaurant.backend.ocr.exception.OcrException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class OcrRequestRateLimiter {

  private final OcrProperties properties;
  private final ConcurrentHashMap<String, Long> lastRequests = new ConcurrentHashMap<>();
  private final LongSupplier clock;

  @Autowired
  public OcrRequestRateLimiter(OcrProperties properties) {
    this(properties, System::currentTimeMillis);
  }

  OcrRequestRateLimiter(OcrProperties properties, LongSupplier clock) {
    this.properties = properties;
    this.clock = clock;
  }

  public void check(String principalName) {
    long interval = Math.max(0L, properties.getRequestIntervalMillis());
    if (interval == 0L) {
      return;
    }
    long now = clock.getAsLong();
    AtomicBoolean limited = new AtomicBoolean();
    lastRequests.compute(
        principalName,
        (key, previous) -> {
          if (previous != null && now - previous < interval) {
            limited.set(true);
            return previous;
          }
          return now;
        });
    if (limited.get()) {
      throw new OcrException(HttpStatus.TOO_MANY_REQUESTS, "操作过于频繁，请稍后再试");
    }
  }
}
