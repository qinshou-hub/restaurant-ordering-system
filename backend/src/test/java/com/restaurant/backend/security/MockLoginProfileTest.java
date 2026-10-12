package com.restaurant.backend.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import com.restaurant.backend.controller.MockLoginController;
import com.restaurant.backend.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class MockLoginProfileTest {
  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withBean(UserService.class, () -> mock(UserService.class))
          .withUserConfiguration(MockLoginController.class)
          .withPropertyValues("app.auth.mock-login-enabled=true");

  @Test
  void mixedProductionProfileCannotExposeMockLogin() {
    runner
        .withPropertyValues("spring.profiles.active=dev,prod")
        .run(context -> assertTrue(context.getBeansOfType(MockLoginController.class).isEmpty()));
  }

  @Test
  void explicitlyEnabledDevelopmentRegistersMockLogin() {
    runner
        .withPropertyValues("spring.profiles.active=dev")
        .run(context -> assertEquals(1, context.getBeansOfType(MockLoginController.class).size()));
  }
}
