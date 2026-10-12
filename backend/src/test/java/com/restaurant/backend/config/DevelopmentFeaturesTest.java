package com.restaurant.backend.config;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class DevelopmentFeaturesTest {
  @Test
  void productionOverridesEnabledSwitchAndDevelopmentProfile() {
    MockEnvironment environment = new MockEnvironment();
    environment.setActiveProfiles("dev", "prod");
    assertFalse(new DevelopmentFeatures(environment, true).isMockPaymentEnabled());
  }

  @Test
  void developmentRequiresExplicitSwitch() {
    MockEnvironment environment = new MockEnvironment();
    environment.setActiveProfiles("dev");
    assertFalse(new DevelopmentFeatures(environment, false).isMockPaymentEnabled());
    assertTrue(new DevelopmentFeatures(environment, true).isMockPaymentEnabled());
  }
}
