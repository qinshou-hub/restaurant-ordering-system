package com.restaurant.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.restaurant.backend.dto.MockLoginDTO;
import com.restaurant.backend.entity.User;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class UserRegistrationRaceTest {
  private final UserRepository users = mock(UserRepository.class);
  private final JwtUtil jwt = mock(JwtUtil.class);
  private final UserService service =
      new UserService(
          users,
          jwt,
          mock(WechatAuthService.class),
          mock(RestaurantRepository.class),
          mock(RestaurantConfigRepository.class));

  @Test
  void simultaneousRegistrationReturnsWinningAccountWithoutOverwritingIt() {
    User winner = new User();
    winner.setId(42L);
    winner.setOpenid("race-user");
    winner.setRole(0);
    winner.setNickname("已注册昵称");
    when(users.findByOpenid("race-user")).thenReturn(null, winner);
    when(users.saveAndFlush(any()))
        .thenThrow(new DataIntegrityViolationException("duplicate unique key"));
    when(jwt.generateToken(winner)).thenReturn("test-token");
    var dto = new MockLoginDTO();
    dto.setOpenid("race-user");
    dto.setNickname("迟到请求昵称");
    var result = service.mockLogin(dto);
    assertEquals(42L, result.getUser().getId());
    assertEquals("已注册昵称", result.getUser().getNickname());
    assertEquals(0, result.getUser().getRole());
    verify(users, never()).save(winner);
  }

  @Test
  void unrelatedIntegrityFailureIsNotHiddenWhenNoWinningAccountExists() {
    when(users.findByOpenid("race-user")).thenReturn(null);
    var failure = new DataIntegrityViolationException("other invalid data");
    when(users.saveAndFlush(any())).thenThrow(failure);
    var dto = new MockLoginDTO();
    dto.setOpenid("race-user");
    assertSame(
        failure, assertThrows(DataIntegrityViolationException.class, () -> service.mockLogin(dto)));
  }
}
