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
          .withBean(
              com.restaurant.backend.repository.UserRepository.class,
              () -> mock(com.restaurant.backend.repository.UserRepository.class))
          .withBean(
              com.restaurant.backend.repository.RestaurantRepository.class,
              () -> mock(com.restaurant.backend.repository.RestaurantRepository.class))
          .withBean(
              jakarta.persistence.EntityManager.class,
              () -> mock(jakarta.persistence.EntityManager.class))
          .withUserConfiguration(
              MockLoginController.class, com.restaurant.backend.staff.MockStaffController.class)
          .withPropertyValues("app.auth.mock-login-enabled=true");

  @Test
  void mixedProductionProfileCannotExposeMockLogin() {
    runner
        .withPropertyValues("spring.profiles.active=dev,prod")
        .run(
            context -> {
              assertTrue(context.getBeansOfType(MockLoginController.class).isEmpty());
              assertTrue(
                  context
                      .getBeansOfType(com.restaurant.backend.staff.MockStaffController.class)
                      .isEmpty());
            });
  }

  @Test
  void explicitlyEnabledDevelopmentRegistersMockLogin() {
    runner
        .withPropertyValues("spring.profiles.active=dev")
        .run(
            context -> {
              assertEquals(1, context.getBeansOfType(MockLoginController.class).size());
              assertEquals(
                  1,
                  context
                      .getBeansOfType(com.restaurant.backend.staff.MockStaffController.class)
                      .size());
            });
  }
}
