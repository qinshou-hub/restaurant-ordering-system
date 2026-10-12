package com.restaurant.backend.util;

import static org.junit.jupiter.api.Assertions.*;

import com.restaurant.backend.entity.User;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.util.Date;
import org.junit.jupiter.api.Test;

class JwtUtilTest {
  private static final String TEST_KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
  private final JwtUtil jwt = new JwtUtil(TEST_KEY, 60000);

  @Test
  void acceptsGeneratedToken() {
    User user = new User();
    user.setId(7L);
    user.setRole(0);
    assertEquals(7L, jwt.resolveUserId(jwt.generateToken(user)).orElseThrow());
  }

  @Test
  void rejectsSignedTokenWithInvalidSubjectOrMissingExpiry() {
    var key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(TEST_KEY));
    String invalid =
        Jwts.builder()
            .subject("not-a-user")
            .expiration(new Date(System.currentTimeMillis() + 60000))
            .signWith(key)
            .compact();
    String missingExpiry = Jwts.builder().subject("7").signWith(key).compact();
    assertTrue(jwt.resolveUserId(invalid).isEmpty());
    assertTrue(jwt.resolveUserId(missingExpiry).isEmpty());
    assertTrue(jwt.resolveUserId("malformed").isEmpty());
  }
}
