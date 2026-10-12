package com.restaurant.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/** 演示功能必须同时满足开发环境和显式配置；prod 优先关闭，避免混合 Profile 误开放。 */
@Component
public class DevelopmentFeatures {
  private final boolean mockPaymentEnabled;

  public DevelopmentFeatures(
      Environment environment,
      @Value("${app.payment.mock-enabled:false}") boolean mockPaymentEnabled) {
    this.mockPaymentEnabled =
        mockPaymentEnabled && environment.acceptsProfiles(Profiles.of("dev & !prod"));
  }

  public boolean isMockPaymentEnabled() {
    return mockPaymentEnabled;
  }
}
